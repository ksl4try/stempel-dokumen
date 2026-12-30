# T-105: push the synthetic samples (testdata/samples) to the emulator and make them
# visible to the system Photo Picker (MediaStore scan).
#
#   .\scripts\push-samples.ps1                 # pushes every *.jpg / *.png / *.webp sample and scans it
#   .\scripts\push-samples.ps1 -Clean          # removes the device folder first
#   .\scripts\push-samples.ps1 -Source <dir> -DeviceDir /sdcard/Pictures/StempelUji
#
# rusak.jpg (deliberately corrupt) is pushed for error-path tests but is never indexed.
#
# Uses only ANDROID_HOME / ADB / ANDROID_SERIAL from the environment (see common.ps1).

param(
    [string]$Source = '',
    [string]$DeviceDir = '/sdcard/Pictures/StempelUji',
    [string[]]$Names = @(),
    [switch]$Clean
)

. "$PSScriptRoot\common.ps1"

$root = Get-StempelRepoRoot
if (-not $Source) { $Source = Join-Path $root 'testdata\samples' }
if (-not (Test-Path $Source)) { throw "Sample directory not found: $Source" }

$remoteDir = $DeviceDir.TrimEnd('/')
Invoke-Adb 'shell' 'mkdir' '-p' $remoteDir | Out-Null
if ($Clean) {
    # Delete only the files this script owns (keep the folder itself).
    Invoke-Adb 'shell' "rm -f $remoteDir/*" | Out-Null
}

$files = @(Get-ChildItem -Path $Source -File | Where-Object { $_.Extension -in '.jpg', '.jpeg', '.png', '.webp' })
if ($Names.Count -gt 0) {
    $files = @($Names | ForEach-Object {
        $name = $_
        $match = $files | Where-Object { $_.Name -eq $name }
        if (-not $match) { throw "Sample not found: $name" }
        $match
    })
}
if (-not $files) { throw "No image files in $Source" }

$pushed = 0
foreach ($file in $files) {
    Invoke-Adb 'push' $file.FullName "$remoteDir/$($file.Name)" | Out-Null
    # Ask MediaProvider to index the new file so the system Photo Picker lists it.
    # (MEDIA_SCANNER_SCAN_FILE broadcasts are restricted on Android 14+; the provider's
    # own scan_file call is the supported shell path on API 36.)
    Invoke-AdbText 'shell' 'content' 'call' '--uri' 'content://media' '--method' 'scan_file' '--arg' "$remoteDir/$($file.Name)" | Out-Null
    $pushed++
    Write-Host "  pushed $($file.Name)"
}

# Media scanning is asynchronous: wait until every readable sample shows up in
# MediaStore.images (the deliberately corrupt sample is pushed for picker-error tests but is
# never indexed).
$expected = @($files | Where-Object { $_.Name -notmatch '^rusak\.' } | ForEach-Object { $_.Name })
$relDir = $remoteDir -replace '^/sdcard/', ''
$deadline = (Get-Date).AddSeconds(30)
do {
    $rows = @((Invoke-AdbText 'shell' 'content' 'query' '--uri' 'content://media/external/images/media' '--projection' '_display_name:relative_path') -split "`r?`n")
    $indexed = @($rows | Where-Object { $_ -match "relative_path=$([regex]::Escape($relDir))/" })
    $missing = @($expected | Where-Object { $name = $_; -not ($indexed | Where-Object { $_ -match "_display_name=$([regex]::Escape($name))\b" }) })
    if ($missing.Count -eq 0) { break }
    Start-Sleep -Milliseconds 700
} while ((Get-Date) -lt $deadline)

if ($missing.Count -gt 0) {
    throw "MediaStore did not index: $($missing -join ', ')"
}
Write-Host "Pushed $pushed sample(s) to $remoteDir; MediaStore indexed $($expected.Count) readable image(s)."
