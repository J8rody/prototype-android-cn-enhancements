[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [string]$FfmpegAarPath,
    [Parameter(Mandatory = $true)]
    [string]$FfmpegSourceZipPath,
    [string]$MainLibraryDirectory = (Join-Path $PSScriptRoot 'decoded\lib\arm64-v8a'),
    [string]$OutputDirectory = (Join-Path (Split-Path $PSScriptRoot -Parent) 'proto-re-source\build\android-bink-patch')
)

$ErrorActionPreference = 'Stop'
$expectedAarHash = 'dc8cab0b42bf26f7035345145a2f4a6388fdbad4f1f9fcdaf545465595303044'
$expectedSourceHash = 'd86c5cce8c25050fcd0453adbeeb202d763ddd76966216f9d5270088cb1e5a7c'

foreach ($path in @($FfmpegAarPath, $FfmpegSourceZipPath, $MainLibraryDirectory)) {
    if (-not (Test-Path -LiteralPath $path)) { throw "Required Bink build input is missing: $path" }
}
if (-not (Test-Path -LiteralPath (Join-Path $MainLibraryDirectory 'libmain.so')) -or
        -not (Test-Path -LiteralPath (Join-Path $MainLibraryDirectory 'libmain_v80.so'))) {
    throw "Both libmain.so and libmain_v80.so must exist under $MainLibraryDirectory."
}

$aarHash = (Get-FileHash -LiteralPath $FfmpegAarPath -Algorithm SHA256).Hash.ToLowerInvariant()
if ($aarHash -ne $expectedAarHash) { throw 'The FFmpeg AAR is not the pinned FFmpeg 6.0.4 free-tier build.' }
$sourceHash = (Get-FileHash -LiteralPath $FfmpegSourceZipPath -Algorithm SHA256).Hash.ToLowerInvariant()
if ($sourceHash -ne $expectedSourceHash) { throw 'The FFmpeg source archive is not the pinned n6.1.6 source.' }

$ndkRoot = Join-Path $env:LOCALAPPDATA 'Android\Sdk\ndk'
$ndk = Get-ChildItem -LiteralPath $ndkRoot -Directory | Sort-Object Name -Descending | Select-Object -First 1
if (-not $ndk) { throw "Android NDK was not found under $ndkRoot." }
$toolchain = Join-Path $ndk.FullName 'toolchains\llvm\prebuilt\windows-x86_64\bin'
$clang = Join-Path $toolchain 'clang++.exe'
$strip = Join-Path $toolchain 'llvm-strip.exe'
foreach ($tool in @($clang, $strip)) {
    if (-not (Test-Path -LiteralPath $tool)) { throw "Required NDK tool is missing: $tool" }
}

$repoRoot = Join-Path (Split-Path $PSScriptRoot -Parent) 'proto-re-source\VinTeRuS-proto-re-47bfe9b'
$sourceFile = Join-Path $repoRoot 'src\native\bink.cpp'
$recompInclude = Join-Path $repoRoot 'src\recomp'
if (-not (Test-Path -LiteralPath $sourceFile)) { throw "Bink source is missing: $sourceFile" }

$resolvedOutput = [System.IO.Path]::GetFullPath($OutputDirectory)
New-Item -ItemType Directory -Path $resolvedOutput -Force | Out-Null
$tempRoot = [System.IO.Path]::GetFullPath($env:TEMP)
$work = Join-Path $tempRoot ('proto-re-bink-build-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $work | Out-Null

try {
    $sourceRoot = Join-Path $work 'source'
    $aarRoot = Join-Path $work 'aar'
    $sdk = Join-Path $work 'ffmpeg-sdk'
    $include = Join-Path $sdk 'include'
    $libraries = Join-Path $sdk 'lib'
    Expand-Archive -LiteralPath $FfmpegSourceZipPath -DestinationPath $sourceRoot
    Expand-Archive -LiteralPath $FfmpegAarPath -DestinationPath $aarRoot
    $ffmpegSource = Get-ChildItem -LiteralPath $sourceRoot -Directory | Select-Object -First 1
    if (-not $ffmpegSource) { throw 'FFmpeg source archive has no source directory.' }
    New-Item -ItemType Directory -Path $include, $libraries -Force | Out-Null

    foreach ($component in @('libavutil', 'libavcodec', 'libavformat', 'libswscale', 'libswresample')) {
        $componentSource = Join-Path $ffmpegSource.FullName $component
        $componentInclude = Join-Path $include $component
        New-Item -ItemType Directory -Path $componentInclude -Force | Out-Null
        foreach ($header in Get-ChildItem -LiteralPath $componentSource -File -Filter '*.h' -Recurse) {
            $relative = $header.FullName.Substring($componentSource.Length).TrimStart('\')
            $destination = Join-Path $componentInclude $relative
            New-Item -ItemType Directory -Path (Split-Path $destination -Parent) -Force | Out-Null
            Copy-Item -LiteralPath $header.FullName -Destination $destination
        }
        Get-ChildItem -LiteralPath $componentSource -File -Filter '*.h' |
            Copy-Item -Destination $componentInclude -Force
    }

    $avconfig = @'
#ifndef AVUTIL_AVCONFIG_H
#define AVUTIL_AVCONFIG_H
#define AV_HAVE_BIGENDIAN 0
#define AV_HAVE_FAST_UNALIGNED 1
#define AV_HAVE_INCOMPATIBLE_LIBAV_ABI 0
#endif
'@
    [System.IO.File]::WriteAllText(
        (Join-Path $include 'libavutil\avconfig.h'), $avconfig, [System.Text.UTF8Encoding]::new($false))

    foreach ($name in @('libavcodec.so', 'libavformat.so', 'libavutil.so', 'libswscale.so',
            'libswresample.so', 'libc++_shared.so')) {
        $library = Join-Path $aarRoot "jni\arm64-v8a\$name"
        if (-not (Test-Path -LiteralPath $library)) { throw "FFmpeg AAR is missing jni/arm64-v8a/$name." }
        Copy-Item -LiteralPath $library -Destination (Join-Path $libraries $name)
    }

    $mainDirectory = [System.IO.Path]::GetFullPath($MainLibraryDirectory)
    $outputs = @(
        @{ Name = 'libbink_patch.so'; Main = '-lmain'; Arch = @('-march=armv8.2-a+rcpc', '-mtune=cortex-a76') },
        @{ Name = 'libbink_patch_v80.so'; Main = '-l:libmain_v80.so'; Arch = @('-march=armv8-a', '-moutline-atomics') }
    )
    foreach ($item in $outputs) {
        $output = Join-Path $resolvedOutput $item.Name
        $args = @(
            '--target=aarch64-linux-android26',
            '-std=c++17', '-O2', '-fPIC', '-shared'
        ) + $item.Arch + @(
            '-DPROTORE_ENABLE_FFMPEG',
            '-DRECOMP_FLAT_MEMORY', '-DRECOMP_GUEST_BASE=0x1000000000ull',
            "-I$recompInclude", "-I$include",
            '-Wl,-Bsymbolic', '-Wl,--no-undefined', "-Wl,-soname,$($item.Name)",
            '-Wl,-z,max-page-size=16384',
            "-L$mainDirectory", "-L$libraries",
            "-Wl,-rpath-link,$mainDirectory", "-Wl,-rpath-link,$libraries",
            $sourceFile, $item.Main,
            '-lavformat', '-lavcodec', '-lswscale', '-lswresample', '-lavutil',
            '-lc++_shared', '-lcamera2ndk', '-lmediandk', '-ldl', '-llog', '-landroid',
            '-o', $output
        )
        & $clang @args
        if ($LASTEXITCODE -ne 0) { throw "FFmpeg Bink patch build failed for $($item.Name)." }
        & $strip --strip-unneeded $output
        if ($LASTEXITCODE -ne 0) { throw "Could not strip $($item.Name)." }
    }

    $report = [ordered]@{
        ffmpeg_aar_sha256 = $aarHash
        ffmpeg_source_sha256 = $sourceHash
        source_file = $sourceFile
        main_library_directory = $mainDirectory
        outputs = @(
            foreach ($item in $outputs) {
                [ordered]@{
                    file = $item.Name
                    sha256 = (Get-FileHash -LiteralPath (Join-Path $resolvedOutput $item.Name) -Algorithm SHA256).Hash.ToLowerInvariant()
                    size = (Get-Item -LiteralPath (Join-Path $resolvedOutput $item.Name)).Length
                }
            }
        )
    }
    $report | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $resolvedOutput 'bink-patch-build.json') -Encoding UTF8
    $report | ConvertTo-Json -Depth 5
} finally {
    $resolvedWork = [System.IO.Path]::GetFullPath($work)
    $tempPrefix = [System.IO.Path]::GetFullPath((Join-Path $tempRoot 'proto-re-bink-build-'))
    if ((Test-Path -LiteralPath $resolvedWork) -and
            $resolvedWork.StartsWith($tempPrefix, [System.StringComparison]::OrdinalIgnoreCase)) {
        Remove-Item -LiteralPath $resolvedWork -Recurse -Force
    }
}
