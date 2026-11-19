[CmdletBinding()]
param(
    [string]$OutputApkName = 'proto-re-虐杀原形-中文版.apk',
    [string]$DxvkLibraryPath = '',
    [string]$BinkPatchLibraryPath = '',
    [string]$BinkPatchV80LibraryPath = '',
    [string]$FfmpegAarPath = '',
    [Parameter(Mandatory = $true)] [string]$KeystorePath,
    [Parameter(Mandatory = $true)] [string]$SigningPasswordFile,
    [string]$SigningKeyAlias = 'prototype-cn-release',
    [string]$ExpectedSignerSha256 = ''
)

$ErrorActionPreference = 'Stop'
$workspace = Split-Path $PSScriptRoot -Parent
$repoRoot = Join-Path $workspace 'proto-re-source\VinTeRuS-proto-re-47bfe9b'
$sdlSourceRoot = Join-Path $workspace 'proto-re-source\SDL2-source'
$upstreamApk = Join-Path $PSScriptRoot 'prototype.apk'
$keystore = $KeystorePath
$passwordFile = $SigningPasswordFile
$outputApk = Join-Path $PSScriptRoot $OutputApkName
$reportName = if ($OutputApkName -eq 'proto-re-虐杀原形-中文版.apk') {
    'proto-re-chinese-build.json'
} else {
    [System.IO.Path]::GetFileNameWithoutExtension($OutputApkName) + '-build.json'
}
$reportPath = Join-Path $PSScriptRoot $reportName
$expectedInputHash = '6b4c03a76684a171d679c444fb0c1727ee34a0a4b717924788046050a992b82b'
$expectedSignerHash = $ExpectedSignerSha256.ToLowerInvariant()
$expectedFfmpegAarHash = 'dc8cab0b42bf26f7035345145a2f4a6388fdbad4f1f9fcdaf545465595303044'

$javaHome = $env:JAVA_HOME
if (-not $javaHome) {
    $jdk = Get-ChildItem 'C:\Program Files\Eclipse Adoptium' -Directory -Filter 'jdk-17*' -ErrorAction SilentlyContinue |
        Sort-Object Name -Descending | Select-Object -First 1
    if ($jdk) { $javaHome = $jdk.FullName }
}
$sdkRoot = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
$tools = Join-Path $sdkRoot 'build-tools\36.1.0'
$platformJar = Join-Path $sdkRoot 'platforms\android-36.1\android.jar'
$java = Join-Path $javaHome 'bin\java.exe'
$javac = Join-Path $javaHome 'bin\javac.exe'
$jarTool = Join-Path $javaHome 'bin\jar.exe'
$aapt2 = Join-Path $tools 'aapt2.exe'
$aapt = Join-Path $tools 'aapt.exe'
$d8 = Join-Path $tools 'd8.bat'
$zipalign = Join-Path $tools 'zipalign.exe'
$apksigner = Join-Path $tools 'apksigner.bat'

foreach ($required in @($repoRoot, $sdlSourceRoot, $upstreamApk, $keystore, $passwordFile, $java, $javac, $jarTool,
        $aapt2, $aapt, $d8, $zipalign, $apksigner, $platformJar)) {
    if (-not (Test-Path -LiteralPath $required)) { throw "Required build input is missing: $required" }
}
if ($DxvkLibraryPath -and -not (Test-Path -LiteralPath $DxvkLibraryPath -PathType Leaf)) {
    throw "DXVK replacement library is missing: $DxvkLibraryPath"
}
foreach ($patchPath in @($BinkPatchLibraryPath, $BinkPatchV80LibraryPath)) {
    if ($patchPath -and -not (Test-Path -LiteralPath $patchPath -PathType Leaf)) {
        throw "Bink patch library is missing: $patchPath"
    }
}
if ([bool]$BinkPatchLibraryPath -ne [bool]$BinkPatchV80LibraryPath) {
    throw 'Both ARMv8.2 and ARMv8.0 Bink patch libraries are required.'
}
if (($BinkPatchLibraryPath -or $BinkPatchV80LibraryPath) -and -not $FfmpegAarPath) {
    throw 'The Bink patch requires its pinned FFmpeg runtime AAR.'
}
if ($FfmpegAarPath -and -not ($BinkPatchLibraryPath -or $BinkPatchV80LibraryPath)) {
    throw 'An FFmpeg runtime was specified without a Bink patch library.'
}
if ($FfmpegAarPath -and -not (Test-Path -LiteralPath $FfmpegAarPath -PathType Leaf)) {
    throw "FFmpeg runtime AAR is missing: $FfmpegAarPath"
}
if ($FfmpegAarPath) {
    $ffmpegAarHash = (Get-FileHash -LiteralPath $FfmpegAarPath -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($ffmpegAarHash -ne $expectedFfmpegAarHash) {
        throw 'The FFmpeg runtime does not match the pinned, verified free-tier build.'
    }
} else {
    $ffmpegAarHash = $null
}

$inputHash = (Get-FileHash -LiteralPath $upstreamApk -Algorithm SHA256).Hash.ToLowerInvariant()
if ($inputHash -ne $expectedInputHash) { throw 'The upstream APK does not match the audited proto-re v0.2.0 release.' }

$sdlRoot = Get-ChildItem -LiteralPath $sdlSourceRoot -Directory | Select-Object -First 1
$sdlJava = Join-Path $sdlRoot.FullName 'android-project\app\src\main\java\org\libsdl\app'
if (-not (Test-Path -LiteralPath $sdlJava)) { throw 'SDL2 Android Java sources were not found.' }

$tempRoot = [System.IO.Path]::GetFullPath($env:TEMP)
$work = Join-Path $tempRoot ('proto-re-chinese-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $work | Out-Null
$previousJavaHome = $env:JAVA_HOME
$password = $null

try {
    $srcRoot = Join-Path $work 'src'
    $androidSrc = Join-Path $srcRoot 'android'
    $sdlSrc = Join-Path $srcRoot 'sdl'
    $classes = Join-Path $work 'classes'
    $classesJar = Join-Path $work 'classes.jar'
    $dexDir = Join-Path $work 'dex'
    $pkg = Join-Path $work 'pkg'
    $nativeDir = Join-Path $pkg 'lib\arm64-v8a'
    $resZip = Join-Path $work 'resources.zip'
    $baseApk = Join-Path $work 'base.apk'
    $alignedApk = Join-Path $work 'aligned.apk'
    $signedApk = Join-Path $work 'signed.apk'
    $tempKeystore = Join-Path $work 'signing-key.p12'

    New-Item -ItemType Directory -Path $androidSrc, $sdlSrc, $classes, $dexDir, $pkg, $nativeDir | Out-Null
    Copy-Item -LiteralPath (Join-Path $repoRoot 'android\AndroidManifest.xml') -Destination $androidSrc
    Copy-Item -LiteralPath (Join-Path $repoRoot 'android\res') -Destination $androidSrc -Recurse
    Copy-Item -LiteralPath (Join-Path $repoRoot 'android\java') -Destination $androidSrc -Recurse
    Get-ChildItem -LiteralPath $sdlJava -Filter '*.java' -File | Copy-Item -Destination $sdlSrc

    $javaSources = @(
        Get-ChildItem -LiteralPath $sdlSrc -Filter '*.java' -File | ForEach-Object FullName
        Get-ChildItem -LiteralPath (Join-Path $androidSrc 'java') -Filter '*.java' -File -Recurse | ForEach-Object FullName
    )
    $env:JAVA_HOME = $javaHome
    & $javac --release 11 -nowarn -encoding UTF-8 -cp $platformJar -d $classes @javaSources
    if ($LASTEXITCODE -ne 0) { throw "javac failed: $LASTEXITCODE" }

    & $jarTool --create --file $classesJar -C $classes .
    if ($LASTEXITCODE -ne 0) { throw "JAR packaging failed: $LASTEXITCODE" }
    & $d8 --release --min-api 26 --lib $platformJar --output $dexDir $classesJar
    if ($LASTEXITCODE -ne 0) { throw "D8 failed: $LASTEXITCODE" }

    & $aapt2 compile --dir (Join-Path $androidSrc 'res') -o $resZip
    if ($LASTEXITCODE -ne 0) { throw "aapt2 resource compilation failed: $LASTEXITCODE" }
    & $aapt2 link -o $baseApk -I $platformJar --manifest (Join-Path $androidSrc 'AndroidManifest.xml') `
        -R $resZip --auto-add-overlay --min-sdk-version 26 --target-sdk-version 35
    if ($LASTEXITCODE -ne 0) { throw "aapt2 manifest/resource link failed: $LASTEXITCODE" }

    Copy-Item -LiteralPath (Join-Path $dexDir 'classes.dex') -Destination (Join-Path $pkg 'classes.dex')
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $sourceArchive = [System.IO.Compression.ZipFile]::OpenRead($upstreamApk)
    try {
        $nativeEntries = @($sourceArchive.Entries | Where-Object { $_.FullName -match '^lib/arm64-v8a/[^/]+\.so$' })
        if ($nativeEntries.Count -ne 12) { throw "Expected 12 arm64 native libraries, found $($nativeEntries.Count)." }
        foreach ($entry in $nativeEntries) {
            $destination = Join-Path $nativeDir ([System.IO.Path]::GetFileName($entry.FullName))
            [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $destination, $true)
        }
    } finally {
        $sourceArchive.Dispose()
    }

    $ffmpegLibraries = @()
    if ($FfmpegAarPath) {
        $ffmpegArchive = [System.IO.Compression.ZipFile]::OpenRead($FfmpegAarPath)
        try {
            foreach ($name in @('libavcodec.so', 'libavformat.so', 'libavutil.so', 'libswscale.so',
                    'libswresample.so', 'libc++_shared.so')) {
                $entry = $ffmpegArchive.GetEntry("jni/arm64-v8a/$name")
                if (-not $entry) { throw "The FFmpeg AAR is missing arm64-v8a/$name." }
                $destination = Join-Path $nativeDir $name
                [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $destination, $true)
                $ffmpegLibraries += $name
            }
            $licenseEntries = @($ffmpegArchive.Entries | Where-Object {
                $_.FullName -match '^res/raw/(license[^/]*|source)\.txt$'
            })
            if ($licenseEntries.Count -eq 0) { throw 'The FFmpeg AAR has no bundled license files.' }
            $licenseDir = Join-Path $pkg 'assets\ffmpeg-licenses'
            New-Item -ItemType Directory -Path $licenseDir -Force | Out-Null
            foreach ($entry in $licenseEntries) {
                $destination = Join-Path $licenseDir ([System.IO.Path]::GetFileName($entry.FullName))
                [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $destination, $true)
            }
        } finally {
            $ffmpegArchive.Dispose()
        }
    }

    if ($BinkPatchLibraryPath) {
        Copy-Item -LiteralPath $BinkPatchLibraryPath -Destination (Join-Path $nativeDir 'libbink_patch.so') -Force
    }
    if ($BinkPatchV80LibraryPath) {
        Copy-Item -LiteralPath $BinkPatchV80LibraryPath -Destination (Join-Path $nativeDir 'libbink_patch_v80.so') -Force
    }

    if ($DxvkLibraryPath) {
        Copy-Item -LiteralPath $DxvkLibraryPath -Destination (Join-Path $nativeDir 'libdxvk_d3d9.so') -Force
    }

    $apkArchive = [System.IO.Compression.ZipFile]::Open($baseApk, [System.IO.Compression.ZipArchiveMode]::Update)
    try {
        foreach ($file in Get-ChildItem -LiteralPath $pkg -File -Recurse) {
            $entryName = $file.FullName.Substring($pkg.Length).TrimStart('\').Replace('\', '/')
            [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
                $apkArchive, $file.FullName, $entryName, [System.IO.Compression.CompressionLevel]::Optimal) | Out-Null
        }
    } finally {
        $apkArchive.Dispose()
    }

    & $zipalign -P 16 -f 4 $baseApk $alignedApk
    if ($LASTEXITCODE -ne 0) { throw "zipalign failed: $LASTEXITCODE" }
    & $zipalign -c -P 16 4 $alignedApk
    if ($LASTEXITCODE -ne 0) { throw 'zipalign verification failed.' }

    Copy-Item -LiteralPath $keystore -Destination $tempKeystore
    $password = (Get-Content -LiteralPath $passwordFile -Raw -Encoding UTF8).Trim()
    $env:PROTOTYPE_APK_SIGNING_PASSWORD = $password
    & $apksigner sign --ks $tempKeystore --ks-key-alias $SigningKeyAlias `
        --ks-pass 'env:PROTOTYPE_APK_SIGNING_PASSWORD' --key-pass 'env:PROTOTYPE_APK_SIGNING_PASSWORD' `
        --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true `
        --v4-signing-enabled false --out $signedApk $alignedApk
    if ($LASTEXITCODE -ne 0) { throw "APK signing failed: $LASTEXITCODE" }

    $signature = & $apksigner verify --verbose --print-certs $signedApk 2>&1
    if ($LASTEXITCODE -ne 0) { throw 'APK signature verification failed.' }
    $signatureText = $signature -join "`n"
    if ($expectedSignerHash -and $signatureText -notmatch $expectedSignerHash) { throw 'The APK was signed with a different key than the tested Chinese build.' }

    & $zipalign -c -P 16 4 $signedApk
    if ($LASTEXITCODE -ne 0) { throw 'Signed APK alignment verification failed.' }
    $badging = & $aapt dump badging $signedApk 2>&1
    if ($LASTEXITCODE -ne 0) { throw 'Could not inspect the built APK manifest.' }
    $badgingText = $badging -join "`n"
    if ($badgingText -notmatch "application-label:'虐杀原形'" -or
            $badgingText -notmatch "package: name='com\.protore\.game'") {
        throw 'The APK label or package name is incorrect.'
    }

    $dexText = [System.Text.Encoding]::UTF8.GetString([System.IO.File]::ReadAllBytes((Join-Path $pkg 'classes.dex')))
    foreach ($sample in @('未找到游戏文件', '重新检查', '帧率上限', '显示帧率', '拖动按钮和摇杆调整位置',
            '帧生成倍率', 'LSFG模式', '运动分辨率', 'Lossless.dll', '验证通过', '游戏 %.0f / 输出 %.0f FPS')) {
        if (-not $dexText.Contains($sample)) { throw "Translated UI text is missing from classes.dex: $sample" }
    }

    Copy-Item -LiteralPath $signedApk -Destination $outputApk -Force
    $report = [ordered]@{
        source_commit = '47bfe9be6064e8b311ac95a70d44e6260f13c0c1'
        upstream_apk_sha256 = $inputHash
        apk_sha256 = (Get-FileHash -LiteralPath $outputApk -Algorithm SHA256).Hash.ToLowerInvariant()
        package_name = 'com.protore.game'
        app_label = '虐杀原形'
        signer_certificate_sha256 = ([regex]::Match($signatureText, 'certificate SHA-256 digest: ([0-9a-fA-F]+)')).Groups[1].Value
        native_libraries_reused = $nativeEntries.Count
        native_library_source = 'proto-re v0.2.0 release APK, SHA-256 verified'
        bink_patch_library = [bool]$BinkPatchLibraryPath
        bink_patch_v80_library = [bool]$BinkPatchV80LibraryPath
        ffmpeg_runtime_sha256 = $ffmpegAarHash
        ffmpeg_libraries_packaged = $ffmpegLibraries
        ffmpeg_license_files_packaged = if ($FfmpegAarPath) { $licenseEntries.Count } else { 0 }
        dxvk_library_override = [bool]$DxvkLibraryPath
        dxvk_library_sha256 = if ($DxvkLibraryPath) {
            (Get-FileHash -LiteralPath (Join-Path $nativeDir 'libdxvk_d3d9.so') -Algorithm SHA256).Hash.ToLowerInvariant()
        } else { $null }
        game_data_bundled = $false
    }
    [System.IO.File]::WriteAllText($reportPath, ($report | ConvertTo-Json -Depth 4), [System.Text.UTF8Encoding]::new($false))
    $report | ConvertTo-Json -Depth 4
    Write-Output "Finished: $outputApk"
} finally {
    $env:JAVA_HOME = $previousJavaHome
    Remove-Item Env:PROTOTYPE_APK_SIGNING_PASSWORD -ErrorAction SilentlyContinue
    $password = $null
    $resolvedWork = [System.IO.Path]::GetFullPath($work)
    $tempPrefix = [System.IO.Path]::GetFullPath((Join-Path $tempRoot 'proto-re-chinese-'))
    if ((Test-Path -LiteralPath $resolvedWork) -and
            $resolvedWork.StartsWith($tempPrefix, [System.StringComparison]::OrdinalIgnoreCase)) {
        Remove-Item -LiteralPath $resolvedWork -Recurse -Force
    }
}
