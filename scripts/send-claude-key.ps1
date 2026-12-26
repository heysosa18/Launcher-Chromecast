# Envía la API key de Claude del portapapeles al campo abierto en la TV, sin mostrarla.
# Antes, en la TV: Preguntar a Claude -> "Poner la API key".
# Uso:  .\scripts\send-claude-key.ps1
. "$PSScriptRoot\common.ps1"

$key = ((Get-Clipboard -Raw) -replace '\s', '')
if ($key -cnotmatch '^sk-ant-[A-Za-z0-9_-]{10,}$') {
    throw 'Lo que hay en el portapapeles no parece una API key de Claude (sk-ant-...). Copiala de nuevo.'
}
$serial = & "$PSScriptRoot\connect.ps1" 6>$null | Select-Object -Last 1
$top = Invoke-AdbShell $serial 'dumpsys activity activities 2>/dev/null | grep topResumedActivity'
if ("$top" -notmatch 'dev\.heyner\.tvhome/\.ask\.ApiKeyActivity') {
    throw 'Abre primero en la TV: Preguntar a Claude -> "Poner la API key".'
}
# Por la entrada estandar, para que la clave no quede en los argumentos de adb. El # absorbe el fin de linea.
"input text $key #" | & $Adb -s $serial shell
if ($LASTEXITCODE -ne 0) { throw 'No se pudo enviar.' }
Set-Clipboard -Value ' '
Write-Host 'Enviada. En la TV veras puntos: baja y elige Guardar. El portapapeles quedo vacio.'