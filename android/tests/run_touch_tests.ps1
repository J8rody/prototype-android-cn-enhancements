[CmdletBinding()]
param(
    [string]$OutputDirectory = (Join-Path $env:TEMP ('protore-touch-tests-' + [guid]::NewGuid().ToString('N'))),
    [string]$JavaHome = $env:JAVA_HOME,
    [string]$AndroidJar = (Join-Path $env:LOCALAPPDATA 'Android\Sdk\platforms\android-36.1\android.jar')
)
$ErrorActionPreference = 'Stop'
$android = Split-Path $PSScriptRoot -Parent
$repository = Split-Path $android -Parent
$sdlJava = Join-Path $repository 'third_party/SDL2/android-java/org/libsdl/app'
New-Item -ItemType Directory -Path "$OutputDirectory\production", "$OutputDirectory\stubs" -Force | Out-Null
$sources = @(Get-ChildItem -LiteralPath "$android\java" -Recurse -File -Filter '*.java' | ForEach-Object FullName) +
    @(Get-ChildItem -LiteralPath $sdlJava -File -Filter '*.java' | ForEach-Object FullName)
& "$JavaHome\bin\javac.exe" --release 11 -nowarn -encoding UTF-8 -cp $AndroidJar -d "$OutputDirectory\production" @sources "$PSScriptRoot\com\protore\game\TouchCameraRouterTest.java"
if ($LASTEXITCODE -ne 0) { throw 'Production Java compilation failed.' }
$stubs = @(Get-ChildItem -LiteralPath "$PSScriptRoot\jvm-stubs" -Recurse -File -Filter '*.java' | ForEach-Object FullName)
$inputTests = @(Get-ChildItem -LiteralPath "$PSScriptRoot\com\protore\game" -File -Filter 'TouchControls*Test.java' | Where-Object Name -ne 'TouchControlsGearAndNamesTest.java' | ForEach-Object FullName) +
    @("$PSScriptRoot\com\protore\game\TouchKeyCatalogTest.java",
      "$PSScriptRoot\com\protore\game\TouchKeySequenceRunnerTest.java",
      "$PSScriptRoot\com\protore\game\SettingsTestDriver.java",
      "$PSScriptRoot\com\protore\game\LauncherArchiveTest.java",
      "$PSScriptRoot\com\protore\game\LauncherRadarTaskTest.java",
      "$PSScriptRoot\com\protore\game\MultiArchiveImportTest.java",
      "$PSScriptRoot\com\protore\game\GraphicsStartupRecoveryTest.java")
& "$JavaHome\bin\javac.exe" --release 11 -nowarn -encoding UTF-8 -cp "$OutputDirectory\production;$AndroidJar" -d "$OutputDirectory\stubs" @stubs @inputTests
if ($LASTEXITCODE -ne 0) { throw 'Input test compilation failed.' }
foreach ($test in @('TouchControlsStartupLogoTest', 'TouchControlsMenuScrollTest', 'TouchControlsGrabPromptTest', 'TouchCameraRouterTest', 'TouchControlsCameraRestoreTest', 'TouchControlsInputTest', 'TouchControlsHudStyleTest', 'TouchControlsButtonAnimationTest', 'TouchControlsBatch2Test', 'TouchControlsAutoModeTest', 'TouchControlsSystemBackTest', 'TouchControlsIdleHideTest', 'TouchControlsIdleTimerTest', 'TouchControlsAdaptiveSettingsTest', 'TouchControlsDualSettingsTest', 'TouchControlsCompactEditorTest', 'TouchControlsPanelSnapshotTest', 'TouchControlsAudioBufferTest', 'TouchControlsSprintHapticsTest', 'TouchControlsSprintHapticsCompatibilityTest', 'TouchControlsGammaConfigTest', 'TouchKeyCatalogTest', 'TouchKeySequenceRunnerTest', 'TouchControlsCustomButtonsTest', 'LauncherArchiveTest', 'TouchControlsCheatsTest', 'TouchControlsCheatRuntimeTest', 'TouchControlsBlueTest', 'TouchControlsSplitSpeedsTest', 'TouchControlsRadarConfigTest', 'LauncherRadarTaskTest', 'MultiArchiveImportTest', 'GraphicsStartupRecoveryTest')) {
    $result = & "$JavaHome\bin\java.exe" "-Dprotore.settingsSnapshots=$OutputDirectory\canvas-snapshots" -cp "$OutputDirectory\stubs;$OutputDirectory\production;$AndroidJar" "com.protore.game.$test" 2>&1
    $code = $LASTEXITCODE
    $result | Set-Content -LiteralPath "$OutputDirectory\$test.txt" -Encoding utf8
    $result
    if ($code -ne 0) { throw "Failed: $test" }
}

# Keep the text-dialog boundary separate from the general Android recording stubs.
New-Item -ItemType Directory -Path "$OutputDirectory/rename-stubs" -Force | Out-Null
$renameStubs = @(Get-ChildItem -LiteralPath "$PSScriptRoot/rename-stubs" -Recurse -File -Filter '*.java' | ForEach-Object FullName)
& "$JavaHome/bin/javac.exe" --release 11 -nowarn -encoding UTF-8 -cp "$OutputDirectory/stubs;$OutputDirectory/production;$AndroidJar" -d "$OutputDirectory/rename-stubs" @renameStubs "$PSScriptRoot/com/protore/game/TouchControlsGearAndNamesTest.java"
if ($LASTEXITCODE -ne 0) { throw 'Gear/name test compilation failed.' }
$result = & "$JavaHome/bin/java.exe" -cp "$OutputDirectory/rename-stubs;$OutputDirectory/stubs;$OutputDirectory/production;$AndroidJar" com.protore.game.TouchControlsGearAndNamesTest 2>&1
$code = $LASTEXITCODE
$result | Set-Content -LiteralPath "$OutputDirectory/TouchControlsGearAndNamesTest.txt" -Encoding utf8
$result
if ($code -ne 0) { throw 'Failed: TouchControlsGearAndNamesTest' }


