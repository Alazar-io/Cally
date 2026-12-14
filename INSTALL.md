# CALLY Installation & Compatibility Guide (`1.0.0`)

CALLY (package ID `com.callscope.app`) is a private, offline-first cellular call analytics application for Android (`minSdk 26` / Android 8.0 through `targetSdk 36` / Android 16). It requests **zero network permissions**, contains no trackers or cloud backends, and does **not** require registering as the device's default dialer.

---

## APK Outputs

After building from the repository root (`CallScope/`):

- **Debug APK (signed with standard Android debug key, ready for direct ADB or local testing):**
  `app/build/outputs/apk/debug/app-debug.apk`
- **Release APK (R8 minified and resource-shrunk, unsigned by default):**
  `app/build/outputs/apk/release/app-release-unsigned.apk`

> **Signing note:** Android refuses to install an unsigned APK (`INSTALL_PARSE_FAILED_NO_CERTIFICATES`). Before distributing `app-release-unsigned.apk` to friends or testers outside Android Studio, sign it with your own release keystore via Android Studio (*Build -> Generate Signed Bundle / APK*) or `apksigner`. For direct personal testing on a single trusted phone over USB, `app-debug.apk` can be installed via `adb install`.

---

## Option A — Installing via USB / ADB (Recommended for Developer & Personal Setup)

ADB installs mark the package installer exempt from Android 13+ sideload restrictions, so the normal runtime permission prompt for `READ_CALL_LOG` appears on first launch.

```powershell
adb install -r path\to\app-debug.apk
```

When you first open CallScope, tap **Grant Access** and allow **Call logs** (`READ_CALL_LOG`).

---

## Option B — Sideloading a Signed APK Directly on the Phone (Android 13–15+)

On Android 13, 14, and 15 (including Samsung One UI 7), APKs installed from a browser, file manager, or messaging app have **Restricted Settings** enabled by the OS. As a result, Android initially blocks the in-app prompt for `READ_CALL_LOG`.

Follow these steps once after installing:

1. Install the **signed** APK on the device (enable *Install unknown apps* for your file manager/browser if prompted).
2. Open **CallScope** and tap **Grant Access** -> if Android blocks the permission or greys it out, tap **Open App Settings**.
3. On Android 13+:
   - Tap the **three-dot menu (⋮)** in the top-right corner of CallScope's **App info** screen.
   - Tap **Allow restricted settings** and confirm with your PIN / biometrics.
4. Go back to **App info -> Permissions -> Call logs** and select **Allow**.
5. Return to CallScope. Foreground synchronization starts immediately and preserves calls locally inside Room (`callscope_archive.db`).

---

## Optional Permissions & Privacy Guarantees

CallScope asks for extra permissions **only** when you choose to use the feature:

- **`READ_CALL_LOG` (Required for syncing):** Reads device cellular call records into the private Room archive.
- **`READ_CONTACTS` (Optional, Contacts tab):** Links multiple phone numbers belonging to one person (`LOOKUP_KEY`) and updates contact names. If denied or revoked, Overview, History, Insights, and Backup continue functioning using archived `cached_name` values and phone numbers.
- **`READ_PHONE_STATE` (Optional, Settings -> Dual-SIM Identification):** Queries Android `SubscriptionManager` / `TelecomManager` for physical SIM slot numbers and carrier labels. CallScope never guesses slot numbers on unconfirmed single-SIM phones.
- **No `INTERNET` permission:** CallScope has no `INTERNET` permission in `AndroidManifest.xml`; records cannot leave the device unless you manually export a local JSON backup via Storage Access Framework.

---

## Compatibility & Known Limitations

- **Supported Android versions:** Minimum SDK **26** (Android 8.0) through target SDK **36**; physically verified on **Samsung Galaxy A15 (`SM-A155F`, Android 15 / One UI 7)**.
- **Historical calls deleted before install:** Android's system call log is a rolling buffer (approx. 500 entries on AOSP, observed 2,000 entries on Samsung One UI 7). CallScope preserves imported rows indefinitely once archived, including calls later evicted by Android, **but cannot recover calls Android deleted before CallScope's first import**.
- **Background synchronization timing:** Periodic WorkManager sync runs roughly every 6 hours (`RequiresBatteryNotLow`), subject to Android Doze, App Standby Buckets, and Samsung One UI *Sleeping Apps* policies. Opening the app automatically triggers an incremental foreground sync (30s cooldown).
- **Multi-manufacturer verification:** Physical-device verification to date has been performed on Samsung `SM-A155F` (Android 15). Pixel/AOSP, Xiaomi MIUI/HyperOS, and dual-SIM physical carrier slot behavior on two active SIM cards are verified via unit/instrumented test doubles and remain unverified on physical hardware from those vendors.
- **Local Backup sensitivity:** Exported `.json` backups include a SHA-256 integrity checksum (`formatVersion = 1`) and detect tampering cleanly, **but are unencrypted plain JSON**. Store backup files safely and delete copies you no longer need.
