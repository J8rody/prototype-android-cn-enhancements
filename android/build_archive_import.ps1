[CmdletBinding()]
param([string]$DependencyRoot=(Join-Path (Split-Path $PSScriptRoot -Parent) 'third_party/archive-import'),
      [string]$OutputDirectory=(Join-Path (Split-Path $PSScriptRoot -Parent) 'build/archive-import-arm64'),
      [int]$Parallel=4)
$ErrorActionPreference='Stop'
$taskNdk=Join-Path $env:LOCALAPPDATA 'Android/Sdk/ndk/26.1.10909125'
$taskPrefix=Join-Path $OutputDirectory 'prefix'
New-Item -ItemType Directory -Path $OutputDirectory -Force | Out-Null
foreach($taskInput in @(@('libarchive-3.8.11.tar.xz','a3dc0872b1b39da34dc18ef1b944f0f11ffd37425d70ae04be679279f1cf43d2'),@('xz-5.8.4.tar.xz','4ce24038fd4221e0d13bc1a2de7a4db56e90b92b3bf75321f6c14be73f65de4b'))){
    if((Get-FileHash -LiteralPath (Join-Path $DependencyRoot $taskInput[0]) -Algorithm SHA256).Hash.ToLowerInvariant() -ne $taskInput[1]){
        throw "Dependency digest mismatch: $($taskInput[0])"
    }
}
$taskCommon=@('-G','Ninja',"-DCMAKE_TOOLCHAIN_FILE=$taskNdk/build/cmake/android.toolchain.cmake",'-DANDROID_ABI=arm64-v8a','-DANDROID_PLATFORM=android-26','-DCMAKE_BUILD_TYPE=Release','-DCMAKE_POSITION_INDEPENDENT_CODE=ON','-DANDROID_STL=none')
$taskLzmaArgs=@('-S',(Join-Path $DependencyRoot 'xz-5.8.4'),'-B',(Join-Path $OutputDirectory 'lzma'))+$taskCommon
$taskLzmaArgs+=@("-DCMAKE_INSTALL_PREFIX=$taskPrefix",'-DCMAKE_INSTALL_LIBDIR=lib','-DBUILD_SHARED_LIBS=OFF','-DBUILD_TESTING=OFF','-DXZ_TOOL_XZ=OFF','-DXZ_TOOL_XZDEC=OFF','-DXZ_TOOL_LZMADEC=OFF','-DXZ_TOOL_LZMAINFO=OFF','-DXZ_TOOL_SCRIPTS=OFF','-DXZ_DOXYGEN=OFF')
& cmake @taskLzmaArgs *> (Join-Path $OutputDirectory 'configure-lzma.log')
if($LASTEXITCODE -ne 0){Get-Content -LiteralPath (Join-Path $OutputDirectory 'configure-lzma.log') -Tail 45;throw 'LZMA configure failed'}
& cmake --build (Join-Path $OutputDirectory 'lzma') --parallel $Parallel *> (Join-Path $OutputDirectory 'build-lzma.log')
if($LASTEXITCODE -ne 0){Get-Content -LiteralPath (Join-Path $OutputDirectory 'build-lzma.log') -Tail 45;throw 'LZMA build failed'}
& cmake --install (Join-Path $OutputDirectory 'lzma') *> (Join-Path $OutputDirectory 'install-lzma.log')
if($LASTEXITCODE -ne 0){throw 'LZMA install failed'}
Write-Output 'Built pinned LZMA dependency for ARM64'
$taskSource=Join-Path (Split-Path $PSScriptRoot -Parent) 'src/native/archive_import'
$taskArchiveArgs=@('-S',$taskSource,'-B',(Join-Path $OutputDirectory 'native'))+$taskCommon
$taskArchiveArgs+=@("-DLZMA_PREFIX=$taskPrefix","-DLIBARCHIVE_SOURCE=$DependencyRoot/libarchive-3.8.11")
& cmake @taskArchiveArgs *> (Join-Path $OutputDirectory 'configure-archive.log')
if($LASTEXITCODE -ne 0){Get-Content -LiteralPath (Join-Path $OutputDirectory 'configure-archive.log') -Tail 55;throw 'Archive configure failed'}
& cmake --build (Join-Path $OutputDirectory 'native') --target protoarchive --parallel $Parallel *> (Join-Path $OutputDirectory 'build-archive.log')
if($LASTEXITCODE -ne 0){Get-Content -LiteralPath (Join-Path $OutputDirectory 'build-archive.log') -Tail 55;throw 'Archive build failed'}
$taskLibrary=Join-Path $OutputDirectory 'native/libprotoarchive.so'
& (Join-Path $taskNdk 'toolchains/llvm/prebuilt/windows-x86_64/bin/llvm-strip.exe') --strip-unneeded $taskLibrary
if($LASTEXITCODE -ne 0){throw 'Archive library strip failed'}
Write-Output "Built isolated import library: $taskLibrary"
