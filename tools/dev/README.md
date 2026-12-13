# Local development scripts (Windows PowerShell)

Run them from anywhere inside the project. They find the project folder, JDK 21 and Docker Desktop
by themselves, so they work on every team member's PC without editing paths.

| Script | What it does |
|---|---|
| `server-test.ps1` | Runs all server tests with JDK 21. On failure it prints the failing tests (or tells you it did not compile). |
| `server-run.ps1` | Starts Docker Desktop if needed, starts PostgreSQL + Redis, prints the addresses for the emulator and phones, runs the server. |
| `api-test-account.ps1` | 16 checks of the account/profile API against a running server (ping is public: 200 without a token). |
| `api-test-rooms.ps1` | Meetup rooms API checks against a running server (creates 4 approved test users). |
| `api-test-chat.ps1` | Group chat checks against a running server: REST sending, unread counts, paging, read-only rooms, and messages arriving on the WebSocket (creates 3 approved test users). |
| `api-test-knocks.ps1` | Knock checks against a running server: sending, the rules, decline and cancel, accept, `KNOCK_*` events on the WebSocket, the friends list, the 1:1 chat and recommendations (creates 3 approved test users). |
| `demo-data.ps1` | Demo students, hangouts, chats, friends and waiting Knocks for a class demo (`-BaseUrl` of the cloud server). Safe to run again. |
| `android-apk.ps1` | Builds the app for a given server (default: the deployed one), copies `CampusHangout-demo.apk` to Downloads and installs it on connected devices. |
| `android-sdk.ps1` | Installs JDK 21 and the Android SDK without Android Studio or administrator rights (portable, in `%LOCALAPPDATA%`), so `android-apk.ps1` works on a fresh PC. Asks before accepting the Android SDK licenses. |
| `demo-apk-release.ps1` | Builds the APK for users (release build, signed with the team key kept outside the repository, always the cloud server, push when `google-services.json` is there) and publishes it as `CampusHangout.apk` in the GitHub release `demo-apk`, where the demo page (`website/`) links. Creates the key once after asking, checks the signature, gets a portable GitHub CLI if needed and asks before publishing. |
| `allow-phone-access.ps1` | Adds a Windows Firewall rule so phones on the same Wi-Fi can reach the dev server (asks for admin rights). `-Remove` deletes it. |

## Usage

```powershell
# from the project folder
powershell -ExecutionPolicy Bypass -File tools\dev\server-test.ps1

# window 1: the server (keep it open)
powershell -ExecutionPolicy Bypass -File tools\dev\server-run.ps1

# window 2: checks against the running server
powershell -ExecutionPolicy Bypass -File tools\dev\api-test-account.ps1
powershell -ExecutionPolicy Bypass -File tools\dev\api-test-rooms.ps1
powershell -ExecutionPolicy Bypass -File tools\dev\api-test-chat.ps1
powershell -ExecutionPolicy Bypass -File tools\dev\api-test-knocks.ps1
```

`-ExecutionPolicy Bypass` applies only to that one command; it does not change your PC's settings.

## Finding JDK 21

The scripts check, in this order: `CAMPUS_JAVA_HOME`, `JAVA_HOME`, the usual install folders
(Eclipse Adoptium, Oracle Java, Microsoft, Zulu, Corretto, BellSoft, IntelliJ's `.jdks`),
Android Studio's bundled JDK (`jbr`), and `java` on the PATH. The first one that is **version 21** is used.
If none is found, install Eclipse Temurin 21 from https://adoptium.net.

## Testing against another server

The API checks accept `-BaseUrl`, e.g. `-BaseUrl http://192.168.0.12:8080`.
They need a server where student IDs are approved automatically (the local profile does that).
