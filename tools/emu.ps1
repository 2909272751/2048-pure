# Headless Android emulator helper (screenshots work with this recipe).
#   -Action setup   create the AVD
#   -Action start   boot it (2 cores, 2 GB, guest software renderer)
#   -Action stop    shut it down
#   -Action status  is it booted?
#
# Why this specific recipe (learned the hard way):
#   * The aosp_atd "slim" image never composites frames here: the UI tree works
#     but screencap returns solid black. A full google_apis image renders fine.
#   * hw.gpu.enabled=no (guest software rendering) is what makes capture work in
#     this non-rendering desktop session. host/swiftshader both gave black frames.
#   * aapt2/emulator dislike non-ASCII paths -> the AVD lives under %TEMP%.
#   * ANDROID_SDK_HOME globally points at C:\Android, which is not writable;
#     it must be overridden or the emulator dies on a lock file.
#   * avdmanager refuses hand-unpacked images, so the AVD is written directly.
# ASCII only: Windows PowerShell 5.1 reads BOM-less scripts as ANSI.
param(
    [ValidateSet('setup', 'start', 'stop', 'status', 'logcat')]
    [string]$Action = 'status',
    [string]$Avd = 'pure2048_34',
    [int]$Port = 5558,
    [int]$MemoryMb = 2048,
    [int]$Cores = 2,
    [int]$BootTimeoutSec = 240,
    [string]$Sdk = 'C:\AndroidSdkCli',
    [switch]$Wipe
)

$ErrorActionPreference = 'Continue'
$project = Split-Path -Parent $PSScriptRoot
$workspace = Split-Path -Parent $project
$base = Join-Path $env:TEMP 'pure2048-full'
$avdHome = Join-Path $base 'avd'

function Step([string]$text) { Write-Host ''; Write-Host ('==> ' + $text) -ForegroundColor Cyan }
function Fail([string]$text) { Write-Host ('ERROR: ' + $text) -ForegroundColor Red; exit 1 }

# The full image lives in a second SDK on this machine.
$imageDir = Join-Path $Sdk 'system-images\android-34\google_apis\x86_64'
if (-not (Test-Path (Join-Path $imageDir 'system.img'))) {
    Fail ('Full system image not found under ' + $imageDir)
}
$emulator = Join-Path $Sdk 'emulator\emulator.exe'
$adb = Join-Path $Sdk 'platform-tools\adb.exe'
if (-not (Test-Path $emulator)) { Fail ('emulator.exe not found under ' + $Sdk) }

$env:ANDROID_SDK_ROOT = $Sdk
$env:ANDROID_HOME = $Sdk
$env:ANDROID_SDK_HOME = $base
$env:ANDROID_USER_HOME = Join-Path $base 'home\.android'
$env:ANDROID_EMULATOR_HOME = Join-Path $base 'home\.android'
$env:ANDROID_AVD_HOME = $avdHome
New-Item -ItemType Directory -Force -Path $env:ANDROID_USER_HOME, $avdHome | Out-Null

$serial = 'emulator-' + $Port

function Get-BootCompleted {
    $value = (& $adb -s $serial shell getprop sys.boot_completed 2>$null) -join ''
    return ($value.Trim() -eq '1')
}

function Wait-Boot([int]$timeoutSec) {
    $deadline = (Get-Date).AddSeconds($timeoutSec)
    while ((Get-Date) -lt $deadline) {
        if (Get-BootCompleted) { return $true }
        Start-Sleep -Seconds 3
    }
    return $false
}

function Write-Avd([string]$name) {
    $avdDir = Join-Path $avdHome ($name + '.avd')
    New-Item -ItemType Directory -Force -Path $avdDir | Out-Null
    $ini = "avd.ini.encoding=UTF-8`r`npath=$avdDir`r`npath.rel=avd\$name.avd`r`ntarget=android-34`r`n"
    [System.IO.File]::WriteAllText((Join-Path $avdHome ($name + '.ini')), $ini,
        (New-Object System.Text.ASCIIEncoding))
    $config = @"
AvdId=$name
avd.ini.displayname=$name
avd.ini.encoding=UTF-8
abi.type=x86_64
hw.cpu.arch=x86_64
hw.cpu.ncore=$Cores
hw.ramSize=$MemoryMb
image.sysdir.1=system-images/android-34/google_apis/x86_64/
tag.id=google_apis
tag.display=Google APIs
PlayStore.enabled=false
fastboot.forceColdBoot=yes
hw.lcd.width=1080
hw.lcd.height=1920
hw.lcd.density=420
hw.keyboard=yes
hw.gpu.enabled=no
hw.gpu.mode=auto
hw.audioInput=no
hw.audioOutput=no
disk.dataPartition.size=2048M
vm.heapSize=256
hw.mainKeys=no
hw.trackBall=no
"@
    [System.IO.File]::WriteAllText((Join-Path $avdDir 'config.ini'), $config,
        (New-Object System.Text.ASCIIEncoding))
}

switch ($Action) {
    'setup' {
        Step ('Creating AVD ' + $Avd)
        Write-Avd $Avd
        Write-Host ('AVD home: ' + $avdHome)
        & $emulator -list-avds
    }

    'start' {
        Step 'Starting emulator'
        if (Get-BootCompleted) {
            Write-Host 'Already booted.'
            break
        }
        $arguments = @(
            '-avd', $Avd,
            '-port', $Port,
            '-no-window',
            '-no-audio',
            '-no-boot-anim',
            '-no-snapshot',
            '-gpu', 'off',
            '-memory', $MemoryMb,
            '-cores', $Cores,
            '-no-metrics'
        )
        if ($Wipe) { $arguments += '-wipe-data' }
        Start-Process -FilePath $emulator -ArgumentList $arguments -WindowStyle Hidden
        Write-Host 'Waiting for boot...'
        if (-not (Wait-Boot $BootTimeoutSec)) {
            Fail 'Emulator did not finish booting in time.'
        }
        & $adb -s $serial shell input keyevent KEYCODE_WAKEUP | Out-Null
        & $adb -s $serial shell wm dismiss-keyguard | Out-Null
        & $adb -s $serial shell settings put system screen_off_timeout 1800000 | Out-Null
        & $adb -s $serial shell svc power stayon true | Out-Null
        Write-Host 'Booted.'
        & $adb devices
    }

    'stop' {
        Step ('Stopping ' + $serial)
        & $adb -s $serial emu kill 2>$null | Out-Null
        Start-Sleep -Seconds 4
        if (Get-BootCompleted) {
            Write-Host 'Emulator may still be shutting down.'
        } else {
            Write-Host 'Emulator stopped; image and AVD kept.'
        }
    }

    'status' {
        & $adb devices
        if (Get-BootCompleted) { Write-Host 'boot_completed=1' } else { Write-Host 'not booted' }
    }

    'logcat' {
        & $adb -s $serial logcat -d AndroidRuntime:E '*:S'
    }
}
