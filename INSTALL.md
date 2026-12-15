# CALLY Installation & Compatibility Guide (`1.0.0`)

CALLY is a private, offline-first cellular call analytics application for Android (`minSdk 26` / Android 8.0 through `targetSdk 36` / Android 16). It requests **zero network permissions**, contains no trackers or cloud backends, and does **not** require registering as your device's default dialer.

---

## APK Outputs

After building from the repository root (`.\gradlew.bat assembleDebug` or `assembleRelease`):

- **Debug APK (signed with standard Android debug key, ready for USB/ADB or local testing):**
  `app/build/outputs/apk/debug/app-debug.apk`
- **Release APK (R8 minified and resource-shrunk, unsigned by default):**
  `app/build/outputs/apk/release/app-release-unsigned.apk`

> **Signing note:** Android refuses to install an unsigned APK. Before sharing `app-release-unsigned.apk` outside Android Studio, sign it with your own release keystore via Android Studio (*Build -> Generate Signed Bundle / APK*) or `apksigner`. For direct personal testing or trusted installs, `app-debug.apk` is already signed with a debug certificate.

---

## Option A — Installing via USB / ADB (Recommended)

ADB installs mark the package installer exempt from Android 13+ sideload restrictions, so Android's native permission dialog for `READ_CALL_LOG` and `READ_CONTACTS` works immediately on first launch.

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

When CALLY opens, allow **Call logs** (and optionally **Contacts**) in the native Android prompt.

---

## Option B — Installing the APK Directly on a Phone (Android 13–15+)

On Android 13, 14, and 15 (including Samsung One UI 7), APKs installed from a browser, file manager, or messaging app have **Restricted Settings** enabled by the OS, which blocks `READ_CALL_LOG` until explicitly allowed once:

1. Install the signed APK on the device (enable *Install unknown apps* for your file manager/browser if prompted).
2. Open **CALLY**. If Android blocks `READ_CALL_LOG`, tap **Open Settings** on the inline notice inside **Overview** or **Calls**.
3. On Android 13+:
   - Tap the **three-dot menu (⋮)** in the top-right corner of CALLY's **App info** screen.
   - Tap **Allow restricted settings** and confirm with your PIN or biometrics.
4. Open **Permissions -> Call logs** and select **Allow** (and optionally allow **Contacts**).
5. Return to CALLY — local synchronization starts immediately.

---

## Permissions & Privacy Guarantees

CALLY requests runtime permissions only for local features:

- **`READ_CALL_LOG` (Required for call analytics):** Reads cellular call records into CALLY's private local SQLite/Room archive.
- **`READ_CONTACTS` (Optional):** Groups multiple phone numbers belonging to the same contact under **Calls → People** and resolves saved contact names. If denied, CALLY continues working with numbers and archived caller labels.
- **`READ_PHONE_STATE` (Optional, Settings → Dual-SIM Identification):** Reads `SubscriptionManager` / `TelecomManager` metadata for SIM slot labels where supported by the OS.
- **Zero `INTERNET` permission:** CALLY cannot access the network; data never leaves your phone unless you manually export a local `.json` backup via **Settings → Backup & Restore**.

---

## Compatibility & Known Limitations

- **Android retention before install:** Android's system Call Log acts as a rolling buffer (typically `500` entries on AOSP; observed `2,000` entries on Samsung One UI 7). CALLY preserves all imported calls permanently once archived, including rows Android later rotates out, **but cannot recover calls Android already deleted before CALLY was first installed**.
- **Background sync timing:** Periodic WorkManager sync runs roughly every 6 hours (`RequiresBatteryNotLow`), subject to Android Doze and OEM battery policies. Opening the app also triggers an incremental foreground refresh.
- **Unencrypted local JSON backups:** Exported `.json` backups include a SHA-256 integrity checksum (`formatVersion = 1`) and validate structure safely before restore, **but are plain JSON** — store exported files securely.
