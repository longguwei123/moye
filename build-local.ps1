param(
    [switch]$Offline,
    [switch]$Install
)
$ErrorActionPreference = 'Stop'

if (-not $env:JAVA_HOME) {
    Write-Warning 'JAVA_HOME is not set. Please set JAVA_HOME to a JDK 17 installation.'
}
if (-not $env:ANDROID_HOME -and $env:ANDROID_SDK_ROOT) {
    $env:ANDROID_HOME = $env:ANDROID_SDK_ROOT
}
if (-not $env:ANDROID_HOME) {
    Write-Warning 'ANDROID_HOME is not set. Please configure sdk.dir in local.properties or set ANDROID_HOME.'
}

Set-Location $PSScriptRoot
$gradleArgs = @('--no-daemon', '--console=plain', ':app:assembleDebug', ':app:lintDebug', ':app:testDebugUnitTest')
if ($Offline) { $gradleArgs = @('--offline') + $gradleArgs }
& (Join-Path $PSScriptRoot 'gradlew.bat') @gradleArgs
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

if ($Install) {
    $sdkDir = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { '' }
    $adb = if ($sdkDir) { Join-Path $sdkDir 'platform-tools\adb.exe' } else { 'adb.exe' }
    if ($sdkDir -and -not (Test-Path $adb)) {
        Write-Warning "[Install] adb.exe not found at $adb"
        exit 0
    }
    $apk = Join-Path $PSScriptRoot 'app\build\outputs\apk\debug\app-debug.apk'
    if (-not (Test-Path $apk)) {
        Write-Warning "[Install] APK not found at $apk"
        exit 1
    }
    $devLines = & $adb devices | Where-Object { $_ -match '\tdevice$' }
    if (-not $devLines) {
        Write-Host '[Install] No connected ADB device found (skipped install).'
        exit 0
    }
    Write-Host "[Install] Installing $apk ..."
    & $adb install -r $apk
    if ($LASTEXITCODE -eq 0) {
        Write-Host '[Install] Installed APK to device successfully.'
    }
    exit $LASTEXITCODE
}
exit 0
