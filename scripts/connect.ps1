# Conecta con el Chromecast por ADB inalámbrico. El puerto cambia: se descubre con "adb mdns services".
# Uso:  .\scripts\connect.ps1                     (primer Android TV que anuncie ADB inalámbrico)
#       .\scripts\connect.ps1 -Ip 192.168.1.50     (o define $env:TVHOME_IP)
#       $serial = & .\scripts\connect.ps1
param([string]$Ip = $env:TVHOME_IP)

. "$PSScriptRoot\common.ps1"

# adb escribe avisos en stderr; con ErrorActionPreference=Stop, PowerShell 5.1 los convierte en
# excepción. Aquí se ignoran: lo que cuenta es la salida.
function Invoke-AdbQuiet([string[]]$AdbArgs) {
    $prev = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try { return (& $Adb @AdbArgs 2>$null | Out-String).Trim() }
    finally { $ErrorActionPreference = $prev }
}

$ipPattern = if ($Ip) { [regex]::Escape($Ip) } else { '\d{1,3}(?:\.\d{1,3}){3}' }
$pattern = '_adb-tls-connect\._tcp\s+(' + $ipPattern + ':\d+)'
$serials = @([regex]::Matches((Invoke-AdbQuiet @('mdns', 'services')), $pattern) |
    ForEach-Object { $_.Groups[1].Value } | Select-Object -Unique)
if (-not $serials) {
    throw "No se encontro el Chromecast ($Ip) en 'adb mdns services'. Revisa que Depuracion inalambrica este activa en el Chromecast."
}

# En la red puede haber teléfonos con ADB inalámbrico: solo se acepta un Android TV.
$skipped = @()
foreach ($serial in $serials) {
    $wasConnected = (Invoke-AdbQuiet @('-s', $serial, 'get-state')) -eq 'device'
    if (-not $wasConnected) {
        Invoke-AdbQuiet @('connect', $serial) | Out-Null
        if ((Invoke-AdbQuiet @('-s', $serial, 'get-state')) -ne 'device') {
            $skipped += "$serial (no conecta; puede faltar vincularlo)"
            continue
        }
    }
    $kind = Invoke-AdbQuiet @('-s', $serial, 'shell', 'getprop ro.build.characteristics')
    if (($kind -split ',') -contains 'tv') {
        Write-Host "Conectado: $serial"
        return $serial
    }
    $skipped += "$serial (no es un Android TV)"
    if (-not $wasConnected) { Invoke-AdbQuiet @('disconnect', $serial) | Out-Null }
}
throw "Ningun Android TV disponible. Descartados: $($skipped -join '; ')."
