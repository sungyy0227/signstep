<#
.SYNOPSIS
  Phase 19 package check (UI-14, QLT-08, LOC-17, Review Focus 5) on real build outputs: the APK installed on a
  device (or a built APK) and the APK set bundletool makes from the app bundle, the way Play splits it. Gradle
  settings are never read; only what is inside the files counts. Prints one line per check and writes a report
  with SHA-256 values. Secret values are compared, never printed.

.EXAMPLE
  .\gradlew.bat :app:assembleDebug :app:bundleDebug :app:makeApkFromBundleForDebug
  .\tools\verify-package.ps1 -Serial emulator-5554 -Bundle app\build\outputs\bundle\debug\app-debug.aab
.EXAMPLE
  .\tools\verify-package.ps1 -Apk app\build\outputs\apk\debug\app-debug.apk
#>
param(
    [string]$Apk,
    [string]$Serial,
    [string]$Bundle,
    [string]$Apks,
    [string]$Out,
    [string]$Sdk = (Join-Path $env:LOCALAPPDATA 'Android\Sdk')
)
$ErrorActionPreference = 'Stop'
# Windows PowerShell 5.1 can leave $PSScriptRoot empty in param defaults, so the paths are set here.
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$android = (Resolve-Path (Join-Path $root '..')).Path
$repo = (Resolve-Path (Join-Path $android '..')).Path
if (-not $Out) { $Out = Join-Path $repo 'artifacts\phase-19\package-report.md' }
if (-not $Apks) { $Apks = Join-Path $android 'app\build\intermediates\apks_from_bundle\debug\makeApkFromBundleForDebug\bundle.apks' }
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
Add-Type -AssemblyName System.IO.Compression.FileSystem

$package = 'com.koreansignswipe'
$adb = Join-Path $Sdk 'platform-tools\adb.exe'
$aapt2 = Get-ChildItem (Join-Path $Sdk 'build-tools') -Directory | Sort-Object { [version]($_.Name -replace '[^0-9.]', '') } |
    ForEach-Object { Join-Path $_.FullName 'aapt2.exe' } | Where-Object { Test-Path $_ } | Select-Object -Last 1
$temporaryRoot = [System.IO.Path]::GetFullPath($env:TEMP).TrimEnd('\') + '\'
$work = [System.IO.Path]::GetFullPath((Join-Path $temporaryRoot 'sign-swipe-package-check'))
if (-not $work.StartsWith($temporaryRoot, [System.StringComparison]::OrdinalIgnoreCase) -or
    [System.IO.Path]::GetFileName($work) -ne 'sign-swipe-package-check') { throw 'Invalid package-check temporary directory' }
if (Test-Path $work) { Remove-Item -Recurse -Force $work }
New-Item -ItemType Directory -Force $work | Out-Null

$results = New-Object System.Collections.Generic.List[object]
function Add-Result([string]$check, [bool]$passed, [string]$detail) {
    $results.Add([pscustomobject]@{ Check = $check; Passed = $passed; Detail = $detail })
    $mark = if ($passed) { 'PASS' } else { 'FAIL' }
    Write-Output "[$mark] $check - $detail"
}

# Native tools write progress to stderr; Windows PowerShell 5.1 turns that into a terminating error under Stop.
function Invoke-Quiet([scriptblock]$command) {
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try { & $command 2>&1 | Out-Null } finally { $ErrorActionPreference = $previous }
}

function Get-Sha256([string]$path) { (Get-FileHash -Algorithm SHA256 $path).Hash.ToLowerInvariant() }

function Get-BytesSha256([byte[]]$bytes) {
    $sha = [System.Security.Cryptography.SHA256]::Create()
    try { -join ($sha.ComputeHash($bytes) | ForEach-Object { $_.ToString('x2') }) } finally { $sha.Dispose() }
}

# Every entry of an APK, decompressed. Dex and text are searched as Latin-1 so byte values stay as they are.
function Read-Zip([string]$path) {
    $entries = @{}
    $zip = [System.IO.Compression.ZipFile]::OpenRead($path)
    try {
        foreach ($entry in $zip.Entries) {
            if ($entry.FullName.EndsWith('/')) { continue }
            $stream = $entry.Open()
            $memory = New-Object System.IO.MemoryStream
            try { $stream.CopyTo($memory) } finally { $stream.Dispose() }
            $entries[$entry.FullName] = $memory.ToArray()
        }
    } finally { $zip.Dispose() }
    $entries
}
$latin1 = [System.Text.Encoding]::GetEncoding(28591)

# ---- Which APK: the one the device actually installed, when a device is given.
$installedSplits = $null
if ($Serial) {
    $paths = @(& $adb -s $Serial shell pm path $package | Where-Object { $_ -like 'package:*' } | ForEach-Object { $_.Substring(8).Trim() })
    if ($paths.Count -eq 0) { throw "$package is not installed on $Serial" }
    $installedSplits = @($paths | Where-Object { $_ -notmatch '/base\.apk$' })
    $base = $paths | Where-Object { $_ -match '/base\.apk$' } | Select-Object -First 1
    $Apk = Join-Path $work 'installed-base.apk'
    Invoke-Quiet { & $adb -s $Serial pull $base $Apk }
}
if (-not $Apk) { $Apk = Join-Path $android 'app\build\outputs\apk\debug\app-debug.apk' }
$Apk = (Resolve-Path $Apk).Path
$entries = Read-Zip $Apk
$badging = & $aapt2 dump badging $Apk

# ---- installedApkContainsFourLocalesAndFortyAudioClips
$problems = New-Object System.Collections.Generic.List[string]
if ($null -ne $installedSplits -and $installedSplits.Count -gt 0) { $problems.Add("installed split APKs: $($installedSplits.Count)") }
$localesLine = ($badging | Where-Object { $_ -like 'locales:*' }) -join ' '
$resourceDump = @(& $aapt2 dump resources $Apk)
$counts = New-Object System.Collections.Generic.List[string]
foreach ($language in @(
    @{ Tag = 'ja'; Folder = 'values-ja'; Config = 'ja'; Badging = "'ja'" },
    @{ Tag = 'zh-CN'; Folder = 'values-b+zh+Hans'; Config = 'b+zh+Hans'; Badging = "'zh-Hans'" },
    @{ Tag = 'zh-TW'; Folder = 'values-b+zh+Hant'; Config = 'b+zh+Hant'; Badging = "'zh-Hant'" }
)) {
    if (-not $localesLine.Contains($language.Badging)) { $problems.Add("resource locale $($language.Tag) missing") }
    $file = Join-Path $android "app/src/main/res/$($language.Folder)/strings.xml"
    $wanted = @(([xml](Get-Content -Raw -Encoding UTF8 $file)).resources.ChildNodes |
        Where-Object { $_.LocalName -eq 'string' -or $_.LocalName -eq 'plurals' } | ForEach-Object { "$($_.LocalName)/$($_.name)" })
    $present = New-Object 'System.Collections.Generic.HashSet[string]'
    $current = $null
    $configuration = '^\s+\(' + [regex]::Escape($language.Config) + '\) '
    foreach ($line in $resourceDump) {
        if ($line -match '^\s+resource 0x[0-9a-f]+ ((string|plurals)/\S+)') { $current = $Matches[1] }
        elseif ($line -match '^\s+resource ') { $current = $null }
        elseif ($current -and $line -match $configuration) { [void]$present.Add($current); $current = $null }
    }
    $found = @($wanted | Where-Object { $present.Contains($_) }).Count
    $counts.Add("$($language.Tag) $found/$($wanted.Count)")
    if ($wanted.Count -eq 0 -or $found -ne $wanted.Count) { $problems.Add("$($language.Tag) strings $found / $($wanted.Count)") }
}
if (-not $localesLine.Contains("'--_--'")) { $problems.Add('default English resource locale missing') }
$assets = @('catalog/cards.json', 'catalog/languages.json', 'quiz/questions.json', 'quiz/questions-ja.json')
foreach ($tag in @('en', 'ja', 'zh-CN', 'zh-TW')) {
    foreach ($folder in @('explanations', 'missions', 'interpret')) { $assets += "$folder/$tag.json" }
}
$assets += @('quiz/zh-CN.json', 'quiz/zh-TW.json')
foreach ($asset in $assets) {
    if (-not $entries.ContainsKey("assets/$asset")) { $problems.Add("assets/$asset missing") }
}
$photos = @($entries.Keys | Where-Object { $_ -match '^assets/scenes/g\d\d\.jpg$' }).Count
if ($photos -ne 30) { $problems.Add("photos $photos / 30") }
$catalog = [System.Text.Encoding]::UTF8.GetString($entries['assets/catalog/cards.json']) | ConvertFrom-Json
if ($catalog.cards.Count -ne 30) { $problems.Add("cards $($catalog.cards.Count) / 30") }
foreach ($category in $catalog.categories) {
    $count = @($catalog.cards | Where-Object { $_.category -eq $category.id }).Count
    if ($count -ne 10) { $problems.Add("$($category.id) cards $count / 10") }
}
foreach ($card in $catalog.cards) {
    $scene = $catalog.scenes.($card.photo)
    $name = "assets/$($scene.path)"
    if (-not $entries.ContainsKey($name) -or (Get-BytesSha256 $entries[$name]) -ne $scene.sha256) {
        $problems.Add("$($card.id) photo missing or hash mismatch")
    }
}
$manifest = [System.Text.Encoding]::UTF8.GetString($entries['assets/audio/manifest.json']) | ConvertFrom-Json
if ($manifest.voices.korean.provider -ne 'Gemini' -or
    $manifest.voices.korean.model -ne 'gemini-3.8-flash-lite-tts' -or
    $manifest.voices.korean.voice_name -ne 'ko-kr-concierge-5') {
    $problems.Add('selected C Korean voice/model is not installed')
}
$clips = 0; $badClips = 0
foreach ($voice in $manifest.voices.PSObject.Properties) {
    foreach ($card in $voice.Value.cards.PSObject.Properties) {
        $name = "assets/audio/$($card.Value.file)"
        if ($entries.ContainsKey($name) -and (Get-BytesSha256 $entries[$name]) -eq $card.Value.sha256) { $clips++ } else { $badClips++ }
        if ($card.Value.provider -ne 'Gemini' -or $card.Value.model -ne 'gemini-3.8-flash-lite-tts' -or
            $card.Value.voice_name -ne 'ko-kr-concierge-5') { $problems.Add("$($card.Name) is not selected C voice") }
    }
}
$audioFiles = @($entries.Keys | Where-Object { $_ -match '^assets/audio/[^/]+/g\d\d\.(wav|mp3)$' }).Count
if ($clips -ne 30 -or $badClips -ne 0 -or $audioFiles -ne 30) { $problems.Add("clips matching the manifest $clips / 30, files $audioFiles, mismatched $badClips") }
foreach ($card in $catalog.cards) {
    if (-not $manifest.voices.korean.cards.($card.id)) { $problems.Add("$($card.id) audio missing") }
}
if ($manifest.playbackModes.typecast.speed -ne 1.0 -or $manifest.playbackModes.gemini.speed -ne 0.8) {
    $problems.Add('normal/slow playback speeds differ from 1.0/0.8')
}
Add-Result 'installedApkContainsFourLocalesAndThirtyWordBundles' ($problems.Count -eq 0) $(if ($problems.Count) { $problems -join '; ' } else {
    "no split APK; locales en+ja+zh-CN+zh-TW; strings $($counts -join "; "); 30 cards/photos/clips match manifest SHA-256; normal/slow share clips" })

# ---- releaseWiringContainsNoFakeOrSecret
$problems = New-Object System.Collections.Generic.List[string]
$dexText = ($entries.Keys | Where-Object { $_ -match '^classes\d*\.dex$' } | ForEach-Object { $latin1.GetString($entries[$_]) }) -join "`n"
foreach ($fixture in @('FakePreferencesStore', 'FakeSpeech', 'FixedClock', 'SequenceIds', 'FixtureCards', 'FixtureCatalog', 'FixtureQuizBank', 'InMemoryLearningStore', 'LearningStoreContract')) {
    if ($dexText -match "/$fixture;") { $problems.Add("test fixture class $fixture in dex") }
}
if ($dexText.Contains('Landroid/speech/tts/TextToSpeech;')) { $problems.Add('runtime TextToSpeech referenced') }
$secretValues = New-Object System.Collections.Generic.List[string]
foreach ($file in @('.env', 'server\.dev.vars', 'server\demo-token.secret')) {
    $path = Join-Path $repo $file
    if (-not (Test-Path $path)) { continue }
    foreach ($line in Get-Content $path) {
        $value = if ($line -match '^\s*[A-Za-z_][A-Za-z0-9_]*\s*=\s*(.*)$') { $Matches[1] } else { $line }
        $value = $value.Trim().Trim('"').Trim("'")
        if ($value.Length -ge 12) { $secretValues.Add($value) }
    }
}
$allText = ($entries.Values | ForEach-Object { $latin1.GetString($_) }) -join "`n"
$utf8Text = ($entries.Values | ForEach-Object { [System.Text.Encoding]::UTF8.GetString($_) }) -join "`n"
$secretHits = @($secretValues | Where-Object { $allText.Contains($_) -or $utf8Text.Contains($_) }).Count
if ($secretHits -gt 0) { $problems.Add("local secret values found: $secretHits") }
if ($allText -match 'eyJ[A-Za-z0-9_-]{10,}\.eyJ[A-Za-z0-9_-]{10,}\.') { $problems.Add('a JWT-shaped token is embedded') }
$permissions = @($badging | Where-Object { $_ -match "^uses-permission: name='([^']+)'" } | ForEach-Object { ([regex]::Match($_, "name='([^']+)'")).Groups[1].Value })
$allowed = @('android.permission.INTERNET', "$package.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
$extra = @($permissions | Where-Object { $allowed -notcontains $_ })
if ($extra.Count -gt 0) { $problems.Add("unexpected permissions: $($extra -join ', ')") }
Add-Result 'releaseWiringContainsNoFakeOrSecret' ($problems.Count -eq 0) $(if ($problems.Count) { $problems -join '; ' } else {
    "no test fixtures or runtime TTS in dex; $($secretValues.Count) local secret values and JWT shape absent; permissions: $($permissions -join ', ')" })

# ---- appBundleLanguageSplitIsDisabled: the APK set bundletool makes from the bundle (as Play would), via AGP.
if (Test-Path $Apks) {
    $Apks = (Resolve-Path $Apks).Path
    $zip = [System.IO.Compression.ZipFile]::OpenRead($Apks)
    try {
        $names = @($zip.Entries | ForEach-Object { $_.FullName })
        $master = Join-Path $work 'base-master.apk'
        [System.IO.Compression.ZipFileExtensions]::ExtractToFile(($zip.Entries | Where-Object { $_.FullName -eq 'splits/base-master.apk' }), $master)
    } finally { $zip.Dispose() }
    # Language splits are named by a 2-3 letter code (base-ja.apk, base-ja_2.apk); ABI and density splits are not.
    $languageSplits = @($names | Where-Object { $_ -match '^splits/base-[a-z]{2,3}([_-][A-Za-z0-9]+)*\.apk$' })
    $masterLocales = ((& $aapt2 dump badging $master) | Where-Object { $_ -like 'locales:*' }) -join ' '
    $missingLocales = @("'--_--'", "'ja'", "'zh-Hans'", "'zh-Hant'") | Where-Object { -not $masterLocales.Contains($_) }
    $ok = $languageSplits.Count -eq 0 -and @($missingLocales).Count -eq 0
    Add-Result 'appBundleLanguageSplitIsDisabled' $ok $(if ($ok) { "$($names.Count) entries, no language split; base-master has en+ja+zh-CN+zh-TW" } else {
        "$($languageSplits.Count) language splits (e.g. $(($languageSplits | Select-Object -First 3) -join ', ')); base-master missing locales: $($missingLocales -join ", ")" })
} else {
    Add-Result 'appBundleLanguageSplitIsDisabled' $false "no APK set at $Apks (run :app:makeApkFromBundleForDebug)"
}

# ---- Report
$failed = @($results | Where-Object { -not $_.Passed }).Count
$dirty = @(& git -C $repo status --porcelain -- android).Count
$lines = @(
    '# Package check',
    '',
    "- Date: $(Get-Date -Format 'yyyy-MM-dd HH:mm K')",
    "- Source commit: $((& git -C $repo rev-parse --short HEAD).Trim())$(if ($dirty) { ' (with uncommitted android changes)' })",
    "- APK: $(if ($Serial) { "installed on $Serial" } else { $Apk }) SHA-256 $(Get-Sha256 $Apk)",
    "- Version: $((($badging | Where-Object { $_ -like 'package:*' }) -join ' '))"
)
if ($Bundle) { $lines += "- Bundle: $Bundle SHA-256 $(Get-Sha256 (Resolve-Path $Bundle).Path)" }
if (Test-Path $Apks) { $lines += "- APK set from the bundle: $Apks SHA-256 $(Get-Sha256 $Apks)" }
$lines += @('', '| Check | Result | Detail |', '| --- | --- | --- |')
$lines += $results | ForEach-Object { "| $($_.Check) | $(if ($_.Passed) { 'PASS' } else { 'FAIL' }) | $($_.Detail) |" }
New-Item -ItemType Directory -Force (Split-Path $Out) | Out-Null
$lines | Set-Content -Encoding UTF8 $Out
Write-Output "report: $Out ($failed failed)"
Remove-Item -Recurse -Force $work
if ($failed -gt 0) { exit 1 }
