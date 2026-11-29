[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [string]$MoviePath,
    [Parameter(Mandatory = $true)]
    [string]$FfmpegIncludeDirectory,
    [Parameter(Mandatory = $true)]
    [string]$FfmpegLibraryDirectory,
    [Parameter(Mandatory = $true)]
    [string]$DeviceSerial
)

$ErrorActionPreference = 'Stop'
$sdkRoot = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
$ndkRoot = Join-Path $sdkRoot 'ndk'
$ndk = Get-ChildItem -LiteralPath $ndkRoot -Directory | Sort-Object Name -Descending | Select-Object -First 1
$toolchain = Join-Path $ndk.FullName 'toolchains\llvm\prebuilt\windows-x86_64\bin'
$clang = Join-Path $toolchain 'clang++.exe'
$adb = Join-Path $sdkRoot 'platform-tools\adb.exe'
$testSource = Join-Path $PSScriptRoot 'bink_test.cpp'
$binkSource = Join-Path (Split-Path $PSScriptRoot -Parent) 'bink.cpp'
$runtimeInclude = Join-Path (Split-Path $PSScriptRoot -Parent) '..\recomp'

foreach ($path in @($MoviePath, $FfmpegIncludeDirectory, $FfmpegLibraryDirectory, $clang, $adb,
        $testSource, $binkSource, $runtimeInclude)) {
    if (-not (Test-Path -LiteralPath $path)) { throw "Required Bink test input is missing: $path" }
}
if ([System.IO.Path]::GetExtension($MoviePath) -ne '.bik') { throw 'MoviePath must be a Bink .bik file.' }

$tempRoot = [System.IO.Path]::GetFullPath($env:TEMP)
$work = Join-Path $tempRoot ('proto-re-bink-test-' + [guid]::NewGuid().ToString('N'))
$remote = '/data/local/tmp/protore-bink-test-' + [guid]::NewGuid().ToString('N')
New-Item -ItemType Directory -Path $work | Out-Null
$remoteCreated = $false

try {
    $common = @(
        '--target=aarch64-linux-android26', '-std=c++17', '-O2', '-fPIE', '-pie',
        '-march=armv8.2-a+rcpc', '-mtune=cortex-a76', '-static-libstdc++',
        '-DRECOMP_FLAT_MEMORY', '-DRECOMP_GUEST_BASE=0x1000000000ull',
        "-I$runtimeInclude", "-I$FfmpegIncludeDirectory"
    )
    $disabled = Join-Path $work 'bink-test-disabled'
    & $clang @common $testSource $binkSource -o $disabled
    if ($LASTEXITCODE -ne 0) { throw 'Could not build the no-decoder baseline test.' }

    $enabled = Join-Path $work 'bink-test-ffmpeg'
    $ffmpegArgs = @(
        '-DPROTORE_ENABLE_FFMPEG', "-I$FfmpegIncludeDirectory",
        "-L$FfmpegLibraryDirectory",
        '-lavformat', '-lavcodec', '-lswscale', '-lswresample', '-lavutil',
        '-lc++_shared', '-lcamera2ndk', '-lmediandk', '-ldl', '-llog', '-landroid',
        '-Wl,--no-undefined'
    )
    & $clang @common $ffmpegArgs $testSource $binkSource -o $enabled
    if ($LASTEXITCODE -ne 0) { throw 'Could not build the FFmpeg Bink regression test.' }

    & $adb -s $DeviceSerial shell mkdir -p $remote
    if ($LASTEXITCODE -ne 0) { throw 'Could not create the device test directory.' }
    $remoteCreated = $true
    & $adb -s $DeviceSerial push $disabled $enabled $MoviePath "$remote/"
    if ($LASTEXITCODE -ne 0) { throw 'Could not copy the Bink test files to the device.' }
    & $adb -s $DeviceSerial push (Join-Path $FfmpegLibraryDirectory 'libavcodec.so') (Join-Path $FfmpegLibraryDirectory 'libavformat.so') (Join-Path $FfmpegLibraryDirectory 'libavutil.so') (Join-Path $FfmpegLibraryDirectory 'libswscale.so') (Join-Path $FfmpegLibraryDirectory 'libswresample.so') (Join-Path $FfmpegLibraryDirectory 'libc++_shared.so') "$remote/"
    if ($LASTEXITCODE -ne 0) { throw 'Could not copy the FFmpeg runtime to the device.' }

    & $adb -s $DeviceSerial shell chmod 700 "$remote/bink-test-disabled" "$remote/bink-test-ffmpeg"
    if ($LASTEXITCODE -ne 0) { throw 'Could not make the device test executables runnable.' }

    $movieName = Split-Path $MoviePath -Leaf
    $redBefore = & $adb -s $DeviceSerial shell "$remote/bink-test-disabled $remote/$movieName" 2>&1
    $redBeforeExit = $LASTEXITCODE
    if ($redBeforeExit -eq 0 -or ($redBefore -join [Environment]::NewLine) -notmatch 'valid Bink movie did not open') {
        throw 'The disabled baseline did not reproduce the expected Bink-open failure.'
    }
    Write-Output "RED before fix: $($redBefore -join ' ')"

    $greenCommand = 'LD_LIBRARY_PATH=' + $remote + ':/system/lib64 ' + $remote +
        '/bink-test-ffmpeg ' + $remote + '/' + $movieName
    $green = & $adb -s $DeviceSerial shell $greenCommand 2>&1
    if ($LASTEXITCODE -ne 0 -or ($green -join [Environment]::NewLine) -notmatch 'PASS:') {
        throw "FFmpeg Bink regression test failed: $($green -join ' ')"
    }
    Write-Output "GREEN: $($green -join ' ')"

    $redAfter = & $adb -s $DeviceSerial shell "$remote/bink-test-disabled $remote/$movieName" 2>&1
    $redAfterExit = $LASTEXITCODE
    if ($redAfterExit -eq 0 -or ($redAfter -join [Environment]::NewLine) -notmatch 'valid Bink movie did not open') {
        throw 'The disabled baseline did not fail again after the fix test.'
    }
    Write-Output "RED confirmation: $($redAfter -join ' ')"
} finally {
    if ($remoteCreated) {
        & $adb -s $DeviceSerial shell rm -rf $remote
    }
    $resolvedWork = [System.IO.Path]::GetFullPath($work)
    $tempPrefix = [System.IO.Path]::GetFullPath((Join-Path $tempRoot 'proto-re-bink-test-'))
    if ((Test-Path -LiteralPath $resolvedWork) -and
            $resolvedWork.StartsWith($tempPrefix, [System.StringComparison]::OrdinalIgnoreCase)) {
        Remove-Item -LiteralPath $resolvedWork -Recurse -Force
    }
}
