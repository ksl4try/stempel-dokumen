# T-105: pull saved stamps from the device (Pictures/StempelDokumen by default) to a local folder
# and print MediaStore rows plus SHA-256 + size for every pulled file.
#
#   .\scripts\pull-outputs.ps1                      # -> artifacts\exports
#   .\scripts\pull-outputs.ps1 -Clean               # empty the local destination first
#   .\scripts\pull-outputs.ps1 -Dest D:\qa\exports -DeviceDir /sdcard/Pictures/StempelDokumen

param(
    [string]$Dest = '',
    [string]$DeviceDir = '/sdcard/Pictures/StempelDokumen',
    [switch]$Clean
)

. "$PSScriptRoot\common.ps1"

$root = Get-StempelRepoRoot
if (-not $Dest) { $Dest = Join-Path $root 'artifacts\exports' }
$remoteDir = $DeviceDir.TrimEnd('/')
$relDir = $remoteDir -replace '^/sdcard/', ''

$exists = Invoke-AdbText 'shell' "[ -d $remoteDir ] && echo yes || echo no"
if ($exists -ne 'yes') {
    Write-Host "Folder $remoteDir does not exist on the device yet; nothing to pull."
    return
}

if ($Clean -and (Test-Path $Dest)) { Remove-Item -Recurse -Force $Dest }
New-Item -ItemType Directory -Force -Path $Dest | Out-Null

Invoke-Adb 'pull' $remoteDir "$Dest" | Out-Null
$pulled = Get-ChildItem -Path (Join-Path $Dest (Split-Path $remoteDir -Leaf)) -File -ErrorAction SilentlyContinue
if (-not $pulled) {
    Write-Host 'No files pulled.'
    return
}

Write-Host "MediaStore rows for $relDir/"
$rows = (Invoke-AdbText 'shell' 'content' 'query' '--uri' 'content://media/external/images/media' '--projection' '_display_name:relative_path:width:height:mime_type:is_pending') -split "`r?`n"
$rows | Where-Object { $_ -match "relative_path=$([regex]::Escape($relDir))/" } | ForEach-Object { Write-Host "  $_" }

Write-Host ''
Write-Host "Pulled $($pulled.Count) file(s) to $Dest"
foreach ($f in $pulled | Sort-Object Name) {
    $hash = (Get-FileHash -Algorithm SHA256 -Path $f.FullName).Hash.ToLowerInvariant()
    Write-Host ("  {0}  {1,10:N0} bytes  sha256={2}" -f $f.Name, $f.Length, $hash)
}
