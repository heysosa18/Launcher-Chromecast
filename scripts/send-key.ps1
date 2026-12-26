# Envía la clave del portapapeles (de Claude, de TMDB o de voz de Google) al campo abierto en la TV, sin mostrarla.
# Antes, en la TV, abre la pantalla de esa clave: Ajustes de HeynerTV, o desde "Preguntar a Claude".
# Uso:  .\scripts\send-key.ps1
. "$PSScriptRoot\common.ps1"

$key = ((Get-Clipboard -Raw) -replace '\s', '')
# Solo estos formatos: la clave se escribe en una orden de la shell de la TV.
if ($key -cnotmatch '^(sk-ant-[A-Za-z0-9_-]{10,}|AIza[A-Za-z0-9_-]{35}|AQ\.[A-Za-z0-9_-]{20,}|[0-9a-f]{32}|eyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+)$') {
    throw 'Lo que hay en el portapapeles no parece una clave de Claude, de TMDB ni de Google. Copiala de nuevo.'
}
$serial = & "$PSScriptRoot\connect.ps1" 6>$null | Select-Object -Last 1
$top = Invoke-AdbShell $serial 'dumpsys activity activities 2>/dev/null | grep topResumedActivity'
if ("$top" -notmatch 'dev\.heyner\.tvhome/\.ask\.ApiKeyActivity') {
    throw 'Abre primero en la TV la pantalla de la clave.'
}
# Por la entrada estandar, para que la clave no quede en los argumentos de adb. El # absorbe el fin de linea.
"input text $key #" | & $Adb -s $serial shell
if ($LASTEXITCODE -ne 0) { throw 'No se pudo enviar.' }
Set-Clipboard -Value ' '
Write-Host 'Enviada. En la TV veras puntos: baja y elige Guardar. El portapapeles quedo vacio.'