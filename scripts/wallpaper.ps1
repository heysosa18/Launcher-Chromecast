# Copia una imagen a la TV como fondo de HeynerTV (Ajustes de HeynerTV → Fondo → "Foto").
# Uso:  powershell -ExecutionPolicy Bypass -File scripts\wallpaper.ps1 backups\fondo.webp
# Ideal: 1920x1080. Sirve JPG, PNG o WebP. La imagen no se guarda en el repositorio.
param([Parameter(Mandatory = $true)][string]$Image)

. "$PSScriptRoot\common.ps1"

if (-not (Test-Path -LiteralPath $Image -PathType Leaf)) { throw "No existe $Image" }
if ([IO.Path]::GetExtension($Image) -notin '.jpg', '.jpeg', '.png', '.webp') { throw 'Usa una imagen JPG, PNG o WebP.' }

# La app reconoce el formato por el contenido: el nombre en la TV es siempre el mismo.
$Remote = '/sdcard/Android/data/dev.heyner.tvhome/files/fondo.webp'

$serial = & "$PSScriptRoot\connect.ps1" | Select-Object -Last 1
& $Adb -s $serial push $Image $Remote
if ($LASTEXITCODE -ne 0) { throw 'No se pudo copiar a la TV (¿HeynerTV está instalada y se abrió una vez?).' }
Write-Host 'Foto en la TV. Se ve al moverte por el dock, con el ajuste Fondo en "Foto".'
