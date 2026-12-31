import settingsGradle from '../../settings.gradle.kts?raw';
import rootBuildGradle from '../../build.gradle.kts?raw';
import gradleProperties from '../../gradle.properties?raw';
import appBuildGradle from '../../app/build.gradle.kts?raw';
import proguardRules from '../../app/proguard-rules.pro?raw';
import manifestXml from '../../app/src/main/AndroidManifest.xml?raw';
import themesXml from '../../app/src/main/res/values/themes.xml?raw';
import stringsXml from '../../app/src/main/res/values/strings.xml?raw';
import filePathsXml from '../../app/src/main/res/xml/file_paths.xml?raw';
import bearRoomAppKt from '../../app/src/main/java/id/web/bearroom/pro/BearRoomApp.kt?raw';
import mainActivityKt from '../../app/src/main/java/id/web/bearroom/pro/MainActivity.kt?raw';
import editStateKt from '../../app/src/main/java/id/web/bearroom/pro/data/EditState.kt?raw';
import aiKeyVaultKt from '../../app/src/main/java/id/web/bearroom/pro/data/AiKeyVault.kt?raw';
import draftStoreKt from '../../app/src/main/java/id/web/bearroom/pro/data/WorkspaceDraftStore.kt?raw';
import presetRepoKt from '../../app/src/main/java/id/web/bearroom/pro/data/PresetRepository.kt?raw';
import shadersKt from '../../app/src/main/java/id/web/bearroom/pro/engine/Shaders.kt?raw';
import glRendererKt from '../../app/src/main/java/id/web/bearroom/pro/engine/GlPhotoRenderer.kt?raw';
import toneCurveMathKt from '../../app/src/main/java/id/web/bearroom/pro/engine/ToneCurveMath.kt?raw';
import cubeLutParserKt from '../../app/src/main/java/id/web/bearroom/pro/engine/CubeLutParser.kt?raw';
import xmpPresetParserKt from '../../app/src/main/java/id/web/bearroom/pro/engine/XmpPresetParser.kt?raw';
import objectSegmenterKt from '../../app/src/main/java/id/web/bearroom/pro/engine/ObjectSegmenter.kt?raw';
import cloudAiClientKt from '../../app/src/main/java/id/web/bearroom/pro/engine/CloudAiClient.kt?raw';
import onnxInpainterKt from '../../app/src/main/java/id/web/bearroom/pro/engine/OnnxInpainter.kt?raw';
import teleaInpainterKt from '../../app/src/main/java/id/web/bearroom/pro/engine/TeleaInpainter.kt?raw';
import exifHelperKt from '../../app/src/main/java/id/web/bearroom/pro/engine/ExifHelper.kt?raw';
import watermarkRendererKt from '../../app/src/main/java/id/web/bearroom/pro/engine/WatermarkRenderer.kt?raw';
import cullingAnalyzerKt from '../../app/src/main/java/id/web/bearroom/pro/engine/CullingAnalyzer.kt?raw';
import crashRecoveryKt from '../../app/src/main/java/id/web/bearroom/pro/engine/CrashRecoveryHandler.kt?raw';
import batchExportKt from '../../app/src/main/java/id/web/bearroom/pro/engine/BatchExportManager.kt?raw';
import batchExportServiceKt from '../../app/src/main/java/id/web/bearroom/pro/engine/BatchExportService.kt?raw';
import themeKt from '../../app/src/main/java/id/web/bearroom/pro/ui/theme/BearRoomTheme.kt?raw';
import viewModelKt from '../../app/src/main/java/id/web/bearroom/pro/ui/EditorViewModel.kt?raw';
import workspaceScreenKt from '../../app/src/main/java/id/web/bearroom/pro/ui/WorkspaceScreen.kt?raw';
import editorScreenKt from '../../app/src/main/java/id/web/bearroom/pro/ui/EditorScreen.kt?raw';
import precisionSliderKt from '../../app/src/main/java/id/web/bearroom/pro/ui/components/PrecisionSlider.kt?raw';
import toneCurveKt from '../../app/src/main/java/id/web/bearroom/pro/ui/components/ToneCurveView.kt?raw';
import colorWheelKt from '../../app/src/main/java/id/web/bearroom/pro/ui/components/ColorWheelView.kt?raw';
import histogramKt from '../../app/src/main/java/id/web/bearroom/pro/ui/components/HistogramView.kt?raw';
import syncDialogKt from '../../app/src/main/java/id/web/bearroom/pro/ui/components/SyncDialog.kt?raw';
import exportSheetKt from '../../app/src/main/java/id/web/bearroom/pro/ui/components/ExportSheet.kt?raw';
import settingsDialogKt from '../../app/src/main/java/id/web/bearroom/pro/ui/components/SettingsDialog.kt?raw';
import readmeBuild from '../../README_BUILD_APK.md?raw';

export interface ProjectSourceFile {
  path: string;
  group: 'Gradle & Konfigurasi' | 'Manifest & Res' | 'Engine GPU & AI' | 'Data & Model' | 'UI Jetpack Compose' | 'Dokumentasi';
  language: string;
  content: string;
}

export const ANDROID_PROJECT_FILES: ProjectSourceFile[] = [
  { path: 'settings.gradle.kts', group: 'Gradle & Konfigurasi', language: 'kotlin', content: settingsGradle },
  { path: 'build.gradle.kts', group: 'Gradle & Konfigurasi', language: 'kotlin', content: rootBuildGradle },
  { path: 'gradle.properties', group: 'Gradle & Konfigurasi', language: 'properties', content: gradleProperties },
  { path: 'app/build.gradle.kts', group: 'Gradle & Konfigurasi', language: 'kotlin', content: appBuildGradle },
  { path: 'app/proguard-rules.pro', group: 'Gradle & Konfigurasi', language: 'proguard', content: proguardRules },
  { path: 'app/src/main/AndroidManifest.xml', group: 'Manifest & Res', language: 'xml', content: manifestXml },
  { path: 'app/src/main/res/values/themes.xml', group: 'Manifest & Res', language: 'xml', content: themesXml },
  { path: 'app/src/main/res/values/strings.xml', group: 'Manifest & Res', language: 'xml', content: stringsXml },
  { path: 'app/src/main/res/xml/file_paths.xml', group: 'Manifest & Res', language: 'xml', content: filePathsXml },
  { path: 'app/src/main/java/id/web/bearroom/pro/data/EditState.kt', group: 'Data & Model', language: 'kotlin', content: editStateKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/data/AiKeyVault.kt', group: 'Data & Model', language: 'kotlin', content: aiKeyVaultKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/data/WorkspaceDraftStore.kt', group: 'Data & Model', language: 'kotlin', content: draftStoreKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/data/PresetRepository.kt', group: 'Data & Model', language: 'kotlin', content: presetRepoKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/engine/Shaders.kt', group: 'Engine GPU & AI', language: 'kotlin', content: shadersKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/engine/GlPhotoRenderer.kt', group: 'Engine GPU & AI', language: 'kotlin', content: glRendererKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/engine/ToneCurveMath.kt', group: 'Engine GPU & AI', language: 'kotlin', content: toneCurveMathKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/engine/CubeLutParser.kt', group: 'Engine GPU & AI', language: 'kotlin', content: cubeLutParserKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/engine/XmpPresetParser.kt', group: 'Engine GPU & AI', language: 'kotlin', content: xmpPresetParserKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/engine/ObjectSegmenter.kt', group: 'Engine GPU & AI', language: 'kotlin', content: objectSegmenterKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/engine/CloudAiClient.kt', group: 'Engine GPU & AI', language: 'kotlin', content: cloudAiClientKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/engine/OnnxInpainter.kt', group: 'Engine GPU & AI', language: 'kotlin', content: onnxInpainterKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/engine/TeleaInpainter.kt', group: 'Engine GPU & AI', language: 'kotlin', content: teleaInpainterKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/engine/ExifHelper.kt', group: 'Engine GPU & AI', language: 'kotlin', content: exifHelperKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/engine/WatermarkRenderer.kt', group: 'Engine GPU & AI', language: 'kotlin', content: watermarkRendererKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/engine/CullingAnalyzer.kt', group: 'Engine GPU & AI', language: 'kotlin', content: cullingAnalyzerKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/engine/CrashRecoveryHandler.kt', group: 'Engine GPU & AI', language: 'kotlin', content: crashRecoveryKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/engine/BatchExportManager.kt', group: 'Engine GPU & AI', language: 'kotlin', content: batchExportKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/engine/BatchExportService.kt', group: 'Engine GPU & AI', language: 'kotlin', content: batchExportServiceKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/BearRoomApp.kt', group: 'UI Jetpack Compose', language: 'kotlin', content: bearRoomAppKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/MainActivity.kt', group: 'UI Jetpack Compose', language: 'kotlin', content: mainActivityKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/ui/theme/BearRoomTheme.kt', group: 'UI Jetpack Compose', language: 'kotlin', content: themeKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/ui/EditorViewModel.kt', group: 'UI Jetpack Compose', language: 'kotlin', content: viewModelKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/ui/WorkspaceScreen.kt', group: 'UI Jetpack Compose', language: 'kotlin', content: workspaceScreenKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/ui/EditorScreen.kt', group: 'UI Jetpack Compose', language: 'kotlin', content: editorScreenKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/ui/components/PrecisionSlider.kt', group: 'UI Jetpack Compose', language: 'kotlin', content: precisionSliderKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/ui/components/ToneCurveView.kt', group: 'UI Jetpack Compose', language: 'kotlin', content: toneCurveKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/ui/components/ColorWheelView.kt', group: 'UI Jetpack Compose', language: 'kotlin', content: colorWheelKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/ui/components/HistogramView.kt', group: 'UI Jetpack Compose', language: 'kotlin', content: histogramKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/ui/components/SyncDialog.kt', group: 'UI Jetpack Compose', language: 'kotlin', content: syncDialogKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/ui/components/ExportSheet.kt', group: 'UI Jetpack Compose', language: 'kotlin', content: exportSheetKt },
  { path: 'app/src/main/java/id/web/bearroom/pro/ui/components/SettingsDialog.kt', group: 'UI Jetpack Compose', language: 'kotlin', content: settingsDialogKt },
  { path: 'README_BUILD_APK.md', group: 'Dokumentasi', language: 'markdown', content: readmeBuild },
];
