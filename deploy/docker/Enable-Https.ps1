[CmdletBinding()]
param(
    [string]$Server = '8.134.212.9',
    [string]$User = 'developer',
    [ValidateRange(1,65535)]
    [int]$Port = 22
)
$ErrorActionPreference = 'Stop'
if ($Server -ne '8.134.212.9') { throw 'The HTTPS configuration is for the current LRT public IP only.' }
$script = [IO.File]::ReadAllText((Join-Path $PSScriptRoot 'Enable-Https.sh')).Replace("`r", '')
$encoded = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($script))
$command = 'umask 077; f=$(mktemp); printf %s ' + $encoded + ' | base64 -d > "$f" && bash "$f"; result=$?; rm -f -- "$f"; exit "$result"'
& ssh.exe -p "$Port" -t "$User@$Server" $command
if ($LASTEXITCODE -ne 0) { throw 'HTTPS setup did not pass its checks. See the terminal output.' }
