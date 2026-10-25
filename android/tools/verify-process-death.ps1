<#
.SYNOPSIS
  Real process death for Phase 13 (UI-05/06): drives the installed debug app with adb, kills the process
  from outside, relaunches it and checks what the screen restores. ActivityScenario.recreate keeps the
  process alive, so it cannot prove this.

.EXAMPLE
  .\tools\verify-process-death.ps1 -Serial emulator-5556
#>
param(
    [Parameter(Mandatory = $true)][string]$Serial,
    [string]$Apk,
    [string]$Scenarios,
    [string]$Adb = (Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe')
)
$ErrorActionPreference = 'Stop'
# Windows PowerShell 5.1 can leave $PSScriptRoot empty in param defaults, so the paths are set here.
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
if (-not $Apk) { $Apk = Join-Path $root '..\app\build\outputs\apk\debug\app-debug.apk' }
if (-not $Scenarios) { $Scenarios = Join-Path $root '..\test-fixtures\process-death-scenarios.json' }
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

function Invoke-Adb { & $Adb -s $Serial @args }

function Get-Nodes {
    # While a window is still being drawn uiautomator can report "null root node"; Find-Node simply looks again.
    try { Invoke-Adb shell uiautomator dump /sdcard/sign-ui.xml 2>$null | Out-Null } catch { return @() }
    $xml = [xml]((Invoke-Adb shell cat /sdcard/sign-ui.xml) -join "`n")
    foreach ($n in $xml.SelectNodes('//node')) {
        $b = [regex]::Matches($n.bounds, '\d+') | ForEach-Object { [int]$_.Value }
        [pscustomobject]@{ Text = $n.text; Desc = $n.'content-desc'; X = [int](($b[0] + $b[2]) / 2); Y = [int](($b[1] + $b[3]) / 2) }
    }
}

function Find-Node([string]$label, [int]$timeoutSec = 10) {
    $end = (Get-Date).AddSeconds($timeoutSec)
    while ((Get-Date) -lt $end) {
        $hit = Get-Nodes | Where-Object { $_.Text -eq $label -or $_.Desc -eq $label } | Select-Object -First 1
        if ($hit) { return $hit }
        Start-Sleep -Milliseconds 500
    }
    return $null
}

function Tap([string]$label) {
    $node = Find-Node $label
    if (-not $node) { throw "not on screen: $label" }
    Invoke-Adb shell input tap $node.X $node.Y | Out-Null
}

function Start-App($config) {
    Invoke-Adb shell am start -W -n $config.activity | Out-Null
}

function Test-Running($config) {
    $processId = (Invoke-Adb shell pidof $config.package) -join ''
    return -not [string]::IsNullOrWhiteSpace($processId)
}

$config = Get-Content -Raw -Encoding UTF8 $Scenarios | ConvertFrom-Json
Invoke-Adb install -r $Apk | Out-Null
$failures = 0

foreach ($scenario in $config.scenarios) {
    Write-Output "== $($scenario.name): $($scenario.about)"
    Invoke-Adb shell pm clear $config.package | Out-Null
    Start-App $config
    foreach ($step in $scenario.steps) {
        if ($step.tap) { Tap $step.tap }
        elseif ($step.wait) { if (-not (Find-Node $step.wait)) { throw "never appeared: $($step.wait)" } }
        elseif ($step.tapThenKill) {
            $node = Find-Node $step.tapThenKill
            Invoke-Adb shell "input tap $($node.X) $($node.Y); am force-stop $($config.package)" | Out-Null
        }
    }

    if ($scenario.kill -eq 'background') {
        # The way Android reclaims a backgrounded app: home, then the process dies without onDestroy.
        # `am kill` is ignored while the app is not yet cached, so the debug app's own uid sends SIGKILL.
        Invoke-Adb shell input keyevent KEYCODE_HOME | Out-Null
        Start-Sleep -Seconds 1
        $processId = ((Invoke-Adb shell pidof $config.package) -join '').Trim()
        Invoke-Adb shell run-as $config.package kill -9 $processId | Out-Null
    } else {
        Invoke-Adb shell am force-stop $config.package | Out-Null
    }
    Start-Sleep -Seconds 1
    if (Test-Running $config) { Write-Output "  FAIL process still alive"; $failures++; continue }
    Write-Output "  process killed ($($scenario.kill))"

    Start-App $config
    $ok = $true
    foreach ($label in $scenario.expect) {
        if (Find-Node $label) { Write-Output "  ok   shows '$label'" } else { Write-Output "  FAIL missing '$label'"; $ok = $false }
    }
    $nodes = Get-Nodes
    foreach ($label in @($scenario.absent)) {
        if (-not $label) { continue }
        if ($nodes | Where-Object { $_.Text -eq $label -or $_.Desc -eq $label }) { Write-Output "  FAIL still shows '$label'"; $ok = $false }
        else { Write-Output "  ok   no '$label'" }
    }
    if ($scenario.consistent) {
        # Saved exactly once or not at all: the next word is always today's count + 1.
        $word = $nodes | ForEach-Object { [regex]::Match($_.Text, 'word (\d+) of') } | Where-Object Success | Select-Object -First 1
        $today = $nodes | ForEach-Object { [regex]::Match($_.Text, '^Today (\d+) /') } | Where-Object Success | Select-Object -First 1
        if ($word -and $today -and [int]$word.Groups[1].Value -eq [int]$today.Groups[1].Value + 1) {
            Write-Output "  ok   consistent: word $($word.Groups[1].Value), today $($today.Groups[1].Value)"
        } else {
            Write-Output "  FAIL inconsistent restore (word '$($word.Value)', today '$($today.Value)')"; $ok = $false
        }
    }
    if (-not $ok) { $failures++ }
}

Write-Output "== $($config.scenarios.Count - $failures) of $($config.scenarios.Count) scenarios passed"
exit $failures
