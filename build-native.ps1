#Requires -Version 7.0
[CmdletBinding()]
param(
    [string] $GameDirectory,
    [string] $KeyFile,
    [string] $EngineDirectory,
    [switch] $Check
)
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$revision = '0be1b3f0fd225fa8534a23a8085167b2e8cc2bf1'
$cache = Join-Path $root '.build'
$dist = Join-Path $root 'dist'
$patch = Join-Path $root 'native/engine.patch'
$env:TH08_VERSION = '0.2.0'
$env:TH08_CHANNEL = 'release'
$env:TH08_TOUCH_DIAGNOSTICS = $null
$env:PYTHONUTF8 = '1'
if (!$env:ANDROID_HOME) { $env:ANDROID_HOME = Join-Path $env:LOCALAPPDATA 'Android/Sdk' }
if (!$env:JAVA_HOME) { throw 'Set JAVA_HOME to a JDK 17 installation' }
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
function Assert-ToolSucceeded([string] $Step) {
    if ($LASTEXITCODE -ne 0) { throw "$Step failed with exit code $LASTEXITCODE" }
}
New-Item -ItemType Directory -Path $cache -Force | Out-Null
if ($Check) {
    $classes = Join-Path $cache 'launcher-tests'
    javac --release 11 -encoding UTF-8 -d $classes (Join-Path $root 'launcher/src/night/touch/TitleLayout.java') (Join-Path $root 'launcher/tests/TitleCheck.java')
    Assert-ToolSucceeded 'compile launcher checks'
    java -cp $classes night.touch.TitleCheck
    Assert-ToolSucceeded 'launcher checks'
}
if (!$EngineDirectory -and (Test-Path -LiteralPath (Join-Path $root 'engine/Cargo.toml'))) {
    $EngineDirectory = Join-Path $root 'engine'
}
if (!$EngineDirectory) {
    $EngineDirectory = Join-Path $cache 'th08-native'
    if (!(Test-Path -LiteralPath $EngineDirectory)) {
        git init --quiet $EngineDirectory
        Assert-ToolSucceeded 'git init'
        git -C $EngineDirectory fetch --depth 1 https://github.com/MinadukiTouka/th08.git $revision
        Assert-ToolSucceeded 'fetch engine'
        git -C $EngineDirectory checkout --quiet --detach FETCH_HEAD
        Assert-ToolSucceeded 'checkout engine'
    }
    if ((git -C $EngineDirectory rev-parse HEAD) -ne $revision) { throw 'Unexpected engine revision' }
    git -C $EngineDirectory apply --reverse --check $patch 2>$null
    if ($LASTEXITCODE -ne 0) {
        git -C $EngineDirectory apply --check $patch
        Assert-ToolSucceeded 'check patch against clean engine'
        git -C $EngineDirectory apply $patch
        Assert-ToolSucceeded 'apply engine patch'
    }
}
$engine = (Resolve-Path -LiteralPath $EngineDirectory).Path
if (!$KeyFile) { $KeyFile = Join-Path $engine 'target/android/debug.keystore' }
$libDir = Join-Path $cache 'touch-arm64-v020'
if (Test-Path -LiteralPath $libDir) {
    $entry = Get-Item -LiteralPath $libDir -Force
    if ($entry.LinkType -or $entry.FullName -ne [IO.Path]::GetFullPath($libDir)) {
        throw 'Unexpected native output location'
    }
}
if ($GameDirectory) {
    $GameDirectory = (Resolve-Path -LiteralPath $GameDirectory).Path
    foreach ($file in 'th08.dat','thbgm.dat') {
        if (!(Test-Path -LiteralPath (Join-Path $GameDirectory $file) -PathType Leaf)) {
            throw "Missing $file in $GameDirectory"
        }
    }
}
Push-Location $engine
try {
    if ($Check) {
        $env:TH08_CHECK_TITLE = $GameDirectory
        cargo test --locked -p th08-core --lib -- --test-threads=1
        Assert-ToolSucceeded 'engine tests'
        cargo test --locked -p th08 --lib -- --test-threads=1
        Assert-ToolSucceeded 'host tests'
    }
    # Keep Android linker flags out of the Windows title exporter and future builds.
    & (Join-Path $PSHOME 'pwsh.exe') -NoProfile -File (Join-Path $engine 'tools/android/cargo_android.ps1') $libDir arm64-v8a
    Assert-ToolSucceeded 'ARM64 build'
    if ($GameDirectory) {
        $title = Join-Path $cache 'personal-title-v020'
        if (!(Test-Path -LiteralPath (Join-Path $GameDirectory 'th08.exe') -PathType Leaf)) {
            $title = Join-Path $cache 'personal-title-no-icon-v020'
        }
        cargo run --locked -p th08-tools --bin title-export -- $GameDirectory $title
        Assert-ToolSucceeded 'export private title art'
        $exe = Join-Path $GameDirectory 'th08.exe'
        if (Test-Path -LiteralPath $exe -PathType Leaf) {
            Add-Type -AssemblyName System.Drawing
            $icon = [Drawing.Icon]::ExtractAssociatedIcon($exe)
            if ($icon) {
                $bitmap = $icon.ToBitmap()
                try { $bitmap.Save((Join-Path $title 'icon.png'),[Drawing.Imaging.ImageFormat]::Png) }
                finally { $bitmap.Dispose(); $icon.Dispose() }
            }
        }
    }
} finally { Pop-Location }
$package = Join-Path $root 'launcher/package.py'
$lib = Join-Path $libDir 'arm64-v8a/libth08.so'
python $package --lib $lib --key $KeyFile --out (Join-Path $dist 'v0.2.0/TH08-Touch.apk')
Assert-ToolSucceeded 'public APK'
if ($GameDirectory) {
    python $package --lib $lib --key $KeyFile --out (Join-Path $dist 'TH08-Touch-v0.2.0-CN-arm64.apk') --personal $GameDirectory --title $title
    Assert-ToolSucceeded 'personal APK'
}
