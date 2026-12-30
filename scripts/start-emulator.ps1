# T-105: start the reference AVD headless (default) and wait until Android has booted.
# No SDK path is hardcoded: emulator/adb come from ANDROID_HOME (see common.ps1).
#
#   .\scripts\start-emulator.ps1                     # AVD from $env:STAMPEL_AVD or Medium_Phone_API_36.1
#   .\scripts\start-emulator.ps1 -Window             # show the emulator window
#   .\scripts\start-emulator.ps1 -Avd My_AVD -ColdBoot
#
# The emulator keeps running in the background; stop it with `adb emu kill`.

param(
    [string]$Avd = '',
    [switch]$Window,
    [switch]$ColdBoot
)

. "$PSScriptRoot\common.ps1"

if (-not $Avd) {
    if ($env:STAMPEL_AVD) { $Avd = $env:STAMPEL_AVD } else { $Avd = 'Medium_Phone_API_36.1' }
}

$adb = Get-Adb
$online = @(& $adb devices | Select-Object -Skip 1 | Where-Object { $_ -match '\sdevice\s*$' })
if ($online.Count -gt 0) {
    Write-Host "Device already online: $(($online[0] -split '\s+')[0])"
} else {
    $emulator = Get-Emulator
    $args = @('-avd', $Avd, '-no-audio', '-no-boot-anim', '-no-snapshot-save', '-gpu', 'swiftshader_indirect')
    if (-not $Window) { $args += '-no-window' }
    if ($ColdBoot) { $args += '-no-snapshot-load' }
    Write-Host "Starting AVD $Avd ..."
    Start-Process -FilePath $emulator -ArgumentList $args -WindowStyle Hidden | Out-Null

    $deadline = (Get-Date).AddMinutes(4)
    do {
        Start-Sleep -Seconds 3
        $devices = @(& $adb devices | Select-Object -Skip 1 | Where-Object { $_ -match '\sdevice\s*$' })
        if ($devices.Count -gt 0) {
            $boot = (& $adb -s (($devices[0] -split '\s+')[0]) shell getprop sys.boot_completed 2>$null | Out-String).Trim()
            if ($boot -eq '1') { break }
        }
    } while ((Get-Date) -lt $deadline)
    if ($boot -ne '1') { throw "AVD $Avd did not finish booting in time." }
}

# Keep the lock screen out of the way and make UI tests deterministic.
Invoke-Adb 'shell' 'input' 'keyevent' '82' | Out-Null
Invoke-Adb 'shell' 'settings' 'put' 'global' 'window_animation_scale' '0' | Out-Null
Invoke-Adb 'shell' 'settings' 'put' 'global' 'transition_animation_scale' '0' | Out-Null
Invoke-Adb 'shell' 'settings' 'put' 'global' 'animator_duration_scale' '0' | Out-Null
Write-Host "Emulator ready: $(Get-StempelSerial)"
