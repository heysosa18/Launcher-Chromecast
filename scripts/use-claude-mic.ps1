# Botón de micrófono del control -> "Preguntar a Claude": hace a HeynerTV el asistente de la TV.
# Mientras esté activo, ese botón ya no abre el Asistente de Google.
# Uso:       .\scripts\use-claude-mic.ps1
# Deshacer:  .\scripts\use-claude-mic.ps1 -Undo   (vuelve el Asistente de Google)
param([switch]$Undo)
. "$PSScriptRoot\common.ps1"

$Role   = 'android.app.role.ASSISTANT'
$Target = if ($Undo) { 'com.google.android.katniss' } else { 'dev.heyner.tvhome' }

$serial = & "$PSScriptRoot\connect.ps1" | Select-Object -Last 1
Invoke-AdbShell $serial "cmd role add-role-holder $Role $Target" | Out-Null
if ($Undo) {
    # El rol no siempre restaura el servicio de voz de Google.
    $service = "$Target/.search.serviceapi.KatnissVoiceInteractionService"
    Invoke-AdbShell $serial "settings put secure voice_interaction_service $service; settings put secure assistant $service" | Out-Null
}
$holder = "$(Invoke-AdbShell $serial "cmd role get-role-holders $Role")".Trim()
if ($holder -ne $Target) { throw "El asistente sigue siendo: $holder" }
Write-Host "Asistente de la TV: $holder"
if (-not $Undo) { Write-Host 'Deshacer: .\scripts\use-claude-mic.ps1 -Undo' }
