[CmdletBinding()]
param(
    [string]$Server = '8.134.212.9',
    [string]$User = 'developer',
    [ValidateRange(1,65535)]
    [int]$Port = 22
)

$ErrorActionPreference = 'Stop'

function Invoke-Checked {
    param([string]$Executable, [string[]]$Arguments)

    & $Executable @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "$Executable failed with exit code $LASTEXITCODE. See preceding output."
    }
}

try {
    $config = Join-Path $PSScriptRoot 'nginx.conf'
    $helper = Join-Path $PSScriptRoot 'Update-WebProxy.sh'
    $remote = "$User@$Server"
    $id = [guid]::NewGuid().ToString('N')

    foreach ($tool in @('ssh.exe','scp.exe')) {
        if (!(Get-Command $tool -ErrorAction SilentlyContinue)) { throw "Missing Windows command: $tool" }
    }

    if (!(Test-Path -LiteralPath $config) -or !(Test-Path -LiteralPath $helper)) {
        throw 'Missing network patch files.'
    }

    Write-Host 'Uploading only the Nginx configuration to the existing LRT deployment...'
    Invoke-Checked 'scp.exe' @('-P', "$Port", $config, "${remote}:~/lrt-compose/deploy/docker/nginx.conf.network-$id")

    $script = [IO.File]::ReadAllText($helper).Replace("`r",'')
    $encoded = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($script))

    Write-Host 'Updating the web container only. Enter SSH and sudo passwords when prompted.'
    # Execute a file rather than feeding a script into the stdin shared by Docker.
    # Only report success when the remote helper finishes every validation.
    $scriptPath = "~/lrt-compose/deploy/docker/.network-update-$id.sh"
    $donePath = "~/lrt-compose/deploy/docker/nginx.conf.network-$id.done"
    $command = "umask 077; printf %s $encoded | base64 -d > $scriptPath && bash $scriptPath $id; result=`$?; if [ `$result -eq 0 ] && [ ! -f $donePath ]; then echo 'Update ended before validation completed.' >&2; result=1; fi; rm -f $scriptPath $donePath; exit `$result"

    Invoke-Checked 'ssh.exe' @('-p', "$Port", '-t', $remote, $command)

    Write-Host 'Network patch applied. No backend or database restart requested.'
} catch {
    Write-Host "Network patch stopped: $($_.Exception.Message)" -ForegroundColor Red
    exit 1
}
