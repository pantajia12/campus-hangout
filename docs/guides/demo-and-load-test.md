# Demo page, QR code and local load test

For the class presentation: people in the room scan a QR code on the slide, land on a short page about the app and download the APK. Separately, a load test on one Windows PC gives rough numbers for "how many people at once" to put on a slide.

| Piece | Where it lives | How it gets there |
|---|---|---|
| Demo page and QR page | `website/`, served by Netlify | Netlify builds from this repository (`netlify.toml`) |
| APK | `CampusHangout.apk` in the GitHub release `demo-apk` | `tools\dev\demo-apk-release.ps1` |
| API used by the app | The Azure VM (`infra/deploy`) | Unchanged |
| Load test | The PC that runs it | `tools\loadtest\run-loadtest.ps1` |

## 1. The APK on GitHub Releases

The APK people download is a **release build**: signed with the team's release key, always connected to the cloud server (`campus.releaseApiBaseUrl` in `android/gradle.properties`), with no server setting, no request logging and not debuggable. Debug builds keep the server setting for testers.

On a PC without Android Studio, install the SDK once (portable, no administrator rights; it asks before accepting the Android SDK licenses):

```powershell
powershell -ExecutionPolicy Bypass -File tools\dev\android-sdk.ps1
```

For push notifications, put `google-services.json` from the Firebase console (Project settings > Your apps > `com.campushangout.android`) in `android/app/` (never committed; see [push notifications](push-notifications.md)). Then build and publish (the cloud server must be running):

```powershell
powershell -ExecutionPolicy Bypass -File tools\dev\demo-apk-release.ps1
```

It checks the server and the push file (`-NoPush` builds without notifications), creates the release key the first time after asking, builds `assembleRelease`, checks that the APK is signed and not debuggable, signs in to GitHub through the browser the first time (portable GitHub CLI if none is installed), asks before publishing, and creates or updates the pre-release `demo-apk`. The download link never changes:

`https://github.com/pantajia12/campus-hangout/releases/download/demo-apk/CampusHangout.apk`

The release key lives in `%LOCALAPPDATA%\CampusHangout\signing` (a PKCS12 file and `signing.properties` with its password). **Keep a copy outside the PC and never commit it**: an APK signed with another key cannot update the installed app, so people would have to remove it first. To build on another PC, copy that folder there first.

Notes:
- The release notes say `Push notifications: on` or `off`, and the demo page hides the notification feature when it is off.
- A phone with a debug APK (signed with a PC's debug key) must remove it before installing the release APK; the page says so.

## 2. The demo page on Netlify

The site: **https://campus-hangout.netlify.app/** (QR page: https://campus-hangout.netlify.app/qr.html).

`website/` is plain HTML (no build step). `netlify.toml` sets it as the base directory, so Netlify deploys only when `website/` changes. That matters on the free plan: 300 credits a month, and each production deploy costs 15.

| URL | What |
|---|---|
| `/` | What the app does (Korean and English, switched with the button at the top right), how to install it, the APK button with version, size and date read from the release |
| `/qr.html` | A large QR code of the page for the projector (F11 for full screen). The button at the bottom right, shown while the mouse moves, saves a 1920x1080 slide PNG |
| `/apk` | Short link to the APK |
| `/legal/*` | Redirects to the terms, privacy policy and account deletion pages on the API server |

The page asks the GitHub API for the release details. GitHub allows 60 such requests an hour per network address; when the limit is reached the button still works and only the version line is missing.

Setting up the Netlify project (once, in the browser):

1. Sign in at [app.netlify.com](https://app.netlify.com) with GitHub.
2. Add new project > Import an existing project > GitHub > `pantajia12/campus-hangout`.
3. Branch to deploy: `main` once this is merged; before that, `feat/demo-site-loadtest`. The build settings come from `netlify.toml` (base directory `website`, no build command).
4. Deploy. New projects start private: after the first successful deploy, use **Make public**, and rename the project there to get a readable address such as `campus-hangout.netlify.app`.
5. If the branch to deploy was the feature branch, switch it to `main` after the merge: Project configuration > Build & deploy > Continuous deployment > Branches and deploy contexts.

Before the presentation, scan the QR code on the projector from the back of the room with two phones on mobile data, and install the APK once.

## 3. Load test on one Windows PC

Never point load at the cloud server: it is a small free-tier VM shared by the demo, and B-series VMs slow down once their CPU credits are used up. The load test runs the same server jar with the same settings on your PC instead.

```powershell
# from the project folder (any Windows 10 1803 or newer, or Windows 11; no admin rights needed)
powershell -ExecutionPolicy Bypass -File tools\loadtest\run-loadtest.ps1
```

On a PC without Git: download the repository ZIP from GitHub (Code > Download ZIP), unpack it, open PowerShell in that folder and run the same command. The script downloads everything else it needs. Details, options and troubleshooting: [tools/loadtest/README.md](../../tools/loadtest/README.md).

It takes about 20 minutes for both modes (`-Quick`: about 10), plus 5 to 10 minutes the first time. Close heavy programs while it runs; the numbers depend on the PC.

### What to put on the slide

From `report.html` (summary at the top), for the `vm` mode, which approximates the cloud VM:

- **browse**: the largest number of people with p95 under 1 s and no errors ("N people using the app at once, 95 % of screens in X ms")
- **chat**: delivery share and delivery p95 at the largest size ("150 people chatting in rooms of 30, every message delivered within X ms")
- **signup**: the largest size where everyone succeeded and the whole flow p95 ("N people signing up at the same moment from the QR code, all done within X s")

Mention the limits next to the numbers: measured on one PC without the internet in between, so a phone adds tens to hundreds of milliseconds; the `vm` mode only approximates the VM.
