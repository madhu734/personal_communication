# Easy Communication — Android Setup, Firebase Configuration & Verification Guide

## 1. Project Overview & Target Configuration

- **App Name**: `Easy Communication`
- **Application ID**: `me.tmadhu.mandychat`
- **Firebase Project**: `mandy-chat`
- **Minimum SDK**: API 26 (Android 8.0) — supports `NotificationCompat.CallStyle`, `PictureInPictureParams`, and `AudioFocusRequest`.
- **Target / Compile SDK**: API 36
- **Sign-in and JSON API**: `https://chat.tmadhu.me`
- **Uploads, file downloads and PocketBase SSE**: `https://pb.tmadhu.me` (500 MiB per upload, including view-once and profile pictures)
- **Default Web App Origin**: `https://chat.tmadhu.me` (Password reset & email change links via Custom Tabs)
- **Default LiveKit Media Server**: `wss://lk.tmadhu.me` (dynamically supplied by `POST /api/app/calls/{id}/token`)

---

## 2. Firebase Client Configuration (`google-services.json`)

1. Open the [Firebase Console](https://console.firebase.google.com/) and select project **`mandy-chat`**.
2. Register an Android app with package name **`me.tmadhu.mandychat`**.
3. Download the **client** `google-services.json` file (not the server Admin SDK service account JSON) and place it at:
   ```
   app/google-services.json
   ```
4. Keep all server-side credentials (the Firebase Admin service-account key, `LIVEKIT_API_SECRET`, `SMTP_PASSWORD`, `PB_SETTINGS_KEY`) on the server only — never commit or bundle them into the Android repository.
5. Note: `app/google-services.json` for project `mandy-chat` (`me.tmadhu.mandychat`) is already included in the repository. When omitted in stripped builds, `googleServices { missingGoogleServicesStrategy = WARN }` keeps `assembleDebug` buildable.

---

## 3. Building & Exporting the Project

- **Compile Debug APK**:
  ```bash
  gradle assembleDebug
  ```
  Output APK path: `app/build/outputs/apk/debug/app-debug.apk`
- **Run Local Unit & Robolectric Tests**:
  ```bash
  gradle :app:testDebugUnitTest
  ```
- **Export to Android Studio / Push to GitHub**:
  Use the AI Studio **Export ZIP** or **Push to GitHub** option from the project settings menu.

### Signed Android releases

Increment both versionCode and versionName in app/build.gradle.kts before a new release. The main branch builds the ARM64 APK with `-PphoneArm64`, checks the signing fingerprint and runs the tests. An existing version is left intact. Manual workflow runs on other branches only produce test artifacts.

- Easy-Communication-latest.apk targets ARM64 phones.
- To build a universal APK locally when needed, omit `-PphoneArm64` in a separate `gradle :app:assembleRelease` run. The website links only to the ARM64 asset.
- GitHub Actions uses KEYSTORE_BASE64 with the upload alias, STORE_PASSWORD and KEY_PASSWORD. The existing signing key is required for updates.
- GOOGLE_SERVICES_JSON_BASE64 supplies the Firebase configuration for push notifications.

---

## 4. Two-Phone & Cross-Platform Verification Checklist

### A. Unified Message Ticks (`✓` Gray, `✓✓` Gray, `✓✓` Colored)
1. **Sent (`✓` gray)**: Turn Airplane Mode ON on Phone B. Send a message from Phone A (or Web). Verify Phone A shows a single gray `✓` beside the timestamp as soon as `POST /api/app/messages` saves on the server, even if Phone B's FCM push was queued.
2. **Delivered (`✓✓` gray)**: Turn Airplane Mode OFF on Phone B while keeping Phone B on the inbox or backgrounded (do not open the chat yet). When Phone B syncs the message and sends `PUT /api/app/conversations/{id}/delivered`, verify Phone A's tick transitions from `✓` gray to `✓✓` gray.
3. **Seen (`✓✓` colored)**: Open the conversation on Phone B. Verify Phone B sends `PUT /api/app/conversations/{id}/read` and Phone A's tick turns `✓✓` emerald/teal colored.
4. **Cross-Platform Parity**: Repeat between Android and Web (`chat.tmadhu.me`) after applying `BACKEND_AND_WEB_SYNC_PATCH.md`.

### B. Message Notifications: Direct Reply (`RemoteInput`) & Timed Mute (`1h, 2h, 8h, 1d, Always`)
1. **Grouped Notification & Lockscreen Privacy**: Send multiple messages from Phone A to Phone B while Phone B is locked/backgrounded. Verify messages are grouped per conversation and redacted on the lockscreen when `VISIBILITY_PRIVATE` is active.
2. **Direct Reply & Idempotent Retry**: Tap **Reply** on Phone B's notification and submit text without opening the app. Verify the message posts to that exact conversation. Test disconnecting network during reply: verify the notification displays **Retry Reply** and re-submitting reuses the exact same `client_message_id` without creating duplicate messages.
3. **Timed Mute & Auto-Expiry**: Tap **Mute** on the notification (or from the in-app chat menu) and test **১ ঘণ্টা (1h), ২ ঘণ্টা (2h), ৮ ঘণ্টা (8h), ১ দিন (1d), সবসময় (Always)**. Verify message notifications stay silent while muted, messages still sync in real time, **incoming calls still ring normally**, and the chat automatically unmutes once the timer expires.

### C. WhatsApp-Style Calling, Bluetooth, In-App Mini-Card & OS PiP
1. **Lockscreen & Background Ringing**: Lock Phone B and place an audio or video call from Phone A. Verify high-priority FCM wakes Phone B, displays the `CallStyle` notification (and full-screen UI when permitted), and cancels cleanly on caller hang-up or after the 45-second TTL.
2. **Audio Output Picker & Bluetooth**: Tap the audio route button during a call to open the BottomSheet populated with Earpiece, Speaker, Wired/USB, and Bluetooth endpoints. Verify switching routes and disconnecting a Bluetooth headset falls back gracefully.
3. **In-App Mini-Card vs. OS PiP**:
   - Tap the **Minimize** button inside the call screen: verify the **In-App Floating Mini-Card** appears over the inbox/chat with working round Mic, Camera, Expand, and Hang-up controls.
   - Press the Android **Home** button (or tap the PiP icon) during an active video call: verify the Activity enters **Android OS Picture-in-Picture** keeping the same LiveKit room alive and hiding chat/account chrome.
   - Single-tap the active video feed: verify **Focus Mode** hides controls, local preview, and in-call chat while preserving any unsent in-call chat draft, and a second tap restores them.
