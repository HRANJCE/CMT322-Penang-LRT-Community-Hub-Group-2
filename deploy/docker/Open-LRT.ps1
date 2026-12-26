[CmdletBinding()]
param(
    [string]$Server = '8.134.212.9',
    [string]$User = 'developer',
    [ValidateRange(1,65535)]
    [int]$Port = 22,
    [ValidateRange(1024,65535)]
    [int]$LocalPort = 8080,
    [string]$LanAddress,
    [switch]$PcOnly
)

$ErrorActionPreference = 'Stop'

function Test-PrivateIPv4 {
    param([string]$Address)

    return ($Address -match '^(10\.|192\.168\.|172\.(1[6-9]|2[0-9]|3[01])\.)')
}

function Get-LanCandidates {
    # Include physical Ethernet/WLAN and the Windows Wi-Fi Direct hotspot.
    # Ignore VPNs, disconnected adapters and unrelated virtual adapters.
    $adapters = @(Get-NetAdapter -IncludeHidden | Where-Object {
        $_.Status -eq 'Up' -and
        ($_.HardwareInterface -or $_.InterfaceDescription -match 'Wi-Fi Direct Virtual Adapter')
    })

    foreach ($adapter in $adapters) {
        $addresses = @(Get-NetIPAddress -InterfaceIndex $adapter.ifIndex -AddressFamily IPv4 -AddressState Preferred -ErrorAction SilentlyContinue)

        foreach ($address in $addresses) {
            if (Test-PrivateIPv4 $address.IPAddress) {
                [PSCustomObject]@{
                    Address = $address.IPAddress
                    Adapter = $adapter.Name
                    Index = $adapter.ifIndex
                }
            }
        }
    }
}

function Select-LanAddress {
    $candidates = @(Get-LanCandidates | Sort-Object Address -Unique)

    if ($candidates.Count -eq 0) {
        Write-Warning 'No active private IPv4 address found. Opening PC access only.'
        return $null
    }

    if ($candidates.Count -eq 1) {
        return $candidates[0].Address
    }

    # A computer can have Ethernet, WLAN and a hotspot at the same time.
    # The best outbound route is a useful default, but it cannot identify
    # which network the phone is connected to.
    $routeAddress = $null
    try {
        $routeAddress = Find-NetRoute -RemoteIPAddress $Server -ErrorAction Stop |
            Where-Object { $_.IPAddress } |
            Select-Object -First 1 -ExpandProperty IPAddress
    } catch {
        # The user can still choose the intended local network.
    }

    $default = 0
    Write-Host 'Select the network used by your phone (Enter = suggested; 0 = PC only):'

    for ($i = 0; $i -lt $candidates.Count; $i++) {
        $number = $i + 1
        $candidate = $candidates[$i]
        if ($candidate.Address -eq $routeAddress) { $default = $number }
        Write-Host "  $number. $($candidate.Adapter) - $($candidate.Address)"
    }

    while ($true) {
        $choice = Read-Host "Network [$default]"
        if ([string]::IsNullOrWhiteSpace($choice)) { $choice = [string]$default }

        $number = 0
        if ([int]::TryParse($choice, [ref]$number) -and $number -ge 0 -and $number -le $candidates.Count) {
            if ($number -eq 0) { return $null }
            return $candidates[$number - 1].Address
        }

        Write-Warning 'Choose a number from the list.'
    }
}

try {
    $ssh = Get-Command ssh.exe -ErrorAction Stop

    if ($PcOnly -and $LanAddress) {
        throw 'Use either -PcOnly or -LanAddress, not both.'
    }

    if ($PcOnly) {
        $LanAddress = $null
    } elseif ($LanAddress) {
        $assigned = @(Get-NetIPAddress -AddressFamily IPv4 -AddressState Preferred -ErrorAction Stop |
            Where-Object { $_.IPAddress -eq $LanAddress })

        if (!(Test-PrivateIPv4 $LanAddress) -or $assigned.Count -eq 0) {
            throw 'The override must be a private IPv4 address currently assigned to this PC.'
        }
    } else {
        $LanAddress = Select-LanAddress
    }

    $pcHost = "localhost:${LocalPort}"
    $mobileHost = if ($LanAddress) { "${LanAddress}:${LocalPort}" } else { $null }

    # Bind only loopback and the selected private interface, never all interfaces.
    $sshArguments = @(
        '-o', 'ExitOnForwardFailure=yes',
        '-o', 'ServerAliveInterval=30',
        '-o', 'ServerAliveCountMax=3',
        '-p', "$Port",
        '-t',
        '-L', "localhost:${LocalPort}:127.0.0.1:8080"
    )

    if ($mobileHost) {
        $sshArguments += @('-L', "${mobileHost}:127.0.0.1:8080")
    }

    # Check the existing HTTP site and simulate a same-origin API request.
    # This checks the server, not whether a phone can reach this PC's LAN.
    $remoteScript = @'
set -e
curl -fsS --max-time 8 http://127.0.0.1:8080/ >/dev/null || {
    echo 'Website unavailable on server port 8080.' >&2
    exit 1
}
check_origin() {
    code=$(curl -sS --max-time 8 -o /dev/null -w '%{http_code}' \
        -H "Host: $1" -H "Origin: http://$1" \
        http://127.0.0.1:8080/api/lrt/events/public/list) || {
        echo "API connection failed for $1." >&2
        exit 1
    }
    if [ "$code" != 200 ]; then
        echo "API check failed for $1 (HTTP $code). Check web proxy and backend." >&2
        exit 1
    fi
}
'@

    $remoteScript += "`ncheck_origin '$pcHost'"

    if ($mobileHost) {
        $remoteScript += "`ncheck_origin '$mobileHost'"
    }

    $remoteScript += "`nprintf '\nServer connected.\n\nPC:     http://$pcHost\n'"

    if ($mobileHost) {
        $remoteScript += "`nprintf 'Mobile: http://$mobileHost\n'"
    }

    $remoteScript += "`nprintf '\n'`nexec sleep infinity`n"
    $encoded = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($remoteScript.Replace("`r",'')))

    & $ssh.Source @sshArguments "$User@$Server" "printf %s $encoded | base64 -d | bash"

    if ($LASTEXITCODE -ne 0 -and $LASTEXITCODE -ne 130) {
        throw "SSH ended with exit code $LASTEXITCODE. Check the message above."
    }
} catch {
    Write-Host "LRT connection stopped: $($_.Exception.Message)" -ForegroundColor Red
    exit 1
}
