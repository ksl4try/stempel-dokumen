# T-105 / T-601: build an APK, report size + SHA-256, copy it to dist\ and optionally install and
# launch it on the connected emulator/device.
#
#   .\scripts\package.ps1                      # debug APK -> dist\stempel-dokumen-debug.apk
#   .\scripts\package.ps1 -Build release       # release APK -> dist\stempel-dokumen-release.apk
#   .\scripts\package.ps1 -Build release -Install -Launch
#
# Release signing uses the gitignored keystore.properties in the repo root (see README).

param(
    [ValidateSet('debug', 'release')]
    [string]$Build = 'debug',
    [switch]$Install,
    [switch]$Launch
)

. "$PSScriptRoot\common.ps1"

$root = Get-StempelRepoRoot
$task = if ($Build -eq 'release') { ':app:assembleRelease' } else { ':app:assembleDebug' }
Invoke-StempelGradle $task '--console=plain'

$apkDir = if ($Build -eq 'release') { 'release' } else { 'debug' }
$apk = Join-Path $root "app\build\outputs\apk\$apkDir\app-$Build.apk"
if (-not (Test-Path $apk)) { throw "APK not found: $apk" }

$dist = Join-Path $root 'dist'
New-Item -ItemType Directory -Force -Path $dist | Out-Null
$dest = Join-Path $dist "stempel-dokumen-$Build.apk"
Copy-Item $apk $dest -Force

$file = Get-Item $dest
$hash = (Get-FileHash -Algorithm SHA256 -Path $dest).Hash.ToLowerInvariant()
Write-Host ("APK      : {0}" -f $dest)
Write-Host ("Size     : {0:N0} bytes ({1:N2} MB)" -f $file.Length, ($file.Length / 1MB))
Write-Host ("SHA-256  : {0}" -f $hash)

if ($Build -eq 'release') {
    $apksigner = Get-Apksigner
    & $apksigner verify --verbose --print-certs $dest
    if ($LASTEXITCODE -ne 0) { throw 'apksigner verify failed' }
    $aapt2 = Get-Aapt2
    $perms = & $aapt2 dump permissions $dest
    Write-Host 'aapt2 dump permissions:'
    Write-Host $perms
}

if ($Install) {
    Invoke-Adb 'install' '-r' $dest
    Write-Host 'Installed.'
}
if ($Launch) {
    Invoke-Adb 'shell' 'am' 'start' '-n' 'com.stempeldokumen.app/.MainActivity' | Out-Null
    Write-Host 'Launched.'
}
