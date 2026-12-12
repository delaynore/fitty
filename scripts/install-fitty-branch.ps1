[CmdletBinding()]
param(
    [string]$ProjectPath = (Join-Path $PSScriptRoot '..'),
    [string]$Serial
)

$ErrorActionPreference = 'Stop'
$sdk = $null
$properties = Join-Path $ProjectPath 'local.properties'
if (Test-Path -LiteralPath $properties -PathType Leaf) {
    foreach ($line in Get-Content -LiteralPath $properties) {
        if ($line -match '^\s*sdk\.dir\s*=\s*(.+)$') {
            # Android Studio escapes drive letters and backslashes in Java properties.
            $sdk = $Matches[1].Trim().Replace('\:', ':').Replace('\\', '\')
        }
    }
}
if (-not $sdk) { $sdk = $env:ANDROID_HOME }
if (-not $sdk) { $sdk = $env:ANDROID_SDK_ROOT }
if (-not $sdk) { $sdk = Join-Path $env:LOCALAPPDATA 'Android/Sdk' }
$adb = Join-Path $sdk 'platform-tools/adb.exe'
$aapt = Join-Path $sdk 'build-tools/36.0.0/aapt.exe'
foreach ($tool in @($adb, $aapt)) {
    if (-not (Test-Path -LiteralPath $tool -PathType Leaf)) {
        throw "Android SDK tool missing at $tool. Check sdk.dir in $properties or ANDROID_HOME."
    }
}

if (-not $Serial) {
    $phones = @(& $adb devices | ForEach-Object {
        if ($_ -match '^(?!emulator-)(\S+)\s+device$') { $Matches[1] }
    })
    if ($LASTEXITCODE -ne 0 -or $phones.Count -ne 1) {
        throw 'Connect one phone with USB debugging enabled or pass -Serial from adb devices.'
    }
    $Serial = $phones[0]
}

$deviceState = & $adb -s $Serial get-state
if ($LASTEXITCODE -ne 0 -or $deviceState -ne 'device') {
    throw "Device $Serial is unavailable."
}

$init = Join-Path $PSScriptRoot 'fitty-branch.init.gradle'
Push-Location -LiteralPath $ProjectPath
try {
    $revision = git rev-parse --short HEAD
    if ($LASTEXITCODE -ne 0) { throw 'Set -ProjectPath to a Fitty checkout.' }

    .\gradlew.bat -I $init :app:assembleDebug "-PfittyVersionName=branch-$revision"
    if ($LASTEXITCODE -ne 0) { throw 'Fitty Branch build failed.' }

    $apk = 'app/build/outputs/apk/debug/app-debug.apk'
    $badging = & $aapt dump badging $apk
    if ($LASTEXITCODE -ne 0 -or -not ($badging -match "^package: name='com\.delaynore\.fitty\.branch' ")) {
        throw 'The APK does not have the Fitty Branch package ID.'
    }

    & $adb -s $Serial install -r --user 0 $apk
    if ($LASTEXITCODE -ne 0) { throw "Fitty Branch installation failed on $Serial." }
    Write-Host "Installed Fitty Branch ($revision) on $Serial."
} finally {
    Pop-Location
}
