param([string]$SdkPath = $env:ANDROID_HOME)
$ErrorActionPreference = 'Stop'
if (-not $SdkPath) { throw 'Set ANDROID_HOME or pass -SdkPath.' }
$avdManager = Join-Path $SdkPath 'cmdline-tools/latest/bin/avdmanager.bat'
# Run sdkmanager --install system-images/android-26/google_apis/x86_64 first.
# No -force: an existing device and its data must never be overwritten.
'no' | & $avdManager create avd -n SignSwipe_API26 -k 'system-images;android-26;google_apis;x86_64' -d pixel_2
if ($LASTEXITCODE -ne 0) { throw 'API 26 AVD registration failed.' }
