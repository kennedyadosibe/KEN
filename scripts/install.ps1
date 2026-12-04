$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot
$adb = Join-Path $projectRoot ".tools\android-sdk\platform-tools\adb.exe"
$apk = Join-Path $projectRoot "app\build\outputs\apk\debug\app-debug.apk"

if (-not (Test-Path -LiteralPath $apk)) {
    throw "APK not found. Run scripts\build.ps1 first."
}

& $adb start-server
if ($LASTEXITCODE -ne 0) {
    exit $LASTEXITCODE
}

$devices = & $adb devices
$connected = @($devices | Select-String -Pattern "\tdevice$")
if ($connected.Count -ne 1) {
    throw "Expected exactly one authorized Android device, found $($connected.Count)."
}

& $adb install -r $apk
if ($LASTEXITCODE -ne 0) {
    exit $LASTEXITCODE
}

& $adb shell am force-stop com.ken.assistant
& $adb shell monkey -p com.ken.assistant -c android.intent.category.LAUNCHER 1

