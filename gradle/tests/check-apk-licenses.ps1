param(
    [Parameter(Mandatory)]
    [string]$ApkPath
)

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem

function Read-ApkAsset($apk, [string]$name) {
    $entry = $apk.GetEntry("assets/licenses/$name")
    if ($null -eq $entry -or $entry.Length -eq 0) {
        throw "Missing or empty APK license asset $name"
    }

    $reader = [IO.StreamReader]::new($entry.Open())
    try {
        $reader.ReadToEnd()
    } finally {
        $reader.Dispose()
    }
}

$apk = [IO.Compression.ZipFile]::OpenRead((Resolve-Path -LiteralPath $ApkPath).Path)
try {
    $assets = Join-Path $PSScriptRoot '../../app/src/main/assets/licenses'
    foreach ($name in @('README.txt', 'apache-2.0.txt', 'inter-ofl.txt', 'barlow-condensed-ofl.txt')) {
        $packaged = Read-ApkAsset $apk $name
        $source = [IO.File]::ReadAllText((Resolve-Path (Join-Path $assets $name)).Path)
        if ($packaged -cne $source) {
            throw "APK license asset differs from source $name"
        }
    }

    $libraries = ConvertFrom-Json (Read-ApkAsset $apk 'libraries.json')
    $coordinates = foreach ($library in $libraries) {
        if (!$library.groupId -or !$library.artifactId -or !$library.version -or
            !$library.spdxLicenses -or $library.unknownLicenses) {
            throw "Incomplete license metadata for $($library.groupId):$($library.artifactId)"
        }
        "$($library.groupId):$($library.artifactId)"
    }

    if ($coordinates -notcontains 'androidx.activity:activity-compose' -or
        -not ($coordinates -match '^org\.jetbrains\.kotlinx:kotlinx-coroutines-core(-jvm)?$')) {
        throw 'APK license inventory must include direct and transitive libraries'
    }
    if ($coordinates -match '^org\.robolectric:|^junit:|^androidx\.room:room-compiler') {
        throw 'APK license inventory contains test or build-only dependencies'
    }
} finally {
    $apk.Dispose()
}
