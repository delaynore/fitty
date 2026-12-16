[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [ValidatePattern('^emulator-[0-9]{4,5}$')]
    [string]$Serial,

    [switch]$Smoke,

    [switch]$Migration
)

$ErrorActionPreference = 'Stop'

if ($Smoke -and $Migration) {
    throw 'Pass either -Smoke or -Migration, not both.'
}

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$sdkDir = $env:ANDROID_HOME
if (-not $sdkDir) {
    $localProperties = Join-Path $repoRoot 'local.properties'
    if (Test-Path -LiteralPath $localProperties -PathType Leaf) {
        $sdkLine = Get-Content -LiteralPath $localProperties | Where-Object { $_ -match '^\s*sdk\.dir\s*=' } | Select-Object -First 1
        if ($sdkLine) {
            $rawDir = ($sdkLine -replace '^\s*sdk\.dir\s*=\s*', '').Trim()
            $sdkDir = $rawDir -replace '\\\\', '\' -replace '\\:', ':'
        }
    }
}
if (-not $sdkDir) {
    throw 'Set ANDROID_HOME or sdk.dir in local.properties to the Android SDK directory.'
}
$adb = Join-Path $sdkDir 'platform-tools/adb.exe'
if (-not (Test-Path -LiteralPath $adb -PathType Leaf)) {
    throw "Android Debug Bridge not found at $adb."
}

$state = & $adb -s $Serial get-state
if ($LASTEXITCODE -ne 0 -or $state -ne 'device') {
    throw "Emulator $Serial is not connected."
}
$emulator = & $adb -s $Serial shell getprop ro.kernel.qemu
if ($LASTEXITCODE -ne 0 -or $emulator -ne '1') {
    throw "Device $Serial did not identify itself as an emulator."
}
$bootCompleted = & $adb -s $Serial shell getprop sys.boot_completed
if ($LASTEXITCODE -ne 0 -or $bootCompleted -ne '1') {
    throw "Emulator $Serial has not finished booting."
}

Push-Location (Join-Path $PSScriptRoot '..')
try {
    .\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest
    if ($LASTEXITCODE -ne 0) {
        throw 'Could not build the debug and test APKs.'
    }

    foreach ($apk in @(
        'app/build/outputs/apk/debug/app-debug.apk',
        'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk'
    )) {
        & $adb -s $Serial install -r $apk
        if ($LASTEXITCODE -ne 0) {
            throw "Could not install $apk on $Serial."
        }
    }

    $reportDirectory = New-Item -ItemType Directory -Path 'build/reports/android-device' -Force
    $stamp = Get-Date -Format 'yyyyMMdd-HHmmss-fff'
    $log = Join-Path $reportDirectory.FullName "$Serial-$stamp.log"
    Write-Host "Instrumentation log: $log"

    $testFilter = @()
    if ($Smoke) {
        $testFilter = @('-e', 'annotation', 'com.delaynore.fitty.SmokeTest')
    } elseif ($Migration) {
        $testFilter = @('-e', 'annotation', 'com.delaynore.fitty.MigrationTest')
    }

    $passed = $false
    try {
        & $adb -s $Serial shell am instrument -w -r @testFilter com.delaynore.fitty.test/com.delaynore.fitty.FittyTestRunner |
            Tee-Object -FilePath $log

        if ($LASTEXITCODE -ne 0 -or -not (Select-String -LiteralPath $log -Pattern '^OK \([1-9][0-9]* tests?\)$' -Quiet)) {
            throw "Instrumented tests did not pass. See $log."
        }
        $passed = $true
    } finally {
        if (-not $passed) {
            try {
                Add-Content -LiteralPath $log -Value "`nWindow focus on $Serial"
                $windows = & $adb -s $Serial shell dumpsys window 2>&1
                $focus = $windows | Select-String -Pattern 'mCurrentFocus|mFocusedApp'
                if ($LASTEXITCODE -eq 0 -and $focus) {
                    $focus.Line | Add-Content -LiteralPath $log
                } else {
                    Add-Content -LiteralPath $log -Value 'Window focus unavailable.'
                }
            } catch {
                Write-Warning "Could not append window focus to ${log}. $($_.Exception.Message)"
            }
        }
    }
} finally {
    Pop-Location
}
