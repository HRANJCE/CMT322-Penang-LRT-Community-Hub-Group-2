$ErrorActionPreference = 'Stop'

function ConvertToPropertyValue([string] $value) {
    $encoded = New-Object System.Text.StringBuilder

    foreach ($character in $value.ToCharArray()) {
        [void] $encoded.Append(('\u{0:X4}' -f [int] $character))
    }

    return $encoded.ToString()
}

$configDir = Join-Path $env:USERPROFILE '.lrt-community-hub'
$configFile = Join-Path $configDir 'database.properties'

if (Test-Path -LiteralPath $configFile) {
    $answer = Read-Host 'Local database configuration already exists. Replace it? (y/N)'
    if ($answer -ne 'y') {
        Write-Host 'Existing configuration retained.'
        exit 0
    }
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
