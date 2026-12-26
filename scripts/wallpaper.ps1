# Añade imágenes a los fondos de HeynerTV en la TV (Ajustes de HeynerTV → Fondo → "Foto").
# Con varias, la app las rota según el ajuste "Cambiar foto".
# Uso:  .\scripts\wallpaper.ps1 backups\dunas.webp, backups\espacio.jpg
#       .\scripts\wallpaper.ps1 backups\dunas.webp -Replace      (borra antes las que hubiera en la TV)
# Ideal: 1920x1080. Sirve JPG, PNG o WebP. Las imágenes no se guardan en el repositorio.
param(
    [Parameter(Mandatory = $true, Position = 0, ValueFromRemainingArguments = $true)][string[]]$Image,
    [switch]$Replace
)

. "$PSScriptRoot\common.ps1"

$RemoteDir = '/sdcard/Android/data/dev.heyner.tvhome/files'

# La app reconoce el formato por el contenido: en la TV todas se llaman fondo-<nombre>.webp.
$targets = [ordered]@{}
foreach ($file in $Image) {
    if (-not (Test-Path -LiteralPath $file -PathType Leaf)) { throw "No existe $file" }
    if ([IO.Path]::GetExtension($file) -notin '.jpg', '.jpeg', '.png', '.webp') { throw "Usa imágenes JPG, PNG o WebP: $file" }
    $name = ([IO.Path]::GetFileNameWithoutExtension($file).ToLower() -replace '[^a-z0-9]+', '-').Trim('-')
    if (-not $name) { throw "El nombre necesita letras o números: $file" }
    $remote = if ($name -eq 'fondo') { 'fondo.webp' } else { "fondo-$name.webp" }
    if ($targets.Contains($remote)) { throw "Dos imágenes quedarían con el mismo nombre ($remote); cambia uno." }
    $targets[$remote] = $file
}

$serial = & "$PSScriptRoot\connect.ps1" | Select-Object -Last 1
if ($Replace) { Invoke-AdbShell $serial "rm -f $RemoteDir/fondo*.webp" | Out-Null }
foreach ($remote in $targets.Keys) {
    & $Adb -s $serial push $targets[$remote] "$RemoteDir/$remote"
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo copiar a la TV (¿HeynerTV está instalada y se abrió una vez?).' }
}
Write-Host 'Fotos en la TV. Se usan con el ajuste Fondo en "Foto"; "Cambiar foto" elige cada cuánto rotan.'
