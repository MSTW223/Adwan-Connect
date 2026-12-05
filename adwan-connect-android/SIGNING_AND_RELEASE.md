# Adwan Connect — Signing, Firebase, TURN & In-Place Release Guide

## 1. Preserve Original Signing Identity (Mandatory for In-Place APK Updates)

An Android APK can ONLY be installed as an **in-place update** over an existing installation (`com.adwan.connect`) if both APKs are signed with the **exact same keystore certificate** and increment `versionCode` (currently `101`, `versionName = "1.1.0"`).

### Local Keystore (`keystore.properties`, never commit to Git)

If you already generated `release-keystore.jks` on your first release, **keep using that exact `.jks` file**. Never regenerate a new keystore unless intentionally breaking upgrade compatibility.

If you do **not** have a `.jks` file yet and do not have Java/`keytool` locally, you can generate a permanent one once via GitHub Actions:
1. Open **Actions -> Build & Publish Adwan Connect Release APK -> Run workflow**.
2. Set **`signing_mode`** to **`generate_one_time_keystore`** and click **Run workflow**.
3. Download **`AdwanConnect-Keystore-Backup-DELETE-AFTER-SAVING`** (kept for 1 day), copy the 4 values into GitHub **Repository Secrets**, save the `.jks` file safely offline, and **delete that workflow run** so the key backup is removed from Artifacts.

```properties
storeFile=release-keystore.jks
storePassword=YOUR_KEYSTORE_PASSWORD
keyAlias=adwan_release_key
keyPassword=YOUR_KEY_PASSWORD
```

### Required GitHub Actions Secrets (`Settings -> Secrets and variables -> Actions`)

`.github/workflows/build-apk.yml` requires these secrets for Release builds (it will intentionally fail if missing instead of generating a mismatched temporary key):

| Secret Name | Purpose |
|---|---|
| `KEYSTORE_BASE64` | Base64 of your original `release-keystore.jks` (`base64 -w0 release-keystore.jks`) |
| `ADWAN_KEYSTORE_PASS` | Release keystore password |
| `ADWAN_KEY_PASS` | Key alias password |
| `ADWAN_KEY_ALIAS` | Key alias (e.g. `adwan_release_key`) |
| `GOOGLE_SERVICES_JSON_BASE64` | *(Optional)* Base64 of `app/google-services.json` from Firebase Console |
| `ADWAN_FIREBASE_API_KEY` | *(Optional)* Firebase Web API key for Anonymous Auth + FCM |
| `ADWAN_FIREBASE_APP_ID` | *(Optional)* Firebase Android App ID (`1:...:android:...`) |
| `ADWAN_FIREBASE_SENDER_ID` | *(Optional)* Firebase Cloud Messaging Sender ID |
| `ADWAN_FIREBASE_RTDB_URL` | *(Optional)* Overrides default `https://adwan-connect-default-rtdb.firebaseio.com` |

---

## 2. Firebase Auth, RTDB Rules & Background FCM Wakeup Setup

1. **Enable Anonymous Auth**:
   - Firebase Console -> **Authentication -> Sign-in method -> Anonymous -> Enable**.
2. **Deploy Realtime Database Rules**:
   - Copy `/firebase/database.rules.json` into Firebase Console -> **Realtime Database -> Rules -> Publish** (or run `firebase deploy --only database`).
   - Note: While Anonymous Auth ensures only authenticated Adwan Connect app sessions can read/write signaling nodes (`auth != null`), deploy `database.rules.json` before production use.
3. **Optional Background / Doze FCM Wakeup Function**:
   - When the callee's app process is killed or in deep Doze, RTDB SSE sockets are paused by Android.
   - Deploying `/firebase/functions/index.js` (`cd firebase/functions && npm install && firebase deploy --only functions`) triggers a high-priority data-only FCM push whenever a `RING_WAKEUP`, `CALL_CANCEL`, `CALL_END`, or `CALL_TIMEOUT` signal is written to `/adwan_signaling/{targetUuid}`.
   - If you run without `google-services.json`, you can still fill in Firebase **API Key**, **App ID**, and **Sender ID** in **Settings -> Internet & 4G/5G Signaling** inside the app.

---

## 3. STUN & TURN Relay Notes (Mobile Data / Symmetric NAT)

- Built-in public STUN servers (`stun.l.google.com:19302`, `stun1.l.google.com:19302`, `stun.cloudflare.com:3478`) are completely **free** and resolve peer-to-peer NAT traversal for most Wi-Fi and cellular networks.
- **When symmetric carrier NAT blocks direct UDP**: configure a **TURN** server in **Settings -> Optional TURN Server URL / Username / Password**:
  - **Free self-hosted option**: Run open-source **coturn** on your own VPS (`turn:your-domain:3478`).
  - **Managed paid options**: Metered, Twilio NTS, Xirsys, or Cloudflare Calls TURN (typically billed per GB relayed—expect cost disclosure if scaling beyond free tiers).

---

## 4. Automated OTA Update Pipeline (`update.json` + GitHub Releases)

1. Increment `versionCode` and `versionName` in `app/build.gradle.kts` (and `adwan-connect-android/app/build.gradle.kts` if keeping mirror synced).
2. Update release notes in `/update.json`.
3. Tag a release (`git tag v1.1.0 && git push origin v1.1.0`) or manually trigger **Build Adwan Connect APK** workflow on GitHub Actions.
4. The workflow runs `./gradlew testDebugUnitTest assembleRelease bundleRelease`, verifies the signature, computes `sha256Checksum`, patches `update.json`, and publishes:
   - `adwan-connect-v<version>-release.apk`
   - `update.json`
   onto GitHub Releases (`/releases/latest/download/update.json`).
5. Existing users receive the **"Update Available -> Update Now / Later"** prompt on startup (or via **Settings -> Check for Updates**), verify SHA-256 + matching signing certificate, and upgrade smoothly without losing SQLCipher contacts/messages/keys.
