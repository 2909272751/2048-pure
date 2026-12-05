# Exercises the end-game overlays: play a 3x3 board to a real game over,
# check the overlay content, then resurrect the game from the overlay's undo.

param([int]$Port = 5558)

$ErrorActionPreference = 'Continue'
$project = Split-Path -Parent $PSScriptRoot
$workspace = Split-Path -Parent $project
$sdk = ''
$candidates = @()
$candidates += Get-ChildItem $workspace -Directory -Force -ErrorAction SilentlyContinue |
    ForEach-Object { Join-Path $_.FullName '.android_build_tools' }
foreach ($candidate in $candidates) {
    if (Test-Path (Join-Path $candidate 'android-sdk\platform-tools\adb.exe')) {
        $sdk = Join-Path $candidate 'android-sdk'
        break
    }
}
$adb = Join-Path $sdk 'platform-tools\adb.exe'
$serial = 'emulator-' + $Port
$evidence = Join-Path $project 'docs\evidence'
New-Item -ItemType Directory -Force -Path $evidence | Out-Null
$script:failures = 0
$script:checks = 0

function Check([string]$name, [bool]$ok, [string]$detail) {
    $script:checks++
    if ($ok) { Write-Host ('  [ok] ' + $name) } else {
        $script:failures++
        Write-Host ('  [!!] ' + $name + '  ' + $detail) -ForegroundColor Red
    }
}

function UiDump([string]$tag) {
    & $adb -s $serial shell rm -f /sdcard/ui.xml 2>&1 | Out-Null
    & $adb -s $serial shell uiautomator dump /sdcard/ui.xml 2>&1 | Out-Null
    $local = Join-Path $env:TEMP ('ui-ov-' + $Port + '.xml')
    Remove-Item $local -ErrorAction SilentlyContinue
    & $adb -s $serial pull /sdcard/ui.xml $local 2>&1 | Out-Null
    if (-not (Test-Path $local)) { return $null }
    $raw = Get-Content $local -Raw -Encoding UTF8
    Set-Content -Path (Join-Path $evidence ($tag + '.xml')) -Value $raw -Encoding UTF8
    try { return [xml]$raw } catch { return $null }
}

function TextOf([xml]$xml, [string]$idSuffix) {
    if (-not $xml) { return '' }
    foreach ($node in $xml.SelectNodes('//node')) {
        if ([string]$node.'resource-id' -like ('*' + $idSuffix)) { return [string]$node.text }
    }
    return ''
}

function FindText([xml]$xml, [string[]]$needles) {
    if (-not $xml) { return $null }
    foreach ($node in $xml.SelectNodes('//node')) {
        $value = [string]$node.text
        if (-not $value) { continue }
        foreach ($needle in $needles) {
            if ($value -eq $needle) { return $node }
        }
    }
    return $null
}

function TapNode($node) {
    if (-not $node) { return $false }
    $bounds = [string]$node.bounds
    if ($bounds -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
        $x = ([int]$matches[1] + [int]$matches[3]) / 2
        $y = ([int]$matches[2] + [int]$matches[4]) / 2
        & $adb -s $serial shell input tap ([int]$x) ([int]$y) | Out-Null
        return $true
    }
    return $false
}

function TapText([string[]]$needles) {
    $xml = UiDump 'tap'
    $node = FindText $xml $needles
    return (TapNode $node)
}

function Swipe([string]$direction) {
    $sizeText = (& $adb -s $serial shell wm size) -join ' '
    if ($sizeText -match '(\d+)x(\d+)') { $w = [int]$matches[1]; $h = [int]$matches[2] }
    else { $w = 1080; $h = 1920 }
    $cx = [int]($w / 2)
    $cy = [int]($h * 0.48)
    $delta = [int]($w * 0.22)
    switch ($direction) {
        'left'  { & $adb -s $serial shell input swipe ($cx + $delta) $cy ($cx - $delta) $cy 80 | Out-Null }
        'right' { & $adb -s $serial shell input swipe ($cx - $delta) $cy ($cx + $delta) $cy 80 | Out-Null }
        'up'    { & $adb -s $serial shell input swipe $cx ($cy + $delta) $cx ($cy - $delta) 80 | Out-Null }
        'down'  { & $adb -s $serial shell input swipe $cx ($cy - $delta) $cx ($cy + $delta) 80 | Out-Null }
    }
    Start-Sleep -Milliseconds 240
}

Write-Host '=== fresh install, 3x3 board ==='
& $adb -s $serial install -r -d (Join-Path $project 'dist\2048-Pure-1.0.0.apk') 2>&1 | Out-Null
& $adb -s $serial shell am force-stop com.pure2048.game | Out-Null
& $adb -s $serial shell pm clear com.pure2048.game | Out-Null
& $adb -s $serial logcat -c | Out-Null
& $adb -s $serial shell am start -W -n com.pure2048.game/.MainActivity 2>&1 | Out-Null
Start-Sleep -Seconds 3
& $adb -s $serial shell input tap 875 1814 | Out-Null
Start-Sleep -Milliseconds 900
if (-not (TapText @('3 × 3'))) { throw 'could not pick 3x3' }
Start-Sleep -Seconds 1

Write-Host '=== play until the board is full ==='
$won = $false
$over = $false
$dirs = @('left', 'up', 'right', 'down')
$round = 0
for ($i = 0; $i -lt 160 -and -not $over; $i++) {
    Swipe $dirs[$i % 4]
    if ($i % 2 -eq 1) {
        $xml = UiDump ('play-' + $i)
        if (-not $won -and (FindText $xml @('TARGET REACHED', '达成目标'))) {
            $won = $true
            Check 'win overlay appeared at 512' $true ''
            TapText @('KEEP GOING', '继续挑战') | Out-Null
            Start-Sleep -Milliseconds 700
        }
        if (FindText $xml @('GAME OVER', '游戏结束')) {
            $over = $true
        }
        $round++
    }
}
Start-Sleep -Milliseconds 800
$xml = UiDump 'overlay-final'
$overNode = FindText $xml @('GAME OVER', '游戏结束')
Check 'game over overlay shown' ($null -ne $overNode) 'overlay not found'
Check 'overlay shows final score' ((TextOf $xml 'overlay_score') -match '\d+') ('score=' + (TextOf $xml 'overlay_score'))
$undoBefore = TextOf $xml 'undo'
$undoNode = FindText $xml @('UNDO MOVE', '撤销一步')
Check 'overlay offers undo' ($null -ne $undoNode) 'undo button missing'

if ($undoNode) {
    TapNode $undoNode | Out-Null
    Start-Sleep -Milliseconds 1200
    $xml = UiDump 'overlay-after-undo'
    $stillOver = FindText $xml @('GAME OVER', '游戏结束')
    Check 'undo on overlay resumes the game' ($null -eq $stillOver) 'overlay still visible'
    $undoAfter = TextOf $xml 'undo'
    Check 'undo count decreased' ($undoAfter -ne $undoBefore) ('before=' + $undoBefore + ' after=' + $undoAfter)
}

$crash = ((& $adb -s $serial logcat -d AndroidRuntime:E '*:S' 2>&1) -join "`n")
Check 'no crashes during end-game flow' ($crash -notmatch 'FATAL EXCEPTION') 'AndroidRuntime error'

Write-Host ''
Write-Host ('checks=' + $script:checks + ' failures=' + $script:failures)
if ($script:failures -gt 0) { exit 1 }
Write-Host 'OVERLAY CHECKS PASSED' -ForegroundColor Green



