# Push notifications (Firebase Cloud Messaging)

Push notifications are optional. Without the two Firebase files below, the app and the server build and run
exactly as before; only notifications while the app is closed are missing. Neither file is ever committed
(`.gitignore` covers both).

How it works: docs/api/social.md, section 9.

## 1. Firebase project (once, by one person)

1. Open https://console.firebase.google.com and create a project (Google Analytics is not needed).
2. Add an Android app with the package name `com.campushangout.android`.
3. Download `google-services.json`.
4. Project settings -> Service accounts -> Generate new private key. This downloads a JSON key for the server.
   Treat it like a password: share it only with the person who deploys the server.

## 2. App

Put `google-services.json` into `android/app/` and build as usual. The Gradle log line
`google-services.json not found in android/app` means the build has no pushes.

Each teammate who builds the app needs the same `google-services.json` (it identifies the Firebase project;
it is not a secret like the server key, but it stays out of Git).

## 3. Server

The server reads the key file from the path in `push.fcm.credentials`.

Local server (Windows PowerShell, before starting the server in the same window):

```powershell
$env:PUSH_FCM_CREDENTIALS = Join-Path $env:LOCALAPPDATA "CampusHangout\firebase-service-account.json"
```

Cloud VM: save the key as `%LOCALAPPDATA%\CampusHangout\firebase-service-account.json` on the PC that deploys
(or pass `-FirebaseKey <path>` to `tools/deploy/azure-deploy.ps1`). The deploy uploads it to the VM only;
`deploy.sh` moves it to `secrets/firebase.json` next to `compose.yml` and sets `FIREBASE_CREDENTIALS`.

The server log says which state it is in at the first push:

- `Push notifications are on (Firebase project ...)`
- `Push notifications are off (...)`

## 4. Check

1. Two phones (or a phone and the emulator), both signed in with the build that has `google-services.json`.
2. On phone A, accept the notification question in the app guide (or My campus -> Notifications).
3. Send phone A to the home screen (the server skips users who have the app open).
4. From phone B, send a message in a shared chat, or a Knock. Phone A shows a notification; tapping it opens
   that chat (or Friends -> Knocks).
