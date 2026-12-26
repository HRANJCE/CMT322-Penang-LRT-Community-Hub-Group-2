[CmdletBinding()]
param(
    [string]$Server = '8.134.212.9',
    [string]$User = 'developer',
    [ValidateRange(1,65535)]
    [int]$Port = 22,
    [string]$MavenPath,
    [string]$JavaHome
)

$ErrorActionPreference = 'Stop'

try {
    & (Join-Path $PSScriptRoot 'Upload.ps1') @PSBoundParameters -Deploy
} catch {
    Write-Host "Deployment stopped: $($_.Exception.Message)" -ForegroundColor Red
    exit 1
}
