import settingsGradle from '../../adwan-connect-android/settings.gradle.kts?raw';
import rootBuildGradle from '../../adwan-connect-android/build.gradle.kts?raw';
import gradleProperties from '../../adwan-connect-android/gradle.properties?raw';
import libsVersionsToml from '../../adwan-connect-android/gradle/libs.versions.toml?raw';
import appBuildGradle from '../../adwan-connect-android/app/build.gradle.kts?raw';
import proguardRules from '../../adwan-connect-android/app/proguard-rules.pro?raw';
import gitignoreFile from '../../adwan-connect-android/.gitignore?raw';
import githubWorkflow from '../../adwan-connect-android/.github/workflows/build-apk.yml?raw';
import signingGuide from '../../adwan-connect-android/SIGNING_AND_RELEASE.md?raw';
import updateJsonManifest from '../../adwan-connect-android/update.json?raw';

import androidManifest from '../../adwan-connect-android/app/src/main/AndroidManifest.xml?raw';
import filePathsXml from '../../adwan-connect-android/app/src/main/res/xml/file_paths.xml?raw';
import localesConfigXml from '../../adwan-connect-android/app/src/main/res/xml/locales_config.xml?raw';
import networkSecurityXml from '../../adwan-connect-android/app/src/main/res/xml/network_security_config.xml?raw';
import dataExtractionXml from '../../adwan-connect-android/app/src/main/res/xml/data_extraction_rules.xml?raw';
import colorsXml from '../../adwan-connect-android/app/src/main/res/values/colors.xml?raw';
import themesXml from '../../adwan-connect-android/app/src/main/res/values/themes.xml?raw';
import stringsEnXml from '../../adwan-connect-android/app/src/main/res/values/strings.xml?raw';
import stringsArXml from '../../adwan-connect-android/app/src/main/res/values-ar/strings.xml?raw';
import stringsTrXml from '../../adwan-connect-android/app/src/main/res/values-tr/strings.xml?raw';
import icAdwanForegroundXml from '../../adwan-connect-android/app/src/main/res/drawable/ic_adwan_foreground.xml?raw';
import icLauncherXml from '../../adwan-connect-android/app/src/main/res/mipmap-anydpi/ic_launcher.xml?raw';
import icLauncherRoundXml from '../../adwan-connect-android/app/src/main/res/mipmap-anydpi/ic_launcher_round.xml?raw';

import adwanConnectAppKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/AdwanConnectApp.kt?raw';
import mainActivityKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/MainActivity.kt?raw';
import appModuleKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/di/AppModule.kt?raw';
import modelsKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/domain/model/Models.kt?raw';
import repositoriesKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/domain/repository/Repositories.kt?raw';
import securityKeyManagerKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/data/local/SecurityKeyManager.kt?raw';
import entitiesKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/data/local/Entities.kt?raw';
import daosKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/data/local/Daos.kt?raw';
import adwanDatabaseKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/data/local/AdwanDatabase.kt?raw';
import contactRepositoryImplKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/data/repository/ContactRepositoryImpl.kt?raw';
import lanDiscoveryEngineKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/data/network/LanDiscoveryEngine.kt?raw';
import localSignalingServerKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/data/network/LocalSignalingServer.kt?raw';
import signalCryptoAndRelayKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/core/network/SignalCryptoAndRelay.kt?raw';
import callConnectionManagerKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/core/network/CallConnectionManager.kt?raw';
import adwanAudioManagerKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/core/audio/AdwanAudioManager.kt?raw';
import adwanWebRtcManagerKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/core/webrtc/AdwanWebRtcManager.kt?raw';
import iceCandidateQueueKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/core/webrtc/IceCandidateQueue.kt?raw';
import meteredTurnManagerKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/core/webrtc/MeteredTurnManager.kt?raw';
import qrCodecManagerKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/core/qr/QrCodecManager.kt?raw';
import appUpdateManagerKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/core/updater/AppUpdateManager.kt?raw';
import adwanConnectionServiceKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/service/AdwanConnectionService.kt?raw';
import callForegroundServiceKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/service/CallForegroundService.kt?raw';
import incomingCallActivityKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/service/IncomingCallActivity.kt?raw';
import incomingCallCoordinatorKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/service/IncomingCallCoordinator.kt?raw';
import localSignalingServiceKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/service/LocalSignalingService.kt?raw';
import themeKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/ui/theme/Theme.kt?raw';
import mainViewModelKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/ui/viewmodel/MainViewModel.kt?raw';
import onboardingProfileScreenKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/ui/screens/OnboardingProfileScreen.kt?raw';
import homeScreenKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/ui/screens/HomeScreen.kt?raw';
import videoCallScreenKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/ui/screens/VideoCallScreen.kt?raw';
import chatScreenKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/ui/screens/ChatScreen.kt?raw';
import settingsScreenKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/ui/screens/SettingsScreen.kt?raw';
import networkSettingsScreenKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/ui/screens/NetworkSettingsScreen.kt?raw';
import qrScannerScreenKt from '../../adwan-connect-android/app/src/main/java/com/adwan/connect/ui/screens/QrScannerScreen.kt?raw';
import callLifecycleTestKt from '../../adwan-connect-android/app/src/test/java/com/adwan/connect/CallLifecycleAndCoordinatorTest.kt?raw';
import iceAndAudioTestKt from '../../adwan-connect-android/app/src/test/java/com/adwan/connect/IceServerAndAudioSdpTest.kt?raw';
import updateManifestTestKt from '../../adwan-connect-android/app/src/test/java/com/adwan/connect/UpdateManifestEvaluatorTest.kt?raw';
import hybridInfrastructureTestKt from '../../adwan-connect-android/app/src/test/java/com/adwan/connect/HybridInfrastructureTest.kt?raw';

export type AndroidLayer =
  | 'Build & CI'
  | 'Manifest & Res'
  | 'Domain'
  | 'Data & Security'
  | 'WebRTC & Core'
  | 'Services'
  | 'Compose UI'
  | 'Tests';

export interface AndroidProjectFile {
  path: string;
  name: string;
  layer: AndroidLayer;
  language: 'kotlin' | 'xml' | 'toml' | 'yaml' | 'proguard' | 'markdown' | 'properties' | 'json' | 'javascript';
  summary: string;
  content: string;
}

export const ANDROID_PROJECT_FILES: AndroidProjectFile[] = [
  {
    path: 'settings.gradle.kts',
    name: 'settings.gradle.kts',
    layer: 'Build & CI',
    language: 'kotlin',
    summary: 'Gradle plugin management with Hilt plugin resolution mapping and Maven repositories.',
    content: settingsGradle,
  },
  {
    path: 'build.gradle.kts',
    name: 'build.gradle.kts',
    layer: 'Build & CI',
    language: 'kotlin',
    summary: 'Root project plugin declarations using Gradle version catalog.',
    content: rootBuildGradle,
  },
  {
    path: 'gradle.properties',
    name: 'gradle.properties',
    layer: 'Build & CI',
    language: 'properties',
    summary: 'JVM heap tuning, configuration caching, AndroidX, and non-transitive R class flags.',
    content: gradleProperties,
  },
  {
    path: 'gradle/libs.versions.toml',
    name: 'libs.versions.toml',
    layer: 'Build & CI',
    language: 'toml',
    summary: 'Version catalog pinning AGP 8.7.3, Kotlin 2.0.21, Compose BOM, Stream WebRTC, Ktor 3, and SQLCipher.',
    content: libsVersionsToml,
  },
  {
    path: 'app/build.gradle.kts',
    name: 'app/build.gradle.kts',
    layer: 'Build & CI',
    language: 'kotlin',
    summary: 'Target SDK 35, V1–V4 signing config, R8 shrinking, KSP Room schema args, and dependencies.',
    content: appBuildGradle,
  },
  {
    path: 'app/proguard-rules.pro',
    name: 'proguard-rules.pro',
    layer: 'Build & CI',
    language: 'proguard',
    summary: 'R8 keep rules for WebRTC JNI, SQLCipher natives, Ktor CIO, Kotlinx Serialization, and Hilt.',
    content: proguardRules,
  },
  {
    path: '.gitignore',
    name: '.gitignore',
    layer: 'Build & CI',
    language: 'properties',
    summary: 'Excludes Gradle caches, build outputs, local.properties, and release keystores.',
    content: gitignoreFile,
  },
  {
    path: '.github/workflows/build-apk.yml',
    name: 'build-apk.yml',
    layer: 'Build & CI',
    language: 'yaml',
    summary: 'GitHub Actions workflow installing Android 35 SDK, signing and building Release APK via Gradle 8.10.2, and uploading artifacts.',
    content: githubWorkflow,
  },
  {
    path: 'SIGNING_AND_RELEASE.md',
    name: 'SIGNING_AND_RELEASE.md',
    layer: 'Build & CI',
    language: 'markdown',
    summary: 'Original keystore preservation, GitHub Secrets, STUN/TURN configuration, and in-place OTA pipeline.',
    content: signingGuide,
  },
  {
    path: 'update.json',
    name: 'update.json',
    layer: 'Build & CI',
    language: 'json',
    summary: 'GitHub Releases OTA update manifest with versionCode, SHA-256 checksum, and localized changelogs.',
    content: updateJsonManifest,
  },
  {
    path: 'app/src/main/AndroidManifest.xml',
    name: 'AndroidManifest.xml',
    layer: 'Manifest & Res',
    language: 'xml',
    summary: 'Target 35 permissions, typed foreground services, FullScreenIntent lockscreen ringing, and FileProvider.',
    content: androidManifest,
  },
  {
    path: 'app/src/main/res/xml/file_paths.xml',
    name: 'file_paths.xml',
    layer: 'Manifest & Res',
    language: 'xml',
    summary: 'FileProvider paths for secure in-app APK installation and shared DataChannel downloads.',
    content: filePathsXml,
  },
  {
    path: 'app/src/main/res/xml/locales_config.xml',
    name: 'locales_config.xml',
    layer: 'Manifest & Res',
    language: 'xml',
    summary: 'Android 13+ per-app language declarations for Arabic, Turkish, and English.',
    content: localesConfigXml,
  },
  {
    path: 'app/src/main/res/xml/network_security_config.xml',
    name: 'network_security_config.xml',
    layer: 'Manifest & Res',
    language: 'xml',
    summary: 'Permits local LAN WebSocket signaling traffic without requiring external TLS certificates.',
    content: networkSecurityXml,
  },
  {
    path: 'app/src/main/res/xml/data_extraction_rules.xml',
    name: 'data_extraction_rules.xml',
    layer: 'Manifest & Res',
    language: 'xml',
    summary: 'Disables cloud backup and device transfer for encrypted SQLCipher chats and identity keys.',
    content: dataExtractionXml,
  },
  {
    path: 'app/src/main/res/values/colors.xml',
    name: 'colors.xml',
    layer: 'Manifest & Res',
    language: 'xml',
    summary: 'Adaptive icon background color resource.',
    content: colorsXml,
  },
  {
    path: 'app/src/main/res/values/themes.xml',
    name: 'themes.xml',
    layer: 'Manifest & Res',
    language: 'xml',
    summary: 'AppCompat DayNight NoActionBar base theme supporting edge-to-edge Compose rendering.',
    content: themesXml,
  },
  {
    path: 'app/src/main/res/values/strings.xml',
    name: 'strings.xml (en)',
    layer: 'Manifest & Res',
    language: 'xml',
    summary: 'English UI copy and foreground service notification labels.',
    content: stringsEnXml,
  },
  {
    path: 'app/src/main/res/values-ar/strings.xml',
    name: 'strings.xml (ar)',
    layer: 'Manifest & Res',
    language: 'xml',
    summary: 'Arabic RTL localized strings for all call, LAN, chat, and settings views.',
    content: stringsArXml,
  },
  {
    path: 'app/src/main/res/values-tr/strings.xml',
    name: 'strings.xml (tr)',
    layer: 'Manifest & Res',
    language: 'xml',
    summary: 'Turkish LTR localized strings for runtime language switching.',
    content: stringsTrXml,
  },
  {
    path: 'app/src/main/res/drawable/ic_adwan_foreground.xml',
    name: 'ic_adwan_foreground.xml',
    layer: 'Manifest & Res',
    language: 'xml',
    summary: 'Vector foreground asset for adaptive launcher icon.',
    content: icAdwanForegroundXml,
  },
  {
    path: 'app/src/main/res/mipmap-anydpi/ic_launcher.xml',
    name: 'ic_launcher.xml',
    layer: 'Manifest & Res',
    language: 'xml',
    summary: 'Adaptive launcher icon manifest entry.',
    content: icLauncherXml,
  },
  {
    path: 'app/src/main/res/mipmap-anydpi/ic_launcher_round.xml',
    name: 'ic_launcher_round.xml',
    layer: 'Manifest & Res',
    language: 'xml',
    summary: 'Round adaptive launcher icon manifest entry.',
    content: icLauncherRoundXml,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/domain/model/Models.kt',
    name: 'Models.kt',
    layer: 'Domain',
    language: 'kotlin',
    summary: 'Domain entities: UserProfile, LanPeer, Contact, ChatMessage, CallTelemetry, AppUpdateInfo, SignalingPacket.',
    content: modelsKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/domain/repository/Repositories.kt',
    name: 'Repositories.kt',
    layer: 'Domain',
    language: 'kotlin',
    summary: 'Clean Architecture repository contracts for identity, contacts, encrypted messages, and updates.',
    content: repositoriesKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/data/local/SecurityKeyManager.kt',
    name: 'SecurityKeyManager.kt',
    layer: 'Data & Security',
    language: 'kotlin',
    summary: 'AndroidKeyStore AES-GCM MasterKey + EncryptedSharedPreferences + 256-bit SQLCipher passphrase & ECDSA fingerprint.',
    content: securityKeyManagerKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/data/local/Entities.kt',
    name: 'Entities.kt',
    layer: 'Data & Security',
    language: 'kotlin',
    summary: 'Room SQLCipher entities for persistent contacts and chat/file transfer history.',
    content: entitiesKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/data/local/Daos.kt',
    name: 'Daos.kt',
    layer: 'Data & Security',
    language: 'kotlin',
    summary: 'Reactive Room DAOs including UUID-to-IP sync when router DHCP reassigns LAN addresses.',
    content: daosKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/data/local/AdwanDatabase.kt',
    name: 'AdwanDatabase.kt',
    layer: 'Data & Security',
    language: 'kotlin',
    summary: 'SQLCipher SupportOpenHelperFactory encrypted database initialization.',
    content: adwanDatabaseKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/data/repository/ContactRepositoryImpl.kt',
    name: 'ContactRepositoryImpl.kt',
    layer: 'Data & Security',
    language: 'kotlin',
    summary: 'Coordinates encrypted local storage, profile persistence, and DHCP UUID-to-IP synchronization.',
    content: contactRepositoryImplKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/data/network/LanDiscoveryEngine.kt',
    name: 'LanDiscoveryEngine.kt',
    layer: 'Data & Security',
    language: 'kotlin',
    summary: 'Zero-internet mDNS/NSD + UDP Broadcast (:45678) LAN peer discovery with stale pruning.',
    content: lanDiscoveryEngineKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/data/network/LocalSignalingServer.kt',
    name: 'LocalSignalingServer.kt',
    layer: 'Data & Security',
    language: 'kotlin',
    summary: 'Embedded Ktor CIO WebSocket signaling server (:8443) with LAN-first priority and optional WSS relay.',
    content: localSignalingServerKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/di/AppModule.kt',
    name: 'AppModule.kt',
    layer: 'Data & Security',
    language: 'kotlin',
    summary: 'Hilt Singleton dependency injection wiring SQLCipher, OkHttp, NSD, WebRTC, and repositories.',
    content: appModuleKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/core/network/SignalCryptoAndRelay.kt',
    name: 'SignalCryptoAndRelay.kt',
    layer: 'WebRTC & Core',
    language: 'kotlin',
    summary: 'Pluggable RemoteSignalingTransport, ECIES P-256 + HKDF-SHA256 + AES-256-GCM signaling cipher, ReplayProtectionGuard, and secret redactor.',
    content: signalCryptoAndRelayKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/core/network/CallConnectionManager.kt',
    name: 'CallConnectionManager.kt',
    layer: 'WebRTC & Core',
    language: 'kotlin',
    summary: '7-state call connection state machine and active ICE candidate-pair route classifier (LAN Direct, STUN P2P, TURN Relay).',
    content: callConnectionManagerKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/core/audio/AdwanAudioManager.kt',
    name: 'AdwanAudioManager.kt',
    layer: 'WebRTC & Core',
    language: 'kotlin',
    summary: 'VoIP AudioManager configuring MODE_IN_COMMUNICATION, AudioFocus, calibrated STREAM_VOICE_CALL volume, and Speaker/Bluetooth routing.',
    content: adwanAudioManagerKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/core/webrtc/IceCandidateQueue.kt',
    name: 'IceCandidateQueue.kt',
    layer: 'WebRTC & Core',
    language: 'kotlin',
    summary: 'Thread-safe per-call and per-generation ICE candidate FIFO queue with deduplication and ordered post-SDP flushing.',
    content: iceCandidateQueueKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/core/webrtc/MeteredTurnManager.kt',
    name: 'MeteredTurnManager.kt',
    layer: 'WebRTC & Core',
    language: 'kotlin',
    summary: 'Verified public STUN servers, SSRF-safe Metered.ca API URL validator, manual Coturn validation, and TURN credential summary.',
    content: meteredTurnManagerKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/core/webrtc/AdwanWebRtcManager.kt',
    name: 'AdwanWebRtcManager.kt',
    layer: 'WebRTC & Core',
    language: 'kotlin',
    summary: '1080p@30fps Camera2 + 48kHz Opus FEC VOICE_COMMUNICATION audio with gain boost, ICE candidate queue, TURN probe, and clean teardown.',
    content: adwanWebRtcManagerKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/core/qr/QrCodecManager.kt',
    name: 'QrCodecManager.kt',
    layer: 'WebRTC & Core',
    language: 'kotlin',
    summary: 'ZXing QR payload generator & parser carrying peer UUID, local IP, port, and ECDSA fingerprint.',
    content: qrCodecManagerKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/core/updater/AppUpdateManager.kt',
    name: 'AppUpdateManager.kt',
    layer: 'WebRTC & Core',
    language: 'kotlin',
    summary: 'In-app JSON release check, OkHttp streaming APK download, and FileProvider install intent.',
    content: appUpdateManagerKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/AdwanConnectApp.kt',
    name: 'AdwanConnectApp.kt',
    layer: 'Services',
    language: 'kotlin',
    summary: 'Hilt Application subclass initializing SQLCipher native library and notification channels.',
    content: adwanConnectAppKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/MainActivity.kt',
    name: 'MainActivity.kt',
    layer: 'Services',
    language: 'kotlin',
    summary: 'Single-activity Jetpack Compose host handling permissions, MediaProjection result, and navigation.',
    content: mainActivityKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/service/IncomingCallCoordinator.kt',
    name: 'IncomingCallCoordinator.kt',
    layer: 'Services',
    language: 'kotlin',
    summary: 'Single source of truth for incoming call invitations, callId deduplication, early offer buffering, and ringtone timeout.',
    content: incomingCallCoordinatorKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/service/AdwanConnectionService.kt',
    name: 'AdwanConnectionService.kt',
    layer: 'Services',
    language: 'kotlin',
    summary: 'Android Telecom self-managed ConnectionService integrating locked-screen call state and system audio focus.',
    content: adwanConnectionServiceKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/service/CallForegroundService.kt',
    name: 'CallForegroundService.kt',
    layer: 'Services',
    language: 'kotlin',
    summary: 'CallStyle incoming & ongoing call foreground service with Answer/Decline actions and FullScreenIntent.',
    content: callForegroundServiceKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/service/LocalSignalingService.kt',
    name: 'LocalSignalingService.kt',
    layer: 'Services',
    language: 'kotlin',
    summary: 'Background LAN listener buffering early offers, replying CALL_BUSY, and launching incoming call UI.',
    content: localSignalingServiceKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/service/IncomingCallActivity.kt',
    name: 'IncomingCallActivity.kt',
    layer: 'Services',
    language: 'kotlin',
    summary: 'Lock-screen incoming call UI displaying caller photo, name, ID, Answer & Decline until explicit user action.',
    content: incomingCallActivityKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/ui/theme/Theme.kt',
    name: 'Theme.kt',
    layer: 'Compose UI',
    language: 'kotlin',
    summary: 'Material 3 adaptive slate/cobalt palette with dynamic contrast tokens.',
    content: themeKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/ui/viewmodel/MainViewModel.kt',
    name: 'MainViewModel.kt',
    layer: 'Compose UI',
    language: 'kotlin',
    summary: 'StateFlow coordinator uniting NSD peers, WebRTC call state, DataChannel file transfer, and localization.',
    content: mainViewModelKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/ui/screens/OnboardingProfileScreen.kt',
    name: 'OnboardingProfileScreen.kt',
    layer: 'Compose UI',
    language: 'kotlin',
    summary: 'First-launch local identity setup creating device UUID and ECDSA fingerprint.',
    content: onboardingProfileScreenKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/ui/screens/HomeScreen.kt',
    name: 'HomeScreen.kt',
    layer: 'Compose UI',
    language: 'kotlin',
    summary: 'LAN discovered peers list, saved contacts, and one-tap Full HD video/audio call triggers.',
    content: homeScreenKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/ui/screens/VideoCallScreen.kt',
    name: 'VideoCallScreen.kt',
    layer: 'Compose UI',
    language: 'kotlin',
    summary: 'Full HD 1080p call view with draggable PiP, live RTCStats telemetry HUD, thermal indicator, and screen share.',
    content: videoCallScreenKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/ui/screens/ChatScreen.kt',
    name: 'ChatScreen.kt',
    layer: 'Compose UI',
    language: 'kotlin',
    summary: 'End-to-end encrypted DataChannel messaging and SAF file picker with real-time progress bar.',
    content: chatScreenKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/ui/screens/SettingsScreen.kt',
    name: 'SettingsScreen.kt',
    layer: 'Compose UI',
    language: 'kotlin',
    summary: 'Language switcher (AR/TR/EN), QR identity card with rotation, Network Settings link, bitrate guard, and OTA updater.',
    content: settingsScreenKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/ui/screens/NetworkSettingsScreen.kt',
    name: 'NetworkSettingsScreen.kt',
    layer: 'Compose UI',
    language: 'kotlin',
    summary: 'Dedicated Network & Connectivity Settings with live ICE/TURN diagnostics, official STUN defaults, Metered/Coturn TURN setup, and reset.',
    content: networkSettingsScreenKt,
  },
  {
    path: 'app/src/main/java/com/adwan/connect/ui/screens/QrScannerScreen.kt',
    name: 'QrScannerScreen.kt',
    layer: 'Compose UI',
    language: 'kotlin',
    summary: 'CameraX + ML Kit barcode scanner for instant LAN/WAN peer pairing.',
    content: qrScannerScreenKt,
  },
  {
    path: 'app/src/test/java/com/adwan/connect/CallLifecycleAndCoordinatorTest.kt',
    name: 'CallLifecycleAndCoordinatorTest.kt',
    layer: 'Tests',
    language: 'kotlin',
    summary: 'JVM unit tests verifying IncomingCallCoordinator deduplication, early SDP_OFFER buffering, and cancel/busy handling.',
    content: callLifecycleTestKt,
  },
  {
    path: 'app/src/test/java/com/adwan/connect/IceServerAndAudioSdpTest.kt',
    name: 'IceServerAndAudioSdpTest.kt',
    layer: 'Tests',
    language: 'kotlin',
    summary: 'JVM unit tests verifying STUN/TURN enable toggles and deduplicated Opus audio fmtp SDP tuning.',
    content: iceAndAudioTestKt,
  },
  {
    path: 'app/src/test/java/com/adwan/connect/UpdateManifestEvaluatorTest.kt',
    name: 'UpdateManifestEvaluatorTest.kt',
    layer: 'Tests',
    language: 'kotlin',
    summary: 'JVM unit tests verifying update.json schema parsing and minimumSupportedVersion comparison.',
    content: updateManifestTestKt,
  },
  {
    path: 'app/src/test/java/com/adwan/connect/HybridInfrastructureTest.kt',
    name: 'HybridInfrastructureTest.kt',
    layer: 'Tests',
    language: 'kotlin',
    summary: 'JVM unit tests for IceCandidateQueue, ECIES P-256 + AES-256-GCM, ReplayProtectionGuard, TurnConfigValidator, CallConnectionManager, and QR validation.',
    content: hybridInfrastructureTestKt,
  },
];

export const LAYER_ORDER: AndroidLayer[] = [
  'Build & CI',
  'Manifest & Res',
  'Domain',
  'Data & Security',
  'WebRTC & Core',
  'Services',
  'Compose UI',
  'Tests',
];
