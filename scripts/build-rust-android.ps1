$ErrorActionPreference = "Stop"

$repoRoot = Split-Path -Parent $PSScriptRoot
$rustDir = Join-Path $repoRoot "rust"
$jniLibsDir = Join-Path $repoRoot "android\app\src\main\jniLibs"
$kotlinOutDir = Join-Path $repoRoot "android\app\src\main\java"

# Ensure Cargo & WinLibs are on PATH for this session
$cargoBin = "$env:USERPROFILE\.cargo\bin"
$winlibsBin = "$env:LOCALAPPDATA\winlibs\mingw64\bin"
if (Test-Path $cargoBin) { $env:PATH = "$cargoBin;$env:PATH" }
if (Test-Path $winlibsBin) { $env:PATH = "$winlibsBin;$env:PATH" }

# Locate Android NDK
$ndkHome = $env:ANDROID_NDK_HOME
if (-not $ndkHome -or -not (Test-Path $ndkHome)) {
    $ndkHome = "$env:LOCALAPPDATA\Android\Sdk\ndk\27.2.12479018"
}
if (-not (Test-Path $ndkHome)) {
    throw "Android NDK not found at $ndkHome"
}
$env:ANDROID_NDK_HOME = $ndkHome
$ndkBin = "$ndkHome\toolchains\llvm\prebuilt\windows-x86_64\bin"

$targets = @(
    @{ Triple = "aarch64-linux-android";   Abi = "arm64-v8a";   ClangPrefix = "aarch64-linux-android26";   EnvSuffix = "aarch64_linux_android";   CargoEnv = "AARCH64_LINUX_ANDROID" },
    @{ Triple = "armv7-linux-androideabi"; Abi = "armeabi-v7a"; ClangPrefix = "armv7a-linux-androideabi26"; EnvSuffix = "armv7_linux_androideabi"; CargoEnv = "ARMV7_LINUX_ANDROID" },
    @{ Triple = "x86_64-linux-android";    Abi = "x86_64";      ClangPrefix = "x86_64-linux-android26";    EnvSuffix = "x86_64_linux_android";    CargoEnv = "X86_64_LINUX_ANDROID" }
)

# Normalize Cargo env var name for armv7-linux-androideabi
$targets[1].CargoEnv = "ARMV7_LINUX_ANDROIDEABI"

Push-Location $rustDir
try {
    $env:RUSTFLAGS = "-C link-arg=-Wl,-z,max-page-size=16384"

    foreach ($t in $targets) {
        $triple = $t.Triple
        $abi = $t.Abi
        $clangCmd = Join-Path $ndkBin "$($t.ClangPrefix)-clang.cmd"
        $clangExe = Join-Path $ndkBin "clang.exe"
        $arExe = Join-Path $ndkBin "llvm-ar.exe"

        if (-not (Test-Path $clangCmd)) {
            throw "NDK clang wrapper not found: $clangCmd"
        }

        Write-Host "=== Building Rust core for $triple ($abi) ===" -ForegroundColor Cyan

        Set-Item -Path "Env:CARGO_TARGET_$($t.CargoEnv)_LINKER" -Value $clangCmd
        Set-Item -Path "Env:CC_$($t.EnvSuffix)" -Value $clangExe
        Set-Item -Path "Env:CFLAGS_$($t.EnvSuffix)" -Value "--target=$($t.ClangPrefix)"
        Set-Item -Path "Env:AR_$($t.EnvSuffix)" -Value $arExe

        & cargo build --release --target $triple
        if ($LASTEXITCODE -ne 0) {
            throw "cargo build failed for $triple"
        }

        $outAbiDir = Join-Path $jniLibsDir $abi
        New-Item -ItemType Directory -Force -Path $outAbiDir | Out-Null
        $soSrc = Join-Path $rustDir "target\$triple\release\libytmusic_core.so"
        $soDst = Join-Path $outAbiDir "libytmusic_core.so"
        Copy-Item -Path $soSrc -Destination $soDst -Force
        $sizeMb = [math]::Round((Get-Item $soDst).Length / 1MB, 2)
        Write-Host "Copied $abi/libytmusic_core.so ($sizeMb MB)" -ForegroundColor Green
    }

    Write-Host "=== Generating UniFFI Kotlin bindings ===" -ForegroundColor Cyan
    $env:RUSTFLAGS = ""
    & cargo build --lib
    if ($LASTEXITCODE -ne 0) {
        throw "host cargo build --lib failed"
    }
    New-Item -ItemType Directory -Force -Path $kotlinOutDir | Out-Null
    & cargo run --features uniffi-cli --bin uniffi-bindgen -- generate `
        --library "target/debug/ytmusic_core.dll" `
        --language kotlin `
        --out-dir $kotlinOutDir `
        --no-format
    if ($LASTEXITCODE -ne 0) {
        throw "uniffi-bindgen failed"
    }
    Write-Host "UniFFI Kotlin bindings generated in $kotlinOutDir" -ForegroundColor Green
} finally {
    Pop-Location
}
