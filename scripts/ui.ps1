# QA helpers for driving the installed app through adb (E2E T-504 / release smoke T-603).
# Dot-source after common.ps1 (common.ps1 is dot-sourced again, which is harmless).
#
#   . .\scripts\ui.ps1
#   Save-Shot 'home'
#   $ui = Get-UiDump
#   Tap-Node -Text 'Pilih Foto'
#   Type-AdbText 'Persyaratan pembukaan rekening'
#   Press-Back
#
# Screenshots and UI dumps go to artifacts\shots and artifacts\ui (gitignored).

. "$PSScriptRoot\common.ps1"

$script:StempelArtifacts = Join-Path (Get-StempelRepoRoot) 'artifacts'

function Save-Shot {
    param([Parameter(Mandatory = $true)][string]$Name)
    $dir = Join-Path $script:StempelArtifacts 'shots'
    New-Item -ItemType Directory -Force -Path $dir | Out-Null
    $remote = '/data/local/tmp/qa-shot.png'
    $local = Join-Path $dir "$Name.png"
    # Capture on-device and pull the file: this keeps the PNG intact (no shell encoding).
    Invoke-Adb 'shell' 'screencap' '-p' $remote | Out-Null
    Invoke-Adb 'pull' $remote $local | Out-Null
    Invoke-Adb 'shell' 'rm' '-f' $remote | Out-Null
    Write-Host "screenshot: $local"
    return $local
}

function Get-UiDump {
    $dir = Join-Path $script:StempelArtifacts 'ui'
    New-Item -ItemType Directory -Force -Path $dir | Out-Null
    $remote = '/data/local/tmp/qa-ui.xml'
    $local = Join-Path $dir 'ui.xml'
    for ($i = 0; $i -lt 6; $i++) {
        $out = ''
        try { $out = Invoke-AdbText 'shell' 'uiautomator' 'dump' $remote } catch { $out = $_ | Out-String }
        if (Test-Path $local) { Remove-Item -Force $local }
        try { Invoke-Adb 'pull' $remote $local | Out-Null } catch { }
        if ((Test-Path $local) -and ((Get-Item $local).Length -gt 100)) {
            try { return [xml](Get-Content -LiteralPath $local -Raw -Encoding UTF8) } catch { }
        }
        Start-Sleep -Milliseconds 500
    }
    throw 'uiautomator dump failed repeatedly'
}

function Get-UiNodes {
    param($Ui, [string]$Text = '', [string]$Desc = '', [string]$Contains = '')
    $all = @($Ui.SelectNodes('//node'))
    if ($Text) { $all = @($all | Where-Object { $_.text -eq $Text }) }
    if ($Desc) { $all = @($all | Where-Object { $_.GetAttribute('content-desc') -eq $Desc }) }
    if ($Contains) { $all = @($all | Where-Object { $_.text -like "*$Contains*" -or $_.GetAttribute('content-desc') -like "*$Contains*" }) }
    return $all
}

function Get-Center {
    param($Node)
    $b = $Node.bounds
    if ($b -notmatch '^\[(\d+),(\d+)\]\[(\d+),(\d+)\]$') { throw "Unexpected bounds: $b" }
    return @([int](([int]$Matches[1] + [int]$Matches[3]) / 2), [int](([int]$Matches[2] + [int]$Matches[4]) / 2))
}

function Tap-Node {
    param($Ui, [string]$Text = '', [string]$Desc = '', [string]$Contains = '', [switch]$Optional)
    $nodes = @(Get-UiNodes -Ui $Ui -Text $Text -Desc $Desc -Contains $Contains)
    if ($nodes.Count -eq 0) {
        if ($Optional) { return $false }
        throw "UI node not found: text='$Text' desc='$Desc' contains='$Contains'"
    }
    $c = Get-Center $nodes[0]
    Invoke-Adb 'shell' 'input' 'tap' $c[0] $c[1] | Out-Null
    return $true
}

function Tap-Xy([int]$X, [int]$Y) {
    Invoke-Adb 'shell' 'input' 'tap' $X $Y | Out-Null
}

function Type-AdbText([string]$Value) {
    # `input text` cannot send spaces directly; %s is its space escape. Only ASCII is supported.
    $escaped = $Value -replace ' ', '%s'
    Invoke-Adb 'shell' 'input' 'text' $escaped | Out-Null
}

function Press-Back { Invoke-Adb 'shell' 'input' 'keyevent' '4' | Out-Null }

function Get-TopActivity {
    $line = Invoke-AdbText 'shell' 'dumpsys activity activities 2>/dev/null | grep -m 1 topResumedActivity='
    return ($line -replace '.*topResumedActivity=', '')
}

function Press-Enter { Invoke-Adb 'shell' 'input' 'keyevent' '66' | Out-Null }

function Hide-Keyboard {
    # IME may or may not be open; toggling with a no-op keycode check keeps it simple.
    $ime = Invoke-AdbText 'shell' 'dumpsys' 'input_method' | Select-String -Pattern 'mInputShown=true' -Quiet
    if ($ime) { Invoke-Adb 'shell' 'input' 'keyevent' '111' | Out-Null } # ESCAPE closes the IME
}
