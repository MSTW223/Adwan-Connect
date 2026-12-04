# Adwan Connect — Release Keystore & Google Play Protect Guide

## 1. Generate Release Keystore (RSA 4096-bit / V2+V3+V4 Signature)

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

```properties
storeFile=release-keystore.jks
storePassword=YOUR_STRONG_KEYSTORE_PASSWORD
keyAlias=adwan_release_key
keyPassword=YOUR_STRONG_KEY_PASSWORD
```

## 3. Build Signed Release APK / AAB

```bash
./gradlew clean assembleRelease bundleRelease
```
