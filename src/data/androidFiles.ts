import settingsGradle from '../../adwan-connect-android/settings.gradle.kts?raw';
import rootBuildGradle from '../../adwan-connect-android/build.gradle.kts?raw';
import gradleProperties from '../../adwan-connect-android/gradle.properties?raw';
import libsVersionsToml from '../../adwan-connect-android/gradle/libs.versions.toml?raw';
import appBuildGradle from '../../adwan-connect-android/app/build.gradle.kts?raw';
import proguardRules from '../../adwan-connect-android/app/proguard-rules.pro?raw';
import signingGuide from '../../adwan-connect-android/SIGNING_AND_RELEASE.md?raw';
import gitIgnoreFile from '../../adwan-connect-android/.gitignore?raw';
import githubWorkflowApk from '../../adwan-connect-android/.github/workflows/build-apk.yml?raw';

import androidManifest from '../../adwan-connect-android/app/src/main/AndroidManifest.xml?raw';
import filePathsXml from '../../adwan-connect-android/app/src/main/res/xml/file_paths.xml?raw';
import localesConfigXml from '../../adwan-connect-android/app/src/main/res/xml/locales_config.xml?raw';
import networkSecurityXml from '../../adwan-connect-android/app/src/main/res/xml/network_security_config.xml?raw';
import dataExtractionXml from '../../adwan-connect-android/app/src/main/res/xml/data_extraction_rules.xml?raw';
import themesXml from '../../adwan-connect-android/app/src/main/res/values/themes.xml?raw';
import stringsEn from '../../adwan-connect-android/app/src/main/res/values/strings.xml?raw';
import stringsAr from '../../adwan-connect-android/app/src/main/res/values-ar/strings.xml?raw';
import stringsTr from '../../adwan-connect-android/app/src/main/res/values-tr/strings.xml?raw';

import appClass from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/AdwanConnectApp.kt?raw';
import mainActivity from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/MainActivity.kt?raw';
import appModule from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/di/AppModule.kt?raw';
import domainModels from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/domain/model/Models.kt?raw';
import domainRepos from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/domain/repository/Repositories.kt?raw';

import securityKeyManager from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/data/local/SecurityKeyManager.kt?raw';
import entitiesKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/data/local/Entities.kt?raw';
import daosKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/data/local/Daos.kt?raw';
import databaseKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/data/local/AdwanDatabase.kt?raw';
import contactRepoImpl from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/data/repository/ContactRepositoryImpl.kt?raw';

import lanDiscovery from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/data/network/LanDiscoveryEngine.kt?raw';
import localSignaling from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/data/network/LocalSignalingServer.kt?raw';
import webRtcManager from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/core/webrtc/AdwanWebRtcManager.kt?raw';
import qrCodec from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/core/qr/QrCodecManager.kt?raw';
import appUpdater from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/core/updater/AppUpdateManager.kt?raw';

import callFgs from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/service/CallForegroundService.kt?raw';
import incomingActivity from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/service/IncomingCallActivity.kt?raw';
import signalingService from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/service/LocalSignalingService.kt?raw';

import composeTheme from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/ui/theme/Theme.kt?raw';
import mainViewModel from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/ui/viewmodel/MainViewModel.kt?raw';
import onboardingScreen from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/ui/screens/OnboardingProfileScreen.kt?raw';
import homeScreen from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/ui/screens/HomeScreen.kt?raw';
import videoCallScreen from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/ui/screens/VideoCallScreen.kt?raw';
import chatScreen from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/ui/screens/ChatScreen.kt?raw';
import settingsScreen from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/ui/screens/SettingsScreen.kt?raw';
import qrScannerScreen from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/ui/screens/QrScannerScreen.kt?raw';

export type FileLayer =
  | 'Gradle & Release'
  | 'Manifest & XML'
  | 'Resources (AR/TR/EN)'
  | 'Domain & DI'
  | 'Data & LAN/Signaling'
  | 'WebRTC & Core'
  | 'Services'
  | 'Compose UI';

export interface AndroidProjectFile {
  path: string;
  name: string;
  layer: FileLayer;
  language: string;
  summary: string;
  content: string;
}

export const ANDROID_PROJECT_FILES: AndroidProjectFile[] = [
  {
    path: 'settings.gradle.kts',
    name: 'settings.gradle.kts',
    layer: 'Gradle & Release',
    language: 'kotlin',
    summary: 'Root Gradle repositories and :app module registration',
    content: settingsGradle,
  },
  {
    path: 'build.gradle.kts',
    name: 'build.gradle.kts',
    layer: 'Gradle & Release',
    language: 'kotlin',
    summary: 'Project-level plugins (AGP, Kotlin, Compose, Hilt, KSP)',
    content: rootBuildGradle,
  },
  {
    path: 'gradle.properties',
    name: 'gradle.properties',
    layer: 'Gradle & Release',
    language: 'properties',
    summary: 'JVM heap, parallel builds, non-transitive R class',
    content: gradleProperties,
  },
  {
    path: 'gradle/libs.versions.toml',
    name: 'libs.versions.toml',
    layer: 'Gradle & Release',
    language: 'toml',
    summary: 'Version Catalog for WebRTC, Room+SQLCipher, Ktor, MLKit, Compose',
    content: libsVersionsToml,
  },
  {
    path: 'app/build.gradle.kts',
    name: 'app/build.gradle.kts',
    layer: 'Gradle & Release',
    language: 'kotlin',
    summary: 'targetSdk 35, V2/V3/V4 release signing, R8 shrinking & dependencies',
    content: appBuildGradle,
  },
  {
    path: 'app/proguard-rules.pro',
    name: 'proguard-rules.pro',
    layer: 'Gradle & Release',
    language: 'proguard',
    summary: 'R8 keep rules for WebRTC JNI, SQLCipher, Room, Ktor, and Serialization',
    content: proguardRules,
  },
  {
    path: 'SIGNING_AND_RELEASE.md',
    name: 'SIGNING_AND_RELEASE.md',
    layer: 'Gradle & Release',
    language: 'markdown',
    summary: 'Keytool RSA-4096 generation, apksigner verify, Play Protect checklist',
    content: signingGuide,
  },
  {
    path: '.gitignore',
    name: '.gitignore',
    layer: 'Gradle & Release',
    language: 'text',
    summary: 'Excludes keystore.properties, *.jks, .gradle, and build outputs',
    content: gitIgnoreFile,
  },
  {
    path: '.github/workflows/build-apk.yml',
    name: 'build-apk.yml',
    layer: 'Gradle & Release',
    language: 'yaml',
    summary: 'GitHub Actions CI workflow that builds and uploads AdwanConnect-Debug-APK',
    content: githubWorkflowApk,
  },
  {
    path: 'app/src/main/AndroidManifest.xml',
    name: 'AndroidManifest.xml',
    layer: 'Manifest & XML',
    language: 'xml',
    summary: 'targetSdk 35 permissions, ForegroundServices, FullScreenIntent, FileProvider',
    content: androidManifest,
  },
  {
    path: 'app/src/main/res/xml/file_paths.xml',
    name: 'file_paths.xml',
    layer: 'Manifest & XML',
    language: 'xml',
    summary: 'Scoped FileProvider paths for received P2P files and APK updates',
    content: filePathsXml,
  },
  {
    path: 'app/src/main/res/xml/locales_config.xml',
    name: 'locales_config.xml',
    layer: 'Manifest & XML',
    language: 'xml',
    summary: 'Android 13+ per-app language manifest (en, ar, tr)',
    content: localesConfigXml,
  },
  {
    path: 'app/src/main/res/xml/network_security_config.xml',
    name: 'network_security_config.xml',
    layer: 'Manifest & XML',
    language: 'xml',
    summary: 'Enforces HTTPS/WSS externally while allowing private LAN signaling',
    content: networkSecurityXml,
  },
  {
    path: 'app/src/main/res/xml/data_extraction_rules.xml',
    name: 'data_extraction_rules.xml',
    layer: 'Manifest & XML',
    language: 'xml',
    summary: 'Excludes encrypted Room DB and Keystore prefs from cloud backups',
    content: dataExtractionXml,
  },
  {
    path: 'app/src/main/res/values/themes.xml',
    name: 'themes.xml',
    layer: 'Resources (AR/TR/EN)',
    language: 'xml',
    summary: 'AppCompat DayNight base theme for edge-to-edge rendering',
    content: themesXml,
  },
  {
    path: 'app/src/main/res/values/strings.xml',
    name: 'values/strings.xml (EN)',
    layer: 'Resources (AR/TR/EN)',
    language: 'xml',
    summary: 'English localization strings',
    content: stringsEn,
  },
  {
    path: 'app/src/main/res/values-ar/strings.xml',
    name: 'values-ar/strings.xml (AR)',
    layer: 'Resources (AR/TR/EN)',
    language: 'xml',
    summary: 'Arabic RTL localization strings',
    content: stringsAr,
  },
  {
    path: 'app/src/main/res/values-tr/strings.xml',
    name: 'values-tr/strings.xml (TR)',
    layer: 'Resources (AR/TR/EN)',
    language: 'xml',
    summary: 'Turkish LTR localization strings',
    content: stringsTr,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/domain/model/Models.kt',
    name: 'Models.kt',
    layer: 'Domain & DI',
    language: 'kotlin',
    summary: 'Domain models: LocalPeer, Contact, SignalingEnvelope, CallQualityStats, QR & Update',
    content: domainModels,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/domain/repository/Repositories.kt',
    name: 'Repositories.kt',
    layer: 'Domain & DI',
    language: 'kotlin',
    summary: 'Clean Architecture repository contracts',
    content: domainRepos,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/di/AppModule.kt',
    name: 'AppModule.kt',
    layer: 'Domain & DI',
    language: 'kotlin',
    summary: 'Hilt DI bindings for SQLCipher Room, OkHttp, Discovery & Signaling',
    content: appModule,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/data/local/SecurityKeyManager.kt',
    name: 'SecurityKeyManager.kt',
    layer: 'Data & LAN/Signaling',
    language: 'kotlin',
    summary: 'AndroidKeyStore ECDSA identity fingerprint & 256-bit SQLCipher passphrase',
    content: securityKeyManager,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/data/local/Entities.kt',
    name: 'Entities.kt',
    layer: 'Data & LAN/Signaling',
    language: 'kotlin',
    summary: 'Room entities for Contacts, CallHistory, and ChatMessages',
    content: entitiesKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/data/local/Daos.kt',
    name: 'Daos.kt',
    layer: 'Data & LAN/Signaling',
    language: 'kotlin',
    summary: 'Room DAOs with automatic UUID-based IP synchronization',
    content: daosKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/data/local/AdwanDatabase.kt',
    name: 'AdwanDatabase.kt',
    layer: 'Data & LAN/Signaling',
    language: 'kotlin',
    summary: 'Encrypted RoomDatabase powered by SQLCipher SupportOpenHelperFactory',
    content: databaseKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/data/repository/ContactRepositoryImpl.kt',
    name: 'ContactRepositoryImpl.kt',
    layer: 'Data & LAN/Signaling',
    language: 'kotlin',
    summary: 'Repository mapping encrypted Room flows to domain models',
    content: contactRepoImpl,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/data/network/LanDiscoveryEngine.kt',
    name: 'LanDiscoveryEngine.kt',
    layer: 'Data & LAN/Signaling',
    language: 'kotlin',
    summary: 'Dual NSD/mDNS + UDP Broadcast LAN peer discovery & UUID->IP sync',
    content: lanDiscovery,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/data/network/LocalSignalingServer.kt',
    name: 'LocalSignalingServer.kt',
    layer: 'Data & LAN/Signaling',
    language: 'kotlin',
    summary: 'Embedded Ktor CIO WebSocket signaling server & hybrid WAN fallback',
    content: localSignaling,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/core/webrtc/AdwanWebRtcManager.kt',
    name: 'AdwanWebRtcManager.kt',
    layer: 'WebRTC & Core',
    language: 'kotlin',
    summary: '1080p@30fps Camera2, HW H.264/VP9, AEC/NS/AGC, DataChannel P2P, ScreenShare, Thermal Guard',
    content: webRtcManager,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/core/qr/QrCodecManager.kt',
    name: 'QrCodecManager.kt',
    layer: 'WebRTC & Core',
    language: 'kotlin',
    summary: 'ZXing QR generator & deep-link codec (adwan://connect)',
    content: qrCodec,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/core/updater/AppUpdateManager.kt',
    name: 'AppUpdateManager.kt',
    layer: 'WebRTC & Core',
    language: 'kotlin',
    summary: 'In-app JSON version check, OkHttp APK downloader, FileProvider installer',
    content: appUpdater,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/service/CallForegroundService.kt',
    name: 'CallForegroundService.kt',
    layer: 'Services',
    language: 'kotlin',
    summary: 'API 35 ForegroundService (camera|microphone|connectedDevice|mediaProjection) & FullScreenIntent',
    content: callFgs,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/service/IncomingCallActivity.kt',
    name: 'IncomingCallActivity.kt',
    layer: 'Services',
    language: 'kotlin',
    summary: 'Lockscreen incoming call UI with ringtone and screen wake',
    content: incomingActivity,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/service/LocalSignalingService.kt',
    name: 'LocalSignalingService.kt',
    layer: 'Services',
    language: 'kotlin',
    summary: 'Persistent LAN discovery & incoming RING_WAKEUP listener service',
    content: signalingService,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/AdwanConnectApp.kt',
    name: 'AdwanConnectApp.kt',
    layer: 'Compose UI',
    language: 'kotlin',
    summary: 'HiltApplication initializing call notification channels',
    content: appClass,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/MainActivity.kt',
    name: 'MainActivity.kt',
    layer: 'Compose UI',
    language: 'kotlin',
    summary: 'Single-activity Compose host with SAF picker & MediaProjection launcher',
    content: mainActivity,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/ui/theme/Theme.kt',
    name: 'Theme.kt',
    layer: 'Compose UI',
    language: 'kotlin',
    summary: 'Material 3 Navy & Turquoise Dark/Light color schemes and typography',
    content: composeTheme,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/ui/viewmodel/MainViewModel.kt',
    name: 'MainViewModel.kt',
    layer: 'Compose UI',
    language: 'kotlin',
    summary: 'StateFlow ViewModel orchestrating calls, discovery, chat, QR, and updates',
    content: mainViewModel,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/ui/screens/OnboardingProfileScreen.kt',
    name: 'OnboardingProfileScreen.kt',
    layer: 'Compose UI',
    language: 'kotlin',
    summary: 'Device profile, local IP, UUID, DTLS fingerprint, and QR badge',
    content: onboardingScreen,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/ui/screens/HomeScreen.kt',
    name: 'HomeScreen.kt',
    layer: 'Compose UI',
    language: 'kotlin',
    summary: '3-tab home screen (LAN Devices, Contacts, History) + QR Scan FAB',
    content: homeScreen,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/ui/screens/VideoCallScreen.kt',
    name: 'VideoCallScreen.kt',
    layer: 'Compose UI',
    language: 'kotlin',
    summary: '1080p SurfaceViewRenderer, PiP, floating controls, ScreenShare, Side Chat',
    content: videoCallScreen,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/ui/screens/ChatScreen.kt',
    name: 'ChatScreen.kt',
    layer: 'Compose UI',
    language: 'kotlin',
    summary: 'P2P DataChannel chat and SAF file transfer progress UI',
    content: chatScreen,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/ui/screens/SettingsScreen.kt',
    name: 'SettingsScreen.kt',
    layer: 'Compose UI',
    language: 'kotlin',
    summary: 'Instant AR/TR/EN switcher, 1080p/720p preset, Thermal Guard & Updater dialog',
    content: settingsScreen,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/ui/screens/QrScannerScreen.kt',
    name: 'QrScannerScreen.kt',
    layer: 'Compose UI',
    language: 'kotlin',
    summary: 'CameraX + MLKit BarcodeScanner for instant encrypted QR pairing',
    content: qrScannerScreen,
  },
];
