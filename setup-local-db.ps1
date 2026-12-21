$ErrorActionPreference = 'Stop'

function ConvertToPropertyValue([string] $value) {
    $encoded = New-Object System.Text.StringBuilder

    foreach ($character in $value.ToCharArray()) {
        [void] $encoded.Append(('\u{0:X4}' -f [int] $character))
    }

    return $encoded.ToString()
}

$configDir = Join-Path $HOME '.lrt-community-hub'
$configFile = Join-Path $configDir 'database.properties'
if (-not [string]::IsNullOrWhiteSpace($env:LRT_DB_CONFIG_FILE)) {
    $configFile = [IO.Path]::GetFullPath($env:LRT_DB_CONFIG_FILE)
    if ([IO.Path]::GetExtension($configFile) -ne '.properties') {
        throw 'LRT_DB_CONFIG_FILE must point to a .properties file.'
    }
    $configDir = Split-Path -Parent $configFile
}

if (Test-Path -LiteralPath $configFile) {
    $answer = Read-Host 'Local database configuration already exists. Replace it? (y/N)'
    if ($answer -ne 'y') {
        Write-Host 'Existing configuration retained.'
        exit 0
    }
}

$dbHost = Read-Host 'MySQL host [localhost]'
if ([string]::IsNullOrWhiteSpace($dbHost)) {
    $dbHost = 'localhost'
}
$dbHost = $dbHost.Trim()

if ($dbHost -notmatch '^[A-Za-z0-9.-]+$' -and $dbHost -notmatch '^\[[0-9A-Fa-f:]+\]$') {
    throw 'Invalid MySQL host. Use a hostname, IPv4 address or bracketed IPv6 address.'
}

$dbPort = Read-Host 'MySQL port [3306]'
if ([string]::IsNullOrWhiteSpace($dbPort)) {
    $dbPort = '3306'
}
$portNumber = 0
if (-not [int]::TryParse($dbPort, [ref] $portNumber) -or $portNumber -lt 1 -or $portNumber -gt 65535) {
    throw 'MySQL port must be between 1 and 65535.'
}

$dbName = Read-Host 'MySQL database name [project322]'
if ([string]::IsNullOrWhiteSpace($dbName)) {
    $dbName = 'project322'
}
$dbName = $dbName.Trim()

if ($dbName -notmatch '^[A-Za-z0-9_-]+$') {
    throw 'Invalid database name. Use letters, numbers, underscores or hyphens.'
}

$dbUsername = Read-Host 'MySQL username [root]'
if ([string]::IsNullOrWhiteSpace($dbUsername)) {
    $dbUsername = 'root'
}

$securePassword = Read-Host 'Current MySQL password (input hidden)' -AsSecureString
$pointer = [IntPtr]::Zero

try {
    $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($securePassword)
    $dbPassword = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)

    $lines = [string[]] @(
        ('lrt.db.host=' + (ConvertToPropertyValue $dbHost))
        ('lrt.db.port=' + $portNumber)
        ('lrt.db.name=' + (ConvertToPropertyValue $dbName))
        ('lrt.db.username=' + (ConvertToPropertyValue $dbUsername))
        ('lrt.db.password=' + (ConvertToPropertyValue $dbPassword))
    )

    New-Item -ItemType Directory -Path $configDir -Force | Out-Null
    [IO.File]::WriteAllLines($configFile, $lines, [Text.Encoding]::ASCII)

    Write-Host 'Local configuration saved outside the Git repository.'
    Write-Host 'Keep database.properties private. It is not encrypted.'
}
finally {
    if ($pointer -ne [IntPtr]::Zero) {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
    }
    if ($null -ne $securePassword) {
        $securePassword.Dispose()
    }
    Remove-Variable dbPassword, lines -ErrorAction SilentlyContinue
}
