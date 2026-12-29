# ZENTRA — Anti-Theft Mobile Application

[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/platform-Android-green.svg)](https://developer.android.com)
[![Min SDK](https://img.shields.io/badge/minSdk-24-orange.svg)](app/build.gradle)
[![Kotlin](https://img.shields.io/badge/Kotlin-1.9.24-purple.svg)](https://kotlinlang.org)

**ZENTRA** is an Android anti-theft and train-charging security application built with Kotlin, CameraX, and Google ML Kit. Beyond basic unplug/movement alerts, ZENTRA layers **on-device AI intruder capture**, **anti-power-off interception**, **forced device locking**, **tamper-resistant alarm & strobe escalation**, and an **in-app evidence gallery** into a unified protection suite.

---

## Core Architecture & Features

### 1. AI Intruder Capture (CameraX + ML Kit Face Detection)
When any theft trigger fires, ZENTRA launches [`IntruderCaptureActivity`](app/src/main/java/com/thief/detector/IntruderCaptureActivity.kt) directly over the lock screen (`showWhenLocked="true"`, `turnScreenOn="true"`):
- Uses **CameraX** (`ImageCapture` with `CAPTURE_MODE_MINIMIZE_LATENCY` + `ImageAnalysis` with `STRATEGY_KEEP_ONLY_LATEST`) bound to the front camera.
- Pipes live camera frames through [`FaceDetectionAnalyzer`](app/src/main/java/com/thief/detector/utils/FaceDetectionAnalyzer.kt), powered by **Google ML Kit Face Detection** (`PERFORMANCE_MODE_FAST`, on-device inference — no cloud upload required).
- Automatically captures and saves a timestamped JPEG (`Intruder_<timestamp>.jpg`) in app external media storage the moment a face is detected, then closes the capture screen.
- Overrides back navigation via `OnBackPressedCallback` during capture so an intruder cannot simply dismiss the camera screen.

### 2. Anti-Power-Off Protection (Accessibility Service)
To stop a thief from silencing the device by turning it off, [`AntiPowerOffService`](app/src/main/java/com/thief/detector/services/AntiPowerOffService.kt) monitors `TYPE_WINDOW_STATE_CHANGED` accessibility events whenever any protection mode is active (`protection_prefs`):
- Detects and immediately dismisses power/shutdown/reboot overlays (`GlobalActions`, `PowerOptions`, `Shutdown`, `Reboot`, `PowerOff`, and generic system/SystemUI dialogs) using `performGlobalAction(GLOBAL_ACTION_BACK)`.
- Explicitly **excludes volume and audio slider dialogs** so normal media/volume UI is not mistaken for power-off dialogs.
- Only activates blocking logic when at least one protection service is enabled, keeping normal device use unaffected when disarmed.

### 3. Immediate Device Lock & Tamper-Resistant Alarm Escalation
[`AlarmReceiver`](app/src/main/java/com/thief/detector/recivers/AlarmReceiver.kt) coordinates a multi-step incident response on every trigger:
1. **Instant Screen Lock:** Calls `DevicePolicyManager.lockNow()` via [`MyDeviceAdminReceiver`](app/src/main/java/com/thief/detector/recivers/MyDeviceAdminReceiver.kt).
2. **Intruder Capture Launch:** Opens `IntruderCaptureActivity` with `FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_SINGLE_TOP`.
3. **Forced Max-Volume Siren:** Loops the alarm audio on `USAGE_ALARM` / `STREAM_ALARM` and runs a 500 ms volume enforcer loop that resets alarm volume back to maximum if lowered.
4. **Flashlight Strobe:** Toggles the rear camera torch every 250 ms via `CameraManager.setTorchMode()` for high visibility in crowded areas such as trains.
5. **Owner-Only Disarm Flow:** `Intent.ACTION_USER_PRESENT` silences the alarm and stops active protection services **only if an alarm is actively sounding** (normal unlocks while armed keep protection running), then broadcasts `ACTION_REFRESH_UI` to keep [`MainActivity`](app/src/main/java/com/thief/detector/MainActivity.kt) in sync.

### 4. Intruder Evidence Gallery & Full-Screen Viewer
- [`GalleryActivity`](app/src/main/java/com/thief/detector/GalleryActivity.kt) scans app external media storage for `Intruder_*.jpg` captures, sorts them newest-first, and displays them in a **2-column `RecyclerView` grid** using **Glide** with formatted timestamps (`MMM dd, HH:mm`).
- Includes an empty-state view when no captures exist.
- **Tap** any thumbnail to open it in [`FullScreenImageActivity`](app/src/main/java/com/thief/detector/FullScreenImageActivity.kt) with error/missing-file handling.
- **Long-press** any item to delete the captured image and refresh the gallery.

### 5. Local User Profile
- [`ProfileActivity`](app/src/main/java/com/thief/detector/ProfileActivity.kt) stores owner details (name, phone number, and validated email) in `SharedPreferences` and allows picking a profile photo from the system gallery, saved locally to internal storage (`profile_photo.jpg`).

### 6. Multi-Mode Theft Detection Services
All three detection modes run as Android foreground services (`foregroundServiceType="mediaPlayback"`):

| Mode | Service | How It Triggers |
| :--- | :--- | :--- |
| **Charger Removal** | [`ChargerRemovalService`](app/src/main/java/com/thief/detector/services/ChargerRemovalService.kt) | Tracks `Intent.ACTION_BATTERY_CHANGED` (`EXTRA_PLUGGED`). Requires a charger to be plugged in before activation (AC, USB, or Wireless) and triggers on unplug. |
| **Motion Protection** | [`MotionDetectionService`](app/src/main/java/com/thief/detector/services/MotionDetectionService.kt) | Uses `Sensor.TYPE_ACCELEROMETER` with a **5-second arming delay**, updating the notification from arming to `ARMED`. Triggers when acceleration magnitude exceeds `13.0 m/s²`. |
| **Pocket Removal** | [`PocketRemovalService`](app/src/main/java/com/thief/detector/services/PocketRemovalService.kt) | Uses `Sensor.TYPE_PROXIMITY` with a **5-second arming delay**. Latches `inPocket = true` below `5.0 cm` and triggers when the device is removed (`>= 5.0 cm`). |

### 7. Dashboard & Guided Permission Setup
[`MainActivity`](app/src/main/java/com/thief/detector/MainActivity.kt) provides:
- Android **Splash Screen API** startup experience (`androidx.core:core-splashscreen`).
- Live power-connection listener (`ACTION_POWER_CONNECTED`, `ACTION_POWER_DISCONNECTED`, `ACTION_BATTERY_CHANGED`) with visual state indicators for each protection mode.
- Automatic, sequential permission checks before arming any mode:
  1. `POST_NOTIFICATIONS` (Android 13 / API 33+)
  2. **Device Administrator** activation (for instant lock)
  3. **Accessibility Service** enablement (for anti-power-off protection)
  4. `CAMERA` runtime permission (for ML Kit intruder capture)
- Direct shortcut to the Intruder Gallery and toolbar access to User Profile.

---

## How the End-to-End Flow Works

```text
Protection Armed (Charger / Motion / Pocket Foreground Service)
   ├── AntiPowerOffService monitors window events & dismisses power menus
   └── Theft Event Detected
          │
          ▼
     AlarmReceiver
       ├── 1. Locks device immediately (DevicePolicyManager.lockNow)
       ├── 2. Launches IntruderCaptureActivity (CameraX + ML Kit Face Detection)
       │        └── Captures Intruder_<timestamp>.jpg once a face is detected
       ├── 3. Starts looping max-volume alarm (enforced every 500 ms)
       └── 4. Blinks rear flashlight strobe (every 250 ms)
          │
          ▼
     Owner unlocks phone (ACTION_USER_PRESENT) or triggers STOP_ALARM
       └── Stops alarm, torch, and services → broadcasts ACTION_REFRESH_UI
          │
          ▼
     Review captured photos in GalleryActivity / FullScreenImageActivity
```

---

## Tech Stack

- **Language:** Kotlin (`1.9.24`), Java compatibility `1.8`
- **Build System:** Gradle `8.13`, Android Gradle Plugin `8.1.1` (JDK 17 recommended)
- **SDK Targets:** `minSdk 24`, `compileSdk 33`, `targetSdk 33`
- **UI & Architecture:** Material Components `1.8.0`, ViewBinding & DataBinding, SplashScreen API `1.0.1`, RecyclerView (`GridLayoutManager`), Glide `4.15.1`
- **AI / Camera:** Google ML Kit Face Detection `16.1.5`, CameraX (`camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view`) `1.2.2`
- **Background & System Integration:** Foreground Services, `DevicePolicyManager`, `AccessibilityService`, `SensorManager`, `CameraManager`, WorkManager `2.8.1`
- **Packaging:** `jniLibs.useLegacyPackaging = true` in [app/build.gradle](app/build.gradle)

---

## Project Structure

```text
app/src/main/java/com/thief/detector/
├── MainActivity.kt                  # Protection dashboard, power status, permission flow
├── IntruderCaptureActivity.kt       # Lock-screen CameraX capture triggered by ML Kit
├── GalleryActivity.kt               # 2-column intruder photo gallery (Glide)
├── FullScreenImageActivity.kt       # Full-screen evidence viewer
├── ProfileActivity.kt               # Local owner profile & photo management
├── recivers/
│   ├── AlarmReceiver.kt             # Lock, capture launch, siren, volume enforcer, strobe
│   └── MyDeviceAdminReceiver.kt     # Device Admin receiver for lockNow()
├── services/
│   ├── AntiPowerOffService.kt       # Accessibility service blocking power-off dialogs
│   ├── ChargerRemovalService.kt     # Charger disconnect monitor
│   ├── MotionDetectionService.kt    # Accelerometer monitor (5 s arming delay)
│   └── PocketRemovalService.kt      # Proximity sensor monitor (5 s arming delay)
└── utils/
    └── FaceDetectionAnalyzer.kt     # CameraX ImageAnalysis + ML Kit face detector
```

---

## Required Permissions & System Access

| Permission / Access | Purpose |
| :--- | :--- |
| `FOREGROUND_SERVICE` | Keeps charger, motion, and pocket protection running in the background |
| `POST_NOTIFICATIONS` | Shows persistent armed/arming notifications on Android 13+ |
| `CAMERA` | Runs front-camera ML Kit intruder capture and controls rear torch blinking |
| **Device Admin** (`BIND_DEVICE_ADMIN`) | Locks the device immediately on theft trigger |
| **Accessibility Service** (`BIND_ACCESSIBILITY_SERVICE`) | Intercepts and closes power-off/reboot menus while protection is active |

---

## Getting Started

1. **Clone the repository:**
   ```shell
   git clone https://github.com/Jebin006/Anti-theft-mobile-application.git
   ```
2. **Open in Android Studio** and ensure the Gradle JDK is set to **JDK 17** (compatible with Gradle 8.13 and AGP 8.1.1).
3. **Sync Gradle and build** (`:app:assembleDebug`).
4. **Run on a physical Android device** (recommended so accelerometer, proximity sensor, charger plug/unplug events, flashlight torch, and front camera behave realistically).
5. **Grant the required setup prompts** when activating protection for the first time:
   - Notification permission
   - Device Administrator
   - Accessibility Service (`Theft Control - Power Protection`)
   - Camera permission

---

## Notes & Troubleshooting

- **Gradle JVM incompatibility:** If Android Studio defaults to Java 25, switch **Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JDK** to **JDK 17**.
- **Anti-power-off behavior varies by OEM:** Window class names for shutdown/power menus can differ across device manufacturers and Android versions; logcat tag `ANTI_THEFT` prints the observed package and class names for debugging.
- **Evidence storage:** Captured intruder photos are stored locally in the app's external media directory (`externalMediaDirs`) and are not uploaded anywhere.

---

## Support

If you encounter an issue or want to suggest an improvement, please [open an issue](https://github.com/Jebin006/Anti-theft-mobile-application/issues).

---

## License

This project is licensed under the [MIT License](LICENSE).

---

## Disclaimer

ZENTRA is designed as a personal security aid and academic/engineering project. It cannot guarantee theft prevention under all conditions or hardware configurations. Use responsibly and in compliance with local laws regarding camera capture and accessibility services.
