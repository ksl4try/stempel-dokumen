# Shared helpers for the emulator scripts (T-105).
# No SDK/ADB path is hardcoded in the repository: every tool is resolved from
# ANDROID_HOME (or ANDROID_SDK_ROOT), or from the uncommitted local.properties,
# or from PATH. Override individual tools with ADB / AAPT2 / APKSIGNER / EMULATOR.
#
#   dot-source this file:  . "$PSScriptRoot\common.ps1"
#   then use:              Invoke-Adb "shell" "getprop sys.boot_completed"

$ErrorActionPreference = 'Stop'

function Get-StempelRepoRoot {
    return (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
}

function Get-StempelSdkDir {
    if ($env:ANDROID_HOME) { return $env:ANDROID_HOME }
    if ($env:ANDROID_SDK_ROOT) { return $env:ANDROID_SDK_ROOT }
    $localProps = Join-Path (Get-StempelRepoRoot) 'local.properties'
    if (Test-Path $localProps) {
        $line = Get-Content $localProps | Where-Object { $_ -match '^\s*sdk\.dir\s*=' } | Select-Object -First 1
        if ($line) {
            $value = ($line -replace '^\s*sdk\.dir\s*=\s*', '').Trim()
            # Properties files escape ':' and '\' (e.g. C\:\\Android\\Sdk).
            $value = $value -replace '\\\\', '\' -replace '\\:', ':'
            if (Test-Path $value) { return $value }
        }
    }
    return $null
}

function Resolve-StempelTool {
    param(
        [string]$Override,
        [string]$SdkRelative,
        [string]$FallbackName
    )
    if ($Override -and (Test-Path $Override)) { return (Resolve-Path $Override).Path }
    $sdk = Get-StempelSdkDir
    if ($sdk) {
        if ($SdkRelative -like '*<build-tools>*') {
            $bt = Join-Path $sdk 'build-tools'
            if (Test-Path $bt) {
                $dir = Get-ChildItem $bt -Directory | Sort-Object Name -Descending | Select-Object -First 1
                if ($dir) {
                    $candidate = Join-Path $dir.FullName ($SdkRelative -replace '.*<build-tools>[\\/]', '')
                    if (Test-Path $candidate) { return $candidate }
                }
            }
        } else {
            $candidate = Join-Path $sdk $SdkRelative
            if (Test-Path $candidate) { return $candidate }
        }
    }
    $cmd = Get-Command $FallbackName -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    return $null
}

function Get-Adb {
    $adb = Resolve-StempelTool -Override $env:ADB -SdkRelative 'platform-tools\adb.exe' -FallbackName 'adb'
    if (-not $adb) { throw 'adb not found. Set ANDROID_HOME or ADB.' }
    return $adb
}

function Get-Aapt2 {
    $tool = Resolve-StempelTool -Override $env:AAPT2 -SdkRelative 'build-tools\<build-tools>\aapt2.exe' -FallbackName 'aapt2'
    if (-not $tool) { throw 'aapt2 not found. Set ANDROID_HOME or AAPT2.' }
    return $tool
}

function Get-Apksigner {
    $tool = Resolve-StempelTool -Override $env:APKSIGNER -SdkRelative 'build-tools\<build-tools>\apksigner.bat' -FallbackName 'apksigner'
    if (-not $tool) { throw 'apksigner not found. Set ANDROID_HOME or APKSIGNER.' }
    return $tool
}

function Get-Emulator {
    $tool = Resolve-StempelTool -Override $env:EMULATOR -SdkRelative 'emulator\emulator.exe' -FallbackName 'emulator'
    if (-not $tool) { throw 'emulator not found. Set ANDROID_HOME or EMULATOR.' }
    return $tool
}

function Get-StempelSerial {
    if ($env:ANDROID_SERIAL) { return $env:ANDROID_SERIAL }
    $adb = Get-Adb
    $lines = & $adb devices | Select-Object -Skip 1 | Where-Object { $_ -match '\sdevice\s*$' }
    if (-not $lines) { throw 'No Android device/emulator is online. Start the AVD first (scripts\start-emulator.ps1) or set ANDROID_SERIAL.' }
    return (($lines | Select-Object -First 1) -split '\s+')[0]
}

function Invoke-Adb {
    param([Parameter(ValueFromRemainingArguments = $true)][string[]]$AdbArgs)
    $adb = Get-Adb
    $serial = Get-StempelSerial
    # adb writes progress and some messages to stderr; with ErrorActionPreference=Stop that
    # would abort whenever the caller pipes or captures output. Merge both streams as text.
    $ErrorActionPreference = 'Continue'
    $output = & $adb -s $serial @AdbArgs 2>&1
    $code = $LASTEXITCODE
    $text = ($output | ForEach-Object { "$_" })
    if ($code -ne 0) { throw "adb $($AdbArgs -join ' ') failed with exit code $code`n$($text -join "`n")" }
    return $text
}

function Invoke-AdbText {
    param([Parameter(ValueFromRemainingArguments = $true)][string[]]$AdbArgs)
    $adb = Get-Adb
    $serial = Get-StempelSerial
    $ErrorActionPreference = 'Continue'
    $output = & $adb -s $serial @AdbArgs 2>&1
    $code = $LASTEXITCODE
    $text = ($output | ForEach-Object { "$_" }) -join "`n"
    if ($code -ne 0) { throw "adb $($AdbArgs -join ' ') failed with exit code $code`n$text" }
    return $text.Trim()
}

function Get-StempelGradle {
    $root = Get-StempelRepoRoot
    if ($IsWindows -or $env:OS -eq 'Windows_NT') { return (Join-Path $root 'gradlew.bat') }
    return (Join-Path $root 'gradlew')
}

function Invoke-StempelGradle {
    param([Parameter(ValueFromRemainingArguments = $true)][string[]]$GradleArgs)
    $root = Get-StempelRepoRoot
    $gradle = Get-StempelGradle
    Push-Location $root
    try {
        & $gradle @GradleArgs
        if ($LASTEXITCODE -ne 0) { throw "gradlew $($GradleArgs -join ' ') failed with exit code $LASTEXITCODE" }
    } finally {
        Pop-Location
    }
}
