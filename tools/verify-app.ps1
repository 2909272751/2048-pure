# Behavioural verification on the emulator using the UI Automator tree.
# The host desktop session does not render, so screenshots are unavailable;
# assertions are made against real view state (resource ids, texts, focus).
param(
    [string]$Apk = '',
    [int]$Port = 5558
)

$ErrorActionPreference = 'Continue'
$project = Split-Path -Parent $PSScriptRoot
$workspace = Split-Path -Parent $project
if ($Apk -eq '') {
    $Apk = Join-Path $project 'dist\2048-Pure-1.0.0.apk'
}

$sdk = ''
$candidates = @()
$candidates += Get-ChildItem $workspace -Directory -Force -ErrorAction SilentlyContinue |
    ForEach-Object { Join-Path $_.FullName '.android_build_tools' }
if ($env:ANDROID_SDK_ROOT) { $candidates += $env:ANDROID_SDK_ROOT }
foreach ($candidate in $candidates) {
    if (Test-Path (Join-Path $candidate 'android-sdk\platform-tools\adb.exe')) {
        $sdk = Join-Path $candidate 'android-sdk'
        break
    }
}
if ($sdk -eq '') { throw 'adb not found' }
$adb = Join-Path $sdk 'platform-tools\adb.exe'
$serial = 'emulator-' + $Port

$evidence = Join-Path $project 'docs\evidence'
New-Item -ItemType Directory -Force -Path $evidence | Out-Null
$script:failures = 0
$script:checks = 0

function Check([string]$name, [bool]$ok, [string]$detail) {
    $script:checks++
    if ($ok) {
        Write-Host ('  [ok] ' + $name)
    } else {
        $script:failures++
        Write-Host ('  [!!] ' + $name + '  ' + $detail) -ForegroundColor Red
    }
}

function UiDump([string]$tag) {
    & $adb -s $serial shell rm -f /sdcard/ui.xml 2>&1 | Out-Null
    & $adb -s $serial shell uiautomator dump /sdcard/ui.xml 2>&1 | Out-Null
    $local = Join-Path $env:TEMP ('ui-' + $Port + '.xml')
    Remove-Item $local -ErrorAction SilentlyContinue
    & $adb -s $serial pull /sdcard/ui.xml $local 2>&1 | Out-Null
    if (-not (Test-Path $local)) {
        return $null
    }
    $raw = Get-Content $local -Raw -Encoding UTF8
    Set-Content -Path (Join-Path $evidence ($tag + '.xml')) -Value $raw -Encoding UTF8
    try { return [xml]$raw } catch { return $null }
}

function NodeById([xml]$xml, [string]$idSuffix) {
    if (-not $xml) { return $null }
    foreach ($node in $xml.SelectNodes('//node')) {
        if ([string]$node.'resource-id' -like ('*' + $idSuffix)) { return $node }
    }
    return $null
}

function NodeByText([xml]$xml, [string]$text, [switch]$Exact) {
    if (-not $xml) { return $null }
    foreach ($node in $xml.SelectNodes('//node')) {
        $value = [string]$node.text
        if (-not $value) { continue }
        if ($Exact) {
            if ($value -eq $text) { return $node }
        } elseif ($value.Contains($text)) {
            return $node
        }
    }
    return $null
}

function TapNode($node, [string]$name) {
    if (-not $node) { return $false }
    $bounds = [string]$node.bounds
    if ($bounds -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
        $x = ([int]$matches[1] + [int]$matches[3]) / 2
        $y = ([int]$matches[2] + [int]$matches[4]) / 2
        & $adb -s $serial shell input tap ([int]$x) ([int]$y) | Out-Null
        Write-Host ('  tapped ' + $name + ' at ' + [int]$x + ',' + [int]$y)
        return $true
    }
    return $false
}

function TapId([string]$idSuffix) {
    $xml = UiDump ('tap-' + $idSuffix)
    $node = NodeById $xml $idSuffix
    $ok = TapNode $node $idSuffix
    if (-not $ok) { Write-Host ('  [!!] id not found: ' + $idSuffix) }
    return $ok
}

function TapAnyText([string[]]$needles, [switch]$Exact) {
    $xml = UiDump 'tap-text'
    foreach ($needle in $needles) {
        $node = NodeByText $xml $needle -Exact:$Exact
        if ($node) {
            $ok = TapNode $node $needle
            if ($ok) { return $true }
        }
    }
    Write-Host ('  [!!] none of these texts found: ' + ($needles -join ' / '))
    if ($xml) {
        $texts = @($xml.SelectNodes('//node') | Where-Object { $_.text } | ForEach-Object { [string]$_.text })
        Write-Host ('       visible: ' + (($texts | Select-Object -First 25) -join ' | '))
    }
    return $false
}

function TextOf([xml]$xml, [string]$idSuffix) {
    $node = NodeById $xml $idSuffix
    if ($node) { return [string]$node.text }
    return ''
}

function Swipe([string]$direction) {
    $sizeText = (& $adb -s $serial shell wm size) -join ' '
    if ($sizeText -match '(\d+)x(\d+)') {
        $w = [int]$matches[1]
        $h = [int]$matches[2]
    } else {
        $w = 1080
        $h = 1920
    }
    $cx = [int]($w / 2)
    $cy = [int]($h * 0.48)
    $delta = [int]($w * 0.25)
    switch ($direction) {
        'left'  { & $adb -s $serial shell input swipe ($cx + $delta) $cy ($cx - $delta) $cy 100 | Out-Null }
        'right' { & $adb -s $serial shell input swipe ($cx - $delta) $cy ($cx + $delta) $cy 100 | Out-Null }
        'up'    { & $adb -s $serial shell input swipe $cx ($cy + $delta) $cx ($cy - $delta) 100 | Out-Null }
        'down'  { & $adb -s $serial shell input swipe $cx ($cy - $delta) $cx ($cy + $delta) 100 | Out-Null }
    }
    Start-Sleep -Milliseconds 380
}

function CrashCount {
    $crash = (& $adb -s $serial logcat -d AndroidRuntime:E '*:S' 2>&1) -join "`n"
    if ($crash -match 'FATAL EXCEPTION|AndroidRuntime') { return 1 }
    return 0
}

Write-Host '=== install + launch ==='
& $adb -s $serial install -r -d $Apk 2>&1 | ForEach-Object { Write-Host ('  ' + $_) }
& $adb -s $serial shell am force-stop com.pure2048.game | Out-Null
& $adb -s $serial shell pm clear com.pure2048.game | Out-Null
& $adb -s $serial logcat -c | Out-Null
& $adb -s $serial shell am start -W -n com.pure2048.game/.MainActivity 2>&1 |
    ForEach-Object { Write-Host ('  ' + $_) }
Start-Sleep -Seconds 3

$xml = UiDump '01-launch'
Check 'app is frontmost' ((& $adb -s $serial shell "dumpsys window | grep mCurrentFocus") -join '' -match 'com.pure2048.game') 'focus not on app'
Check 'score starts at 0' ((TextOf $xml 'score_value') -eq '0') ('score=' + (TextOf $xml 'score_value'))
Check 'undo disabled at start' ((TextOf $xml 'undo') -match '^(UNDO|撤销)$') ('undo=' + (TextOf $xml 'undo'))

Write-Host '=== play 10 swipes ==='
foreach ($direction in @('left', 'up', 'right', 'down', 'left', 'up', 'left', 'down', 'right', 'up')) {
    Swipe $direction
}
Start-Sleep -Milliseconds 800
$xml = UiDump '02-play'
$scoreAfterPlay = TextOf $xml 'score_value'
$undoAfterPlay = TextOf $xml 'undo'
Check 'score increased' ([int]$scoreAfterPlay -gt 0) ('score=' + $scoreAfterPlay)
Check 'undo count visible' ($undoAfterPlay -match '\d+') ('undo=' + $undoAfterPlay)

Write-Host '=== undo ==='
TapId 'undo' | Out-Null
Start-Sleep -Milliseconds 900
$xml = UiDump '03-undo'
$scoreAfterUndo = TextOf $xml 'score_value'
Check 'undo changed the score or history' (($scoreAfterUndo -ne $scoreAfterPlay) -or ((TextOf $xml 'undo') -ne $undoAfterPlay)) (
    'before=' + $scoreAfterPlay + '/' + $undoAfterPlay + ' after=' + $scoreAfterUndo + '/' + (TextOf $xml 'undo'))

Write-Host '=== settings dialog ==='
TapId 'settings' | Out-Null
Start-Sleep -Milliseconds 1000
$xml = UiDump '04-settings'
Check 'settings dialog opened' (($null -ne (NodeByText $xml '设置' -Exact)) -or ($null -ne (NodeByText $xml 'Settings' -Exact))) 'no dialog title'
Check 'board size choices present' (($null -ne (NodeByText $xml '3 × 3' -Exact)) -and ($null -ne (NodeByText $xml '8 × 8' -Exact))) 'size chips missing'
Check 'theme choices present' (($null -ne (NodeByText $xml 'Dark' -Exact)) -or ($null -ne (NodeByText $xml '深色' -Exact))) 'theme chips missing'

Write-Host '=== switch to 5x5 ==='
if (-not (TapAnyText @('5 × 5') -Exact)) { $script:failures++ }
Start-Sleep -Seconds 1
$xml = UiDump '05-board5'
Check 'target updated to 4096' ((NodeByText $xml '4,096') -ne $null) 'subtitle did not show 4,096'
Check 'no crash after size switch' ((CrashCount) -eq 0) 'AndroidRuntime error'

Write-Host '=== play on 5x5 ==='
foreach ($direction in @('left', 'up', 'right', 'down')) {
    Swipe $direction
}
Start-Sleep -Milliseconds 700
$xml = UiDump '06-board5-play'
$scoreFive = TextOf $xml 'score_value'
Check 'score gained on 5x5' ([int]$scoreFive -gt 0) ('score=' + $scoreFive)

Write-Host '=== dark theme ==='
TapId 'settings' | Out-Null
Start-Sleep -Milliseconds 900
if (-not (TapAnyText @('Dark', '深色') -Exact)) { $script:failures++ }
Start-Sleep -Seconds 3
$xml = UiDump '07-dark'
Check 'app survived theme recreate' ((& $adb -s $serial shell "dumpsys window | grep mCurrentFocus") -join '' -match 'com.pure2048.game') 'app not focused after recreate'
Check 'score preserved across recreate' ((TextOf $xml 'score_value') -eq $scoreFive) ('expected=' + $scoreFive + ' actual=' + (TextOf $xml 'score_value'))
Check 'no crash after theme switch' ((CrashCount) -eq 0) 'AndroidRuntime error'

Write-Host '=== persisted preferences + saves ==='
& $adb -s $serial root 2>&1 | Out-Null
& $adb -s $serial wait-for-device 2>&1 | Out-Null
Start-Sleep -Seconds 1
$prefs = ((& $adb -s $serial shell cat /data/data/com.pure2048.game/shared_prefs/pure2048.xml 2>&1) -join "`n")
Set-Content -Path (Join-Path $evidence 'shared_prefs.xml') -Value $prefs -Encoding UTF8
Check 'theme preference persisted as dark' ($prefs -match 'name="theme" value="2"') 'theme pref missing'
Check 'board size preference persisted as 5' ($prefs -match 'name="board_size" value="5"') 'size pref missing'
$saves = ((& $adb -s $serial shell ls -l /data/data/com.pure2048.game/files /data/data/com.pure2048.game/files/games 2>&1) -join "`n")
Set-Content -Path (Join-Path $evidence 'files.txt') -Value $saves -Encoding UTF8
Check 'board save file exists' ($saves -match 'state_5\.bin') 'state_5.bin missing'
Check 'stats file exists' ($saves -match 'stats\.bin') 'stats.bin missing'

Write-Host '=== persistence across process death ==='
& $adb -s $serial shell am force-stop com.pure2048.game | Out-Null
Start-Sleep -Milliseconds 800
& $adb -s $serial shell am start -W -n com.pure2048.game/.MainActivity 2>&1 | Out-Null
Start-Sleep -Seconds 3
$xml = UiDump '08-restore'
$scoreRestored = TextOf $xml 'score_value'
Check 'score restored after cold start' ($scoreRestored -eq $scoreFive) ('expected=' + $scoreFive + ' actual=' + $scoreRestored)
Check 'undo history restored' ((TextOf $xml 'undo') -match '\d+') ('undo=' + (TextOf $xml 'undo'))
Check 'still no crashes' ((CrashCount) -eq 0) 'AndroidRuntime error'

Write-Host ''
Write-Host ('checks=' + $script:checks + ' failures=' + $script:failures)
if ($script:failures -gt 0) {
    exit 1
}
Write-Host 'ALL CHECKS PASSED' -ForegroundColor Green

