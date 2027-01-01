param(
    [switch]$Release
)

$ErrorActionPreference = "Stop"

$repoRoot = Split-Path -Parent $PSScriptRoot
$javaHome = "C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot"
if (Test-Path $javaHome) { $env:JAVA_HOME = $javaHome }
$sdkRoot = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "$env:LOCALAPPDATA\Android\Sdk" }
$env:ANDROID_HOME = $sdkRoot
$env:ANDROID_SDK_ROOT = $sdkRoot

Write-Host "Step 1/2: Building Rust core + UniFFI bindings..." -ForegroundColor Cyan
& (Join-Path $PSScriptRoot "build-rust-android.ps1")
if ($LASTEXITCODE -ne 0) { throw "Rust Android build failed" }

$task = if ($Release) { "assembleRelease" } else { "assembleDebug" }
$variantLabel = if ($Release) { "Release (R8)" } else { "Debug" }
Write-Host "Step 2/2: Building Android $variantLabel APK..." -ForegroundColor Cyan
$androidDir = Join-Path $repoRoot "android"
Push-Location $androidDir
try {
    & .\gradlew.bat $task --stacktrace
    if ($LASTEXITCODE -ne 0) { throw "Gradle $task failed" }
} finally {
    Pop-Location
}

$apkRel = if ($Release) { "app\build\outputs\apk\release\app-release.apk" } else { "app\build\outputs\apk\debug\app-debug.apk" }
$apk = Join-Path $androidDir $apkRel
if (-not (Test-Path $apk)) { throw "APK not found at $apk" }
$sizeMb = [math]::Round((Get-Item $apk).Length / 1MB, 2)
Write-Host "SUCCESS! APK built: $apk ($sizeMb MB)" -ForegroundColor Green
