[CmdletBinding()]
param(
    [string]$Server = '8.134.212.9',
    [string]$User = 'developer',
    [int]$Port = 22,
    [string]$MavenPath,
    [string]$JavaHome,
    [switch]$FirstInstall,
    [switch]$Deploy
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$remote = "$User@$Server"
$stage = Join-Path ([IO.Path]::GetTempPath()) ('lrt-docker-' + [guid]::NewGuid().ToString('N'))
$payload = Join-Path $stage 'release'
$originalJavaHome = $env:JAVA_HOME
$originalViteUrl = $env:VITE_BASE_URL
$mapRevision = 'lrt-public-map-v3'

function Invoke-Checked {
    param([string]$Executable,[string[]]$Arguments)
    & $Executable @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Executable failed with exit code $LASTEXITCODE. Stopped." }
}

function Copy-Relative {
    param([string]$RelativePath)
    $source = Join-Path $root $RelativePath
    $destination = Join-Path $payload $RelativePath
    if (!(Test-Path -LiteralPath $source)) { throw "Missing project path: $RelativePath" }
    New-Item -ItemType Directory -Force -Path (Split-Path -Parent $destination) | Out-Null
    Copy-Item -LiteralPath $source -Destination $destination -Recurse -Force
}


function Publish-LocalWebPreview {
    param([string]$BuiltDist)
    $localDist = Join-Path $root 'system/vue/dist'
    $staged = Join-Path (Split-Path -Parent $localDist) ('.dist-new-' + [guid]::NewGuid().ToString('N'))
    $previous = Join-Path (Split-Path -Parent $localDist) ('.dist-old-' + [guid]::NewGuid().ToString('N'))
    $movedOld = $false
    try {
        Copy-Item -LiteralPath $BuiltDist -Destination $staged -Recurse -Force
        if (!(Test-Path -LiteralPath (Join-Path $staged 'index.html'))) { throw 'Local preview staging incomplete.' }
        if (Test-Path -LiteralPath $localDist) {
            Move-Item -LiteralPath $localDist -Destination $previous
            $movedOld = $true
        }
        Move-Item -LiteralPath $staged -Destination $localDist
    } catch {
        $reason = $_.Exception.Message
        if ($movedOld -and !(Test-Path -LiteralPath $localDist)) {
            try { Move-Item -LiteralPath $previous -Destination $localDist }
            catch { Write-Warning "Local preview backup retained at $previous" }
        }
        Write-Warning "Could not refresh local dist: $reason. Remote release still uses the newly built files."
        return
    } finally {
        if (Test-Path -LiteralPath $staged) { Remove-Item -LiteralPath $staged -Recurse -Force -ErrorAction SilentlyContinue }
    }
    if ($movedOld -and (Test-Path -LiteralPath $previous)) {
        Remove-Item -LiteralPath $previous -Recurse -Force -ErrorAction SilentlyContinue
    }
    Write-Host "Local preview refreshed: $localDist"
}

function Test-PublicMapUrl {
    param([string]$BaseUrl,[string]$BuiltDist,[object[]]$MapBundles,[string]$CacheKey)
    try {
        $result = Invoke-RestMethod -Uri "$BaseUrl/api/lrt/map/public/version?v=$CacheKey" -TimeoutSec 8 -ErrorAction Stop
        if ([string]$result.code -ne '200' -or $result.data.revision -cne $mapRevision) {
            throw 'Public backend version does not match.'
        }
        $download = Join-Path $stage 'public-verify.bin'
        Invoke-WebRequest -UseBasicParsing -Uri "$BaseUrl/?v=$CacheKey" -Headers @{'Cache-Control'='no-cache'} -OutFile $download -TimeoutSec 8 -ErrorAction Stop
        if ((Get-FileHash $download -Algorithm SHA256).Hash -cne (Get-FileHash (Join-Path $BuiltDist 'index.html') -Algorithm SHA256).Hash) {
            throw 'Public HTML differs from the newly built release.'
        }
        foreach ($bundle in $MapBundles) {
            Invoke-WebRequest -UseBasicParsing -Uri "$BaseUrl/assets/$($bundle.Name)?v=$CacheKey" -Headers @{'Cache-Control'='no-cache'} -OutFile $download -TimeoutSec 8 -ErrorAction Stop
            if ((Get-FileHash $download -Algorithm SHA256).Hash -cne (Get-FileHash $bundle.FullName -Algorithm SHA256).Hash) {
                throw "Public map JavaScript differs from the newly built release: $($bundle.Name)"
            }
        }
        return $true
    } catch {
        Write-Warning "Client-side check of $BaseUrl failed: $($_.Exception.Message)"
        return $false
    }
}

function New-DeltaArchive {
    param([string]$Archive)

    $delta = Join-Path $stage 'delta'
    $deltaPayload = Join-Path $delta 'payload'
    New-Item -ItemType Directory -Path $deltaPayload -Force | Out-Null
    $deltaScript = (Join-Path $PSScriptRoot 'Release-Delta.py')
    $source = [IO.File]::ReadAllText($deltaScript).Replace("`r", '')
    $encoded = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($source))
    $inventoryCommand = 'umask 077; printf %s ' + $encoded + ' | base64 -d | flock -s -n "$HOME/lrt-compose/.lrt-deploy.lock" python3 - inventory "$HOME/lrt-compose"'

    Write-Host 'Checking the current server release (file hashes and JAR chunks)...'
    $lines = & ssh.exe -p "$Port" $remote $inventoryCommand
    if ($LASTEXITCODE -ne 0) { throw 'Could not read the current server release. No update uploaded.' }
    $inventory = ($lines -join "`n") | ConvertFrom-Json
    if ($inventory.version -ne 1) { throw 'Unexpected server inventory format.' }

    $oldFiles = [Collections.Generic.Dictionary[string,object]]::new([StringComparer]::Ordinal)
    foreach ($file in $inventory.files) { $oldFiles.Add([string]$file.path, $file) }

    $manifestFiles = @()
    $changed = 0
    $reused = 0
    $jarDelta = $false
    [long]$fullSize = 0

    foreach ($file in (Get-ChildItem -LiteralPath $payload -Recurse -File -Force)) {
        $relative = $file.FullName.Substring($payload.Length + 1).Replace('\','/')
        $hash = (Get-FileHash -LiteralPath $file.FullName -Algorithm SHA256).Hash.ToLowerInvariant()
        $fullSize += $file.Length
        $manifestFiles += [ordered]@{ path = $relative; size = $file.Length; sha256 = $hash }

        if ($oldFiles.ContainsKey($relative) -and $oldFiles[$relative].sha256 -ceq $hash -and
            $oldFiles[$relative].size -eq $file.Length) {
            $reused++
            continue
        }
        $changed++

        if ($relative -ceq 'artifacts/backend.jar' -and @($inventory.jar_chunks).Count -gt 0) {
            $baseline = Join-Path $stage 'jar-baseline.tsv'
            $rows = @($inventory.jar_chunks | ForEach-Object {
                "$($_.sha256)`t$($_.offset)`t$($_.size)"
            })
            [IO.File]::WriteAllLines($baseline, [string[]]$rows, [Text.UTF8Encoding]::new($false))
            try {
                $java = if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME 'bin/java.exe'))) {
                    Join-Path $env:JAVA_HOME 'bin/java.exe'
                } else { (Get-Command java.exe -ErrorAction Stop).Source }
                & $java (Join-Path $PSScriptRoot 'JarDelta.java') $file.FullName $baseline $delta
                if ($LASTEXITCODE -eq 0) {
                    $jarDelta = $true
                    continue
                }
                Write-Host 'JAR delta unavailable or not economical; uploading this JAR only.'
            } catch {
                Write-Host 'JAR delta unavailable; uploading this JAR only.'
            }
            foreach ($path in @('chunks','jar.plan.tsv')) {
                $item = Join-Path $delta $path
                if (Test-Path -LiteralPath $item) { Remove-Item -LiteralPath $item -Recurse -Force }
            }
        }

        $destination = Join-Path $deltaPayload $relative
        New-Item -ItemType Directory -Path (Split-Path -Parent $destination) -Force | Out-Null
        Copy-Item -LiteralPath $file.FullName -Destination $destination
    }

    $manifest = [ordered]@{ version = 1; jar_delta = $jarDelta; files = $manifestFiles }
    [IO.File]::WriteAllText((Join-Path $delta 'manifest.json'),
        ($manifest | ConvertTo-Json -Depth 6 -Compress), [Text.UTF8Encoding]::new($false))
    Invoke-Checked 'tar.exe' @('-czf',$Archive,'-C',$delta,'.')
    $archiveSize = (Get-Item -LiteralPath $Archive).Length
    Write-Host ("Release files: {0} changed, {1} reused." -f $changed,$reused)
    Write-Host ("Upload: {0:N2} MB (full uncompressed release: {1:N2} MB)." -f ($archiveSize / 1MB),($fullSize / 1MB))
}

try {
    if ($Deploy -and $FirstInstall) { throw 'Use -Deploy or -FirstInstall, not both.' }
    # Every normal update uses the verified incremental deployment path.
    if (!$FirstInstall) { $Deploy = $true }

    foreach ($tool in @('ssh.exe','scp.exe','tar.exe')) {
        if (!(Get-Command $tool -ErrorAction SilentlyContinue)) { throw "Missing Windows command: $tool" }
    }
    if ($JavaHome) { $env:JAVA_HOME = $JavaHome }
    if (!$MavenPath) {
        $maven = Get-Command mvn.cmd -ErrorAction SilentlyContinue
        if ($maven) { $MavenPath = $maven.Source }
        else {
            $candidates = @(
                "$env:ProgramFiles\JetBrains\IntelliJ IDEA*\plugins\maven\lib\maven3\bin\mvn.cmd",
                "$env:LOCALAPPDATA\Programs\IntelliJ IDEA*\plugins\maven\lib\maven3\bin\mvn.cmd"
            )
            $found = Get-Item -Path $candidates -ErrorAction SilentlyContinue | Select-Object -First 1
            if ($found) { $MavenPath = $found.FullName }
        }
    }
    if (!$MavenPath -or !(Test-Path -LiteralPath $MavenPath)) {
        throw 'Maven not found. In IDEA Settings > Build Tools > Maven, find Maven home; rerun with -MavenPath "full-path\bin\mvn.cmd".'
    }
    foreach ($tool in @('node.exe','npm.cmd')) {
        if (!(Get-Command $tool -ErrorAction SilentlyContinue)) { throw "Missing local tool: $tool" }
    }
    $nodeVersion = [version](& node.exe -p process.versions.node)
    if ($nodeVersion -lt [version]'20.19.0') { throw 'Use Node.js 22 LTS (at least 22.12 recommended) for the frontend build.' }
    if ($nodeVersion.Major -eq 22 -and $nodeVersion -lt [version]'22.12.0') { throw 'Please update Node.js 22 to at least 22.12.' }

    New-Item -ItemType Directory -Path $payload -Force | Out-Null
    if ($Deploy) {
        # Send only the release inputs, never other deployment files or runtime data.
        foreach ($path in @(
            'compose.yaml', '.dockerignore',
            'deploy/docker/application-container.yml',
            'deploy/docker/Dockerfile.backend',
            'deploy/docker/Dockerfile.web',
            'deploy/docker/nginx.conf'
        )) { Copy-Relative $path }
    } else {
        foreach ($path in @('compose.yaml','.dockerignore','deploy/docker')) { Copy-Relative $path }
    }
    if ($FirstInstall) {
        Write-Host 'The initial SQL and media contain existing accounts and data. Only transfer if authorized.'
        if ((Read-Host 'Type IMPORT to include the SQL and existing media') -cne 'IMPORT') {
            throw 'Canceled. No files uploaded.'
        }
        Copy-Relative 'project322.sql'
        Copy-Relative 'files'
        if (Test-Path (Join-Path $root 'system/files')) { Copy-Relative 'system/files' }
    }

    # Build from current source in a separate temporary directory; refresh only local web dist after a valid build.
    $backendBuild = Join-Path $stage 'backend-build'
    $frontendBuild = Join-Path $stage 'frontend-build'
    New-Item -ItemType Directory -Path $backendBuild,$frontendBuild -Force | Out-Null
    Copy-Item -LiteralPath (Join-Path $root 'system/springboot/pom.xml') -Destination $backendBuild
    Copy-Item -LiteralPath (Join-Path $root 'system/springboot/src') -Destination $backendBuild -Recurse
    Copy-Item -LiteralPath (Join-Path $root 'deploy/docker/application-container.yml') -Destination (Join-Path $backendBuild 'src/main/resources/application.yml') -Force

    Write-Host 'Building backend locally with Maven (JDK 21)...'
    Push-Location $backendBuild
    try { Invoke-Checked $MavenPath @('-B','-ntp','clean','package') } finally { Pop-Location }
    $jar = Join-Path $backendBuild 'target/springboot-0.0.1-SNAPSHOT.jar'
    if (!(Test-Path -LiteralPath $jar)) { throw 'Executable JAR not found.' }
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $zip = [IO.Compression.ZipFile]::OpenRead($jar)
    try {
        if (!$zip.GetEntry('BOOT-INF/classes/com/example/service/ResetPasswordPolicy.class')) {
            throw 'Current reset-password policy missing from executable JAR.'
        }
        $entry = $zip.GetEntry('BOOT-INF/classes/application.yml')
        if (!$entry) { throw 'JAR is not a configured Spring Boot executable.' }
        $reader = [IO.StreamReader]::new($entry.Open())
        try { $config = $reader.ReadToEnd() } finally { $reader.Dispose() }
        if (!$config.Contains('configtree:/run/secrets/') -or !$config.Contains('jdbc:mysql://db:3306/project322')) {
            throw 'JAR does not contain the expected container configuration.'
        }
    } finally { $zip.Dispose() }

    foreach ($path in @('package.json','package-lock.json','index.html','vite.config.js','jsconfig.json','.env.production','src','public')) {
        Copy-Item -LiteralPath (Join-Path $root "system/vue/$path") -Destination $frontendBuild -Recurse
    }
    if (Test-Path (Join-Path $root 'system/vue/.env.local')) {
        Copy-Item -LiteralPath (Join-Path $root 'system/vue/.env.local') -Destination $frontendBuild
    }
    Write-Host 'Building frontend locally with npm...'
    Push-Location $frontendBuild
    try {
        Invoke-Checked 'npm.cmd' @('ci')
        $env:VITE_BASE_URL = '/api'
        Invoke-Checked 'npm.cmd' @('run','build')
    } finally { Pop-Location }
    $builtDist = Join-Path $frontendBuild 'dist'
    if (!(Test-Path (Join-Path $builtDist 'index.html'))) { throw 'Frontend build missing index.html.' }
    # Fail before upload if the bundle actually being deployed is missing the
    # new map feature, even if the project source files themselves are correct.
    $mapBundles = @(Get-ChildItem -LiteralPath (Join-Path $builtDist 'assets') -File -Filter '*.js' |
        Where-Object {
            (Select-String -LiteralPath $_.FullName -SimpleMatch -Pattern $mapRevision -Quiet) -and
            (Select-String -LiteralPath $_.FullName -SimpleMatch -Pattern 'lrt-popup-more' -Quiet)
        })
    if ($mapBundles.Count -eq 0) { throw 'Built frontend is missing the current map popup and Show more feature. No files uploaded.' }
    Write-Host ("PASS: built map UI {0}: {1}" -f $mapRevision, (($mapBundles | ForEach-Object { $_.Name }) -join ', '))
    Publish-LocalWebPreview -BuiltDist $builtDist
    $artifacts = Join-Path $payload 'artifacts'
    New-Item -ItemType Directory -Path $artifacts | Out-Null
    Copy-Item -LiteralPath $jar -Destination (Join-Path $artifacts 'backend.jar')
    Copy-Item -LiteralPath (Join-Path $frontendBuild 'dist') -Destination (Join-Path $artifacts 'web') -Recurse

    $releaseId = [guid]::NewGuid().ToString('N')
    $archiveName = if ($Deploy) { ".lrt-release-$releaseId.tar.gz" } else { 'lrt-docker-source.tar.gz' }
    $archive = Join-Path $stage $archiveName
    if ($Deploy) { New-DeltaArchive $archive }
    else { Invoke-Checked 'tar.exe' @('-czf',$archive,'-C',$payload,'.') }

    if ($Deploy) {
        $helperName = ".lrt-release-$releaseId.sh"
        $helperPath = Join-Path $stage $helperName
        $helper = [IO.File]::ReadAllText((Join-Path $PSScriptRoot 'Deploy-LRT.sh')).Replace("`r", '')
        [IO.File]::WriteAllText($helperPath, $helper, [Text.UTF8Encoding]::new($false))

        $deltaHelperPath = Join-Path $stage ".lrt-release-$releaseId.py"
        $deltaHelper = [IO.File]::ReadAllText((Join-Path $PSScriptRoot 'Release-Delta.py')).Replace("`r", '')
        [IO.File]::WriteAllText($deltaHelperPath, $deltaHelper, [Text.UTF8Encoding]::new($false))

        Write-Host 'Uploading changed release files and JAR chunks only...'
        # Unique names avoid collisions. The existing project directory is private.
        Invoke-Checked 'scp.exe' @('-P',"$Port",$archive,$helperPath,$deltaHelperPath,"${remote}:~/lrt-compose/")

        # Execute a real script file, so Docker cannot accidentally consume the script on stdin.
        $command = @'
cd "$HOME/lrt-compose" || exit 1
umask 077
id=RELEASE_ID
script=".lrt-release-$id.sh"
archive=".lrt-release-$id.tar.gz"
delta_helper=".lrt-release-$id.py"
done_path=".lrt-release-$id.done"
chmod 600 -- "$script" "$archive" "$delta_helper" && bash "$script" "$id"
result=$?
if [ "$result" -eq 0 ] && [ ! -f "$done_path" ]; then
    echo 'Deployment did not reach its final health check.' >&2
    result=1
fi
rm -f -- "$script" "$archive" "$delta_helper" "$done_path"
exit "$result"
'@
        $command = $command.Replace('RELEASE_ID', $releaseId).Replace("`r", '')
        $encoded = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($command))

        Write-Host 'Deploying on the server. Enter SSH and sudo passwords when prompted.'
        Invoke-Checked 'ssh.exe' @('-p',"$Port",'-t',$remote,"printf %s $encoded | base64 -d > ~/lrt-compose/.lrt-launch-$releaseId.sh && bash ~/lrt-compose/.lrt-launch-$releaseId.sh; result=`$?; rm -f ~/lrt-compose/.lrt-launch-$releaseId.sh; exit `$result")
        Write-Host 'Server deployment verified.' -ForegroundColor Green
        $httpsReady = Test-PublicMapUrl -BaseUrl "https://${Server}" -BuiltDist $builtDist -MapBundles $mapBundles -CacheKey $releaseId
        if ($httpsReady) {
            Write-Host "PASS: public HTTPS serves the exact new map frontend and backend ($mapRevision)." -ForegroundColor Green
            Write-Host "Server URL: https://${Server}"
        } elseif (Test-PublicMapUrl -BaseUrl "http://${Server}" -BuiltDist $builtDist -MapBundles $mapBundles -CacheKey $releaseId) {
            Write-Host "PASS: public HTTP serves the exact new map frontend and backend ($mapRevision)." -ForegroundColor Green
            Write-Host "Server URL: http://${Server}"
            Write-Host 'Live QR scanning requires a browser-trusted secure context. HTTPS was not verified.'
        } else {
            Write-Warning 'Server-side release passed and is committed, but neither public client URL could be verified. Check connectivity or gateway before assuming the browser is serving the update.'
            return
        }
        Write-Host 'Reload any previously opened browser tab (Ctrl+F5) before checking the map.'  
        Write-Host 'Deployment complete.' -ForegroundColor Green
        return
    }

    Write-Host 'Uploading compiled release to the server via SSH...'
    Invoke-Checked 'ssh.exe' @('-p',"$Port",$remote,'umask 077; mkdir -p ~/.lrt-docker-inbox && chmod 700 ~/.lrt-docker-inbox')
    Invoke-Checked 'scp.exe' @('-P',"$Port",$archive,"${remote}:~/.lrt-docker-inbox/")
    $command = @'
set -e
umask 077
target="$HOME/lrt-compose"
if [ -e "$target" ]; then echo "Existing ~/lrt-compose. Not overwritten; use update only after inspecting it." >&2; exit 1; fi
incoming=$(mktemp -d "$HOME/.lrt-compose-incoming.XXXXXXXX")
tar -xzf "$HOME/.lrt-docker-inbox/lrt-docker-source.tar.gz" -C "$incoming"
test -f "$incoming/compose.yaml"
test -f "$incoming/project322.sql"
test -s "$incoming/artifacts/backend.jar"
test -f "$incoming/artifacts/web/index.html"
find "$incoming/deploy/docker" -name '*.sh' -type f -exec sed -i 's/\r$//' {} \;
mv -T "$incoming" "$target"
rm -f "$HOME/.lrt-docker-inbox/lrt-docker-source.tar.gz"
echo "Release uploaded to ~/lrt-compose."
'@
    # Remove CRLF before passing Linux shell commands. Quote the entire script as one argument.
    # SSH sends the final string to the remote user's shell.
    $command = $command.Replace("`r","")
    $encoded = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($command))
    Invoke-Checked 'ssh.exe' @('-p',"$Port",$remote,"printf %s $encoded | base64 -d | bash")
    Write-Host 'Upload complete. Next: open an SSH terminal and cd ~/lrt-compose.'
} finally {
    $env:JAVA_HOME = $originalJavaHome
    $env:VITE_BASE_URL = $originalViteUrl
    if (Test-Path $stage) { Remove-Item -LiteralPath $stage -Recurse -Force }
}
