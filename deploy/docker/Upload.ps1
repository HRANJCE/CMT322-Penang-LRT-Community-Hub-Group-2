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

try {
    if ($Deploy -and $FirstInstall) { throw 'Use -Deploy or -FirstInstall, not both.' }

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

    # Build from current source in a separate temporary directory; leave local project unchanged.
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
    if (!(Test-Path (Join-Path $frontendBuild 'dist/index.html'))) { throw 'Frontend build missing index.html.' }
    $artifacts = Join-Path $payload 'artifacts'
    New-Item -ItemType Directory -Path $artifacts | Out-Null
    Copy-Item -LiteralPath $jar -Destination (Join-Path $artifacts 'backend.jar')
    Copy-Item -LiteralPath (Join-Path $frontendBuild 'dist') -Destination (Join-Path $artifacts 'web') -Recurse

    $releaseId = [guid]::NewGuid().ToString('N')
    $archiveName = if ($Deploy) { ".lrt-release-$releaseId.tar.gz" } else { 'lrt-docker-source.tar.gz' }
    $archive = Join-Path $stage $archiveName
    Invoke-Checked 'tar.exe' @('-czf',$archive,'-C',$payload,'.')

    if ($Deploy) {
        $helperName = ".lrt-release-$releaseId.sh"
        $helperPath = Join-Path $stage $helperName
        $helper = [IO.File]::ReadAllText((Join-Path $PSScriptRoot 'Deploy-LRT.sh')).Replace("`r", '')
        [IO.File]::WriteAllText($helperPath, $helper, [Text.UTF8Encoding]::new($false))

        Write-Host 'Uploading compiled release to the existing LRT deployment...'
        # Unique names avoid collisions. The existing project directory is private.
        Invoke-Checked 'scp.exe' @('-P',"$Port",$archive,$helperPath,"${remote}:~/lrt-compose/")

        # Execute a real script file, so Docker cannot accidentally consume the script on stdin.
        $command = @'
cd "$HOME/lrt-compose" || exit 1
umask 077
id=RELEASE_ID
script=".lrt-release-$id.sh"
archive=".lrt-release-$id.tar.gz"
done_path=".lrt-release-$id.done"
chmod 600 -- "$script" "$archive" && bash "$script" "$id"
result=$?
if [ "$result" -eq 0 ] && [ ! -f "$done_path" ]; then
    echo 'Deployment did not reach its final health check.' >&2
    result=1
fi
rm -f -- "$script" "$archive" "$done_path"
exit "$result"
'@
        $command = $command.Replace('RELEASE_ID', $releaseId).Replace("`r", '')
        $encoded = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($command))

        Write-Host 'Deploying on the server. Enter SSH and sudo passwords when prompted.'
        Invoke-Checked 'ssh.exe' @('-p',"$Port",'-t',$remote,"printf %s $encoded | base64 -d > ~/lrt-compose/.lrt-launch-$releaseId.sh && bash ~/lrt-compose/.lrt-launch-$releaseId.sh; result=`$?; rm -f ~/lrt-compose/.lrt-launch-$releaseId.sh; exit `$result")
        Write-Host 'Deployment complete.' -ForegroundColor Green
        Write-Host "Server URL: http://${Server}"
        return
    }

    Write-Host 'Uploading compiled release to the server via SSH...'
    Invoke-Checked 'ssh.exe' @('-p',"$Port",$remote,'umask 077; mkdir -p ~/.lrt-docker-inbox && chmod 700 ~/.lrt-docker-inbox')
    Invoke-Checked 'scp.exe' @('-P',"$Port",$archive,"${remote}:~/.lrt-docker-inbox/")
    if ($FirstInstall) {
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
    } else {
        $command = @'
set -e
umask 077
target="$HOME/lrt-compose"
test -f "$target/compose.yaml" && test -d "$target/runtime" || { echo "No initialized project. Start with -FirstInstall." >&2; exit 1; }
incoming=$(mktemp -d "$HOME/.lrt-compose-incoming.XXXXXXXX")
tar -xzf "$HOME/.lrt-docker-inbox/lrt-docker-source.tar.gz" -C "$incoming"
test -f "$incoming/compose.yaml"
test -s "$incoming/artifacts/backend.jar"
test -f "$incoming/artifacts/web/index.html"
find "$incoming/deploy/docker" -name '*.sh' -type f -exec sed -i 's/\r$//' {} \;
backup=$(mktemp -d "$HOME/lrt-compose-source-backup.XXXXXXXX")
mkdir -p "$backup/system" "$backup/deploy"
for path in artifacts deploy/docker compose.yaml .dockerignore; do
    if [ -e "$target/$path" ]; then mv "$target/$path" "$backup/$path"; fi
    mv "$incoming/$path" "$target/$path"
done
rm -f "$HOME/.lrt-docker-inbox/lrt-docker-source.tar.gz"
rm -rf "$incoming"
echo "Updated release; previous release retained in $backup."
echo "Existing runtime/secrets, uploaded media and MySQL volume unchanged."
'@
    }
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
