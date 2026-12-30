# T-105: trigger a MediaStore scan for one file or for every image in a device folder, then
# report what MediaStore.images knows about that folder (used after adb push / pull).
#
#   .\scripts\scan-media.ps1 -DeviceDir /sdcard/Pictures/StempelUji
#   .\scripts\scan-media.ps1 -File /sdcard/Pictures/StempelDokumen/Stempel_20261230_090507.jpg

param(
    [string]$DeviceDir = '',
    [string]$File = ''
)

. "$PSScriptRoot\common.ps1"

if (-not $DeviceDir -and -not $File) { throw 'Pass -DeviceDir and/or -File.' }

function Scan-One([string]$path) {
    # content call writes the indexed URI to the result bundle (or an empty bundle when the
    # provider rejects the file, e.g. a corrupt image).
    Invoke-AdbText 'shell' 'content' 'call' '--uri' 'content://media' '--method' 'scan_file' '--arg' $path | Out-Null
}

if ($File) {
    Scan-One $File
    Write-Host "Scanned $File"
}

if ($DeviceDir) {
    $dir = $DeviceDir.TrimEnd('/')
    $listing = Invoke-AdbText 'shell' "ls $dir 2>/dev/null"
    $names = @($listing -split "`r?`n" | Where-Object { $_ -match '\.(jpg|jpeg|png|webp)$' })
    if ($names.Count -eq 0) {
        Write-Host "No images found in $dir"
    } else {
        foreach ($name in $names) { Scan-One "$dir/$name" }
        $relDir = $dir -replace '^/sdcard/', ''
        $deadline = (Get-Date).AddSeconds(20)
        do {
            $rows = @((Invoke-AdbText 'shell' 'content' 'query' '--uri' 'content://media/external/images/media' '--projection' '_display_name:relative_path:width:height') -split "`r?`n")
            $indexed = @($rows | Where-Object { $_ -match "relative_path=$([regex]::Escape($relDir))/" })
            if ($indexed.Count -ge $names.Count) { break }
            Start-Sleep -Milliseconds 700
        } while ((Get-Date) -lt $deadline)
        Write-Host "Scanned $($names.Count) file(s) in $dir; MediaStore.images rows for this folder: $($indexed.Count)"
    }
}
