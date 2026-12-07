# Adwan Connect — Signing, STUN/TURN & In-Place Release Guide

## 1. Preserve Original Signing Identity (Mandatory for In-Place APK Updates)

An Android APK can ONLY be installed as an **in-place update** over an existing installation (`com.adwan.connect`) without deleting user data if:
1. Both APKs share the **exact same `applicationId`** (`com.adwan.connect`).
2. Both APKs are signed with the **exact same keystore certificate** (never switch between a `.debug` build and a `release` build, and never regenerate a new keystore once users have installed a release).
3. The new APK has a **strictly higher `versionCode`** (currently `102`, `versionName = "1.1.1"`).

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

`.github/workflows/build-apk.yml` requires these 4 secrets for Release builds:

| Secret Name | Purpose |
|---|---|
| `KEYSTORE_BASE64` | Base64 of your original `release-keystore.jks` (`base64 -w0 release-keystore.jks`) |
| `ADWAN_KEYSTORE_PASS` | Release keystore password |
| `ADWAN_KEY_PASS` | Key alias password |
| `ADWAN_KEY_ALIAS` | Key alias (e.g. `adwan_release_key`) |

---

## 2. STUN & TURN Relay Options (Settings -> STUN & TURN Relay Options)

- **STUN toggle (`stunEnabled`)**: Enabled by default using free public STUN servers (`stun:stun.l.google.com:19302`, `stun1.l.google.com:19302`, `stun.cloudflare.com:3478`). You can customize the STUN server URL or toggle STUN off for purely local LAN setups.
- **TURN toggle (`turnEnabled`)**: Disabled by default. Enable TURN and enter your `turn:` / `turns:` URL, username, and password when peers are behind strict symmetric carrier NATs or corporate firewalls.
  - **Free self-hosted option**: Run open-source **coturn** on your own VPS (`turn:your-domain:3478`).
  - **Managed options**: Metered, Twilio NTS, Xirsys, or Cloudflare Calls TURN.

---

## 3. Automated In-Place OTA Update Pipeline (`update.json` + GitHub Releases)

1. Increment `versionCode` and `versionName` in `app/build.gradle.kts` (and `adwan-connect-android/app/build.gradle.kts` if keeping mirror synced).
2. Update release notes in `/update.json`.
3. Tag a release (`git tag v1.1.1 && git push origin v1.1.1`) or manually trigger **Build & Publish Adwan Connect Release APK** on GitHub Actions.
4. The workflow runs `gradle testReleaseUnitTest` and `gradle assembleRelease`, computes `sha256Checksum`, patches `update.json`, and publishes `AdwanConnect-v<version>.apk` and `update.json` onto GitHub Releases.
5. Existing users receive the **"Update Available -> Update Now / Later"** prompt on startup (or via **Settings -> Check for Updates**), verify SHA-256 + matching signing certificate, and install cleanly **over** the old version without deleting SQLCipher contacts, messages, or identity keys.
