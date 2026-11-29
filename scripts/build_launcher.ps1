[CmdletBinding()]
param(
    [Parameter(Mandatory=$true)][string]$BaseApk,
    [Parameter(Mandatory=$true)][string]$KeystorePath,
    [Parameter(Mandatory=$true)][string]$SigningPasswordFile,
    [string]$SigningKeyAlias='prototype-cn-release',
    [string]$JavaHome=$env:JAVA_HOME,
    [string]$SdkRoot=$(if($env:ANDROID_HOME){$env:ANDROID_HOME}else{Join-Path $env:LOCALAPPDATA 'Android\Sdk'}),
    [string]$BuildToolsVersion='36.1.0',
    [string]$Platform='android-36.1',
    [string]$PythonExecutable='python',
    [string]$OutputApk=(Join-Path (Split-Path $PSScriptRoot -Parent) 'build\prototype-cn-local.apk')
)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$tools=Join-Path $SdkRoot "build-tools\$BuildToolsVersion"
$androidJar=Join-Path $SdkRoot "platforms\$Platform\android.jar"
if(-not $JavaHome){throw 'Set JAVA_HOME or pass -JavaHome (JDK 17).'}
$java=Join-Path $JavaHome 'bin\java.exe'
$javac=Join-Path $JavaHome 'bin\javac.exe'
$jar=Join-Path $JavaHome 'bin\jar.exe'
foreach($path in @($BaseApk,$KeystorePath,$SigningPasswordFile,$java,$javac,$jar,$androidJar,
        "$tools\d8.bat","$tools\zipalign.exe","$tools\lib\apksigner.jar")){
    if(-not(Test-Path -LiteralPath $path)){throw "Missing build input: $path"}
}
$release=Get-Content -LiteralPath (Join-Path $root 'provenance\release-v0.67.json') -Raw -Encoding utf8 | ConvertFrom-Json
$baseHash=(Get-FileHash -LiteralPath $BaseApk -Algorithm SHA256).Hash.ToLowerInvariant()
if($baseHash -ne $release.apk_sha256){throw 'Base APK differs from the recorded v0.67 release. Obtain the matching release asset.'}
if(Test-Path -LiteralPath $OutputApk){throw "Output already exists: $OutputApk"}
$outputPath=[IO.Path]::GetFullPath($OutputApk)
New-Item -ItemType Directory -Path (Split-Path $outputPath -Parent) -Force | Out-Null
$taskTemp=[IO.Path]::GetFullPath($env:TEMP)
$work=Join-Path $taskTemp ('protore-launcher-build-'+[guid]::NewGuid().ToString('N'))
$oldJavaHome=$env:JAVA_HOME
New-Item -ItemType Directory -Path $work | Out-Null
try {
    $classes=Join-Path $work 'classes';$dex=Join-Path $work 'dex'
    New-Item -ItemType Directory -Path $classes,$dex | Out-Null
    $sources=@(Get-ChildItem -LiteralPath (Join-Path $root 'third_party\SDL2\android-java\org\libsdl\app') -File -Filter '*.java' | ForEach-Object FullName)+
        @(Get-ChildItem -LiteralPath (Join-Path $root 'android\java') -File -Recurse -Filter '*.java' | Where-Object { $_.FullName -notmatch '[\\/]bin[\\/]mt[\\/]' } | ForEach-Object FullName)
    & $javac --release 11 -nowarn -encoding UTF-8 -cp $androidJar -d $classes @sources
    if($LASTEXITCODE -ne 0){throw 'Production Java compilation failed.'}
    $classJar=Join-Path $work 'classes.jar'
    & $jar --create --file $classJar -C $classes .
    if($LASTEXITCODE -ne 0){throw 'Production class packaging failed.'}
    $env:JAVA_HOME=$JavaHome
    & "$tools\d8.bat" --release --min-api 26 --lib $androidJar --output $dex $classJar
    if($LASTEXITCODE -ne 0){throw 'D8 failed.'}
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $unsigned=Join-Path $work 'unsigned.apk';$aligned=Join-Path $work 'aligned.apk';$signed=Join-Path $work 'signed.apk'
    $baseArchive=[IO.Compression.ZipFile]::OpenRead([IO.Path]::GetFullPath($BaseApk))
    $output=[IO.Compression.ZipFile]::Open($unsigned,[IO.Compression.ZipArchiveMode]::Create)
    try {
        foreach($entry in $baseArchive.Entries){
            if($entry.FullName -match '^META-INF/(?:MANIFEST\.MF|[^/]+\.(?:SF|RSA|DSA|EC))$'){continue}
            $compression=if($entry.FullName -eq 'resources.arsc'){[IO.Compression.CompressionLevel]::NoCompression}else{[IO.Compression.CompressionLevel]::Optimal}
            $target=$output.CreateEntry($entry.FullName,$compression);$target.LastWriteTime=$entry.LastWriteTime
            $dest=$target.Open();$src=$entry.Open()
            try {
                if($entry.FullName -eq 'classes.dex'){
                    $bytes=[IO.File]::ReadAllBytes((Join-Path $dex 'classes.dex'));$dest.Write($bytes,0,$bytes.Length)
                } else {$src.CopyTo($dest)}
            } finally {$dest.Dispose();$src.Dispose()}
        }
    } finally {$output.Dispose();$baseArchive.Dispose()}
    & "$tools\zipalign.exe" -P 16 -f 4 $unsigned $aligned
    if($LASTEXITCODE -ne 0){throw 'APK alignment failed.'}
    & $java -jar "$tools\lib\apksigner.jar" sign --ks $KeystorePath --ks-key-alias $SigningKeyAlias `
        --ks-pass "file:$SigningPasswordFile" `
        --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true --v4-signing-enabled false --out $signed $aligned
    if($LASTEXITCODE -ne 0){throw 'APK signing failed.'}
    & $java -jar "$tools\lib\apksigner.jar" verify --verbose --print-certs $signed
    if($LASTEXITCODE -ne 0){throw 'APK signature verification failed.'}
    & "$tools\zipalign.exe" -c -P 16 4 $signed
    if($LASTEXITCODE -ne 0){throw 'Signed APK alignment check failed.'}
    $reportPath=$outputPath+'.build.json'
    & $PythonExecutable -X utf8 (Join-Path $PSScriptRoot 'verify_apk_install_layout.py') $signed --baseline $BaseApk --allow-changed classes.dex --report $reportPath
    if($LASTEXITCODE -ne 0){throw 'Payload preservation check failed.'}
    Copy-Item -LiteralPath $signed -Destination $outputPath
    $report=Get-Content -LiteralPath $reportPath -Raw -Encoding utf8 | ConvertFrom-Json
    $report.apk=$outputPath
    $report | ConvertTo-Json -Depth 10 | Set-Content -LiteralPath $reportPath -Encoding utf8
    Write-Output "Built: $outputPath"
    Write-Output ('SHA256: '+(Get-FileHash -LiteralPath $outputPath -Algorithm SHA256).Hash.ToLowerInvariant())
} finally {
    $env:JAVA_HOME=$oldJavaHome
    $resolved=[IO.Path]::GetFullPath($work)
    if($resolved.StartsWith([IO.Path]::GetFullPath((Join-Path $taskTemp 'protore-launcher-build-')),[StringComparison]::OrdinalIgnoreCase)){
        Remove-Item -LiteralPath $resolved -Recurse -Force
    }
}
