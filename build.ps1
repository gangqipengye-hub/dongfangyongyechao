param(
    [string]$AndroidSdk = "$env:LOCALAPPDATA\Android\Sdk",
    [string]$NativeCompiler = 'i686-w64-mingw32-gcc',
    [string]$JavaInstallation = $env:JAVA_HOME
)

$ErrorActionPreference = 'Stop'
$upstreamCommit = 'f8a211ce7fd776de9a2642b45d166016876eaa86'
$upstream = Join-Path $PSScriptRoot '.build\winlator-app'
$patch = Join-Path $PSScriptRoot 'winlator.patch'
$dist = Join-Path $PSScriptRoot 'dist'
$patchHash = (Get-FileHash -LiteralPath $patch -Algorithm SHA256).Hash.Substring(0, 12).ToLowerInvariant()
$source = Join-Path $PSScriptRoot ".build\winlator-$patchHash"

if (!(Test-Path -LiteralPath (Join-Path $upstream '.git') -PathType Container)) {
    New-Item -ItemType Directory -Path $upstream -Force | Out-Null
    git -C $upstream init
    if ($LASTEXITCODE) { throw 'Git initialization failed' }
}

git -C $upstream cat-file -e "$upstreamCommit^{commit}" 2>$null
if ($LASTEXITCODE) {
    git -C $upstream fetch --depth 1 https://github.com/brunodev85/winlator-app.git $upstreamCommit
    if ($LASTEXITCODE) { throw 'Fetching Winlator failed' }
}

if (!(Test-Path -LiteralPath (Join-Path $source '.git') -PathType Leaf)) {
    git -C $upstream worktree add --detach $source $upstreamCommit
    if ($LASTEXITCODE) { throw 'Creating a Winlator worktree failed' }
}

if ((git -C $source rev-parse HEAD) -ne $upstreamCommit) { throw 'Unexpected Winlator checkout' }
git -C $source apply --reverse --check $patch 2>$null
if ($LASTEXITCODE) {
    git -C $source apply $patch
    if ($LASTEXITCODE) { throw 'Applying the touch patch failed' }
}

$env:ANDROID_HOME = $AndroidSdk
if ($JavaInstallation) { $env:JAVA_HOME = $JavaInstallation }
Push-Location -LiteralPath $source
try {
    .\gradlew.bat --console=plain :app:assembleDebug
    if ($LASTEXITCODE) { throw 'Android APK build failed' }
} finally {
    Pop-Location
}

New-Item -ItemType Directory -Path $dist -Force | Out-Null
& $NativeCompiler -shared -O2 -Wall -Wextra '-Wl,--kill-at' -o (Join-Path $dist 'dinput8.dll') (Join-Path $PSScriptRoot 'guest\touch_input.c')
if ($LASTEXITCODE) { throw 'Windows input adapter build failed' }
Copy-Item -LiteralPath (Join-Path $source 'app\build\outputs\apk\debug\app-debug.apk') -Destination (Join-Path $dist 'TH08-Touch.apk')
