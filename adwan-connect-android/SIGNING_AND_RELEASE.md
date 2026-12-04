# Adwan Connect — Release Keystore & Google Play Protect Guide

## 1. Generate Release Keystore (RSA 4096-bit / V2+V3+V4 Signature)

Run this command from the `adwan-connect-android/` root directory:

```bash
keytool -genkeypair \
  -v \
  -keystore app/release-keystore.jks \
  -alias adwan_release_key \
  -keyalg RSA \
  -keysize 4096 \
  -validity 10000 \
  -storetype PKCS12 \
  -dname "CN=Adwan Connect, OU=Engineering, O=Adwan Tech, L=Istanbul, C=TR"
```

## 2. Configure `keystore.properties` (Never commit to Git)

Create `/keystore.properties` in the project root:

```properties
storeFile=release-keystore.jks
storePassword=YOUR_STRONG_KEYSTORE_PASSWORD
keyAlias=adwan_release_key
keyPassword=YOUR_STRONG_KEY_PASSWORD
```

Ensure `keystore.properties` and `*.jks` are listed in `.gitignore`.

## 3. Build Signed Release APK / AAB

```bash
./gradlew clean assembleRelease bundleRelease
```

Verify APK Signature Scheme v2/v3/v4:

```bash
apksigner verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk
```

## 4. Google Play Protect Compliance Checklist (targetSdk 35)

- No `MANAGE_EXTERNAL_STORAGE` (uses Storage Access Framework `OpenDocument`).
- No `QUERY_ALL_PACKAGES` (uses standard `FileProvider` + `ACTION_VIEW` for APK updates).
- Explicit Android 14/15 `foregroundServiceType`: `camera|microphone|connectedDevice|mediaProjection`.
- `allowBackup="false"` and `data_extraction_rules.xml` exclude SQLCipher database and Keystore keys.
- R8 (`isMinifyEnabled = true`, `isShrinkResources = true`) enabled with complete JNI/Serialization keep rules in `proguard-rules.pro`.
