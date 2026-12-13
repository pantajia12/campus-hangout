# android

The Campus Hangout app: Kotlin + Jetpack Compose.

## Run

1. In Android Studio, open the **`android/` folder** (not the repository root).
2. Wait for Gradle Sync to finish. The first sync downloads dependencies and takes a few minutes.
3. Start the server (see "Server address" below), pick an emulator (API 26+) or a phone, and press Run.

From the command line:

```bash
cd android
./gradlew testDebugUnitTest   # unit tests
./gradlew lintDebug           # lint (missing Korean or English strings fail here)
./gradlew assembleDebug       # debug APK
```

## Server address

Debug builds can talk to any server without a rebuild. The address is chosen in this order:

1. The address saved in the app: the **Server** button on the login screen, or **My campus > Server address**.
2. `campus.apiBaseUrl` in `android/local.properties` (not committed), for example `campus.apiBaseUrl=http://192.168.0.12:8080/`.
3. The default `http://10.0.2.2:8080/`, which is the host PC as seen from the Android emulator.

| Where the app runs | Address |
|---|---|
| Android emulator | `10.0.2.2:8080` |
| Phone on the same Wi-Fi as the PC | The PC's address that `tools/dev/server-run.ps1` prints, for example `192.168.0.12:8080`. Run `tools/dev/allow-phone-access.ps1` once (it asks for administrator rights) so Windows Firewall lets the phone in. |
| Phone on a USB cable (PC without Wi-Fi) | Run `adb reverse tcp:8080 tcp:8080` once per connection, then choose **Use a USB cable** (`127.0.0.1:8080`). |
| Deployed server | Its `https://` address |

Plain `http://` is allowed only in debug builds. Release builds need `https://`.

**Release builds** (the APK people download, `assembleRelease`) always use `campus.releaseApiBaseUrl` in `android/gradle.properties`, the cloud server. They have no server button or row, ignore an address saved by a debug build, are not debuggable and log no requests. The signing key stays outside the repository; [`tools/dev/demo-apk-release.ps1`](../tools/dev/demo-apk-release.ps1) creates it once, builds, checks and publishes the APK (see [the demo guide](../docs/guides/demo-and-load-test.md)).

Locally the server approves student IDs automatically, so a new account reaches the main tabs right after the photo upload.

## Code layout

```
com.campushangout.android
|-- CampusHangoutApplication   creates AppContainer and checks the saved login
|-- MainActivity               provides AppContainer to Compose and shows AppRoot
|-- di/AppContainer            manual dependency injection: one instance of each long-lived object
|-- core/
|   |-- network/               ApiResult, the envelope, OkHttp/Retrofit setup, ServerConfig
|   |-- session/               SessionManager (login state machine) and SessionStore (DataStore)
|   |-- model/                 JSON models, shaped like docs/api
|   `-- ui/                    UiText (error text), formatting helpers
|-- data/<area>/               <Area>Api (Retrofit) + <Area>Repository (returns ApiResult)
|-- designsystem/              Figma design system: theme (colors, Inter, shapes) and shared Ch* components
|-- navigation/                bottom tabs and the main NavHost
|-- ui/                        AppRoot (which screen for which session state), CampusHangoutApp (tabs)
`-- feature/<area>/            <Name>Screen + <Name>ViewModel per screen
```

Sign-up journey, decided by `SessionState` in `ui/AppRoot.kt`:

```
Loading -> SignedOut (login / create account)
        -> NeedsProfile -> NeedsStudentId -> PendingApproval -> Active (main tabs)
        -> Offline (saved login, but the server does not answer)
```

### Design

- Screens follow the Figma file (account flow A01-A27, service screens 01-39). Use `MaterialTheme` roles and `ChTheme.colors`; never hard-code colors.
- Colors come from the team palette (coolors.co/2155a4-8ba5cd-c0cde1-f5f5f5-bebebe-878787-191919-d72638), see `designsystem/theme/Color.kt` and `docs/design/tokens.md`. CAU Blue is for the main action of a screen; selections are Ink and quiet surfaces gray, so the app does not feel cold; red marks what is new (badges, received Knocks). Supporting text uses `#5E5E5E`, a darker step of `#878787`, because `#878787` is too light to read as small text.
- Build screens from `designsystem/component`: `ChButton` (Primary, Secondary, Tonal, Text, Danger), `ChTextField` (label above), `ChChip`, `ChBadge`, `ChAvatar`, `ChDialog`, `ChStatusPage`, `ChEmptyState`, `ChTopAppBar`.
- Screens with text input put `Modifier.clearFocusOnTap()` on their scrolling container, so tapping empty space closes the keyboard (chat, forms, search). Submitting a form also clears focus.
- Text in the app uses keyboard characters only: no emoji, middle dots or curly quotes (team decision).
- Icons are the Figma set as vector drawables (`res/drawable/ic_ch_*`, see `ChIcons`). The launcher icon and `logo_campus_hangout` come from the Campus Hangout logo.
- Fonts: Inter (SIL Open Font License, `app/src/main/assets/licenses/Inter-OFL.txt`), subset to Latin. Korean uses the system font.
- Meetup times are always shown in Korea time (`MEETUP_ZONE`), as in Figma ("Time (KST)"). Chat times follow the phone's clock.

### Live updates (group chat)

- `data/chat/ChatSocket` keeps one WebSocket to `/ws` (docs/api/social.md, section 5) while an approved user has the app on screen. It is closed in the background and reopened when the server address changes (`ui/CampusHangoutApp.kt`).
- It uses the app's OkHttp client, so the server address and the token are added like on every REST call, and a rejected token signs the user out the same way. Lost connections are retried with a growing pause (1 s up to 30 s).
- The server only sends. Messages are sent with `ChatRepository.send` (REST). Screens collect `ChatSocket.events` and reload what they show after a reconnect, because missed events are not replayed.
- The Chats tab badge is `ChatRepository.unreadTotal`; the Friends tab badge is `FriendRepository.newKnocks` (Knocks waiting for an answer, refreshed on `KNOCK_RECEIVED`).

### Friends and Knocks

- `feature/friends`: Recommended (scored by the server), Friends and Knocks (received and sent) on one screen, and the Knock sheet. Accepting a Knock opens the new 1:1 chat.
- A 1:1 chat is a room of type `DIRECT`. It uses the same chat screen; it has no room details, so the title and color come from My chats and the room menu is hidden.

### Rules

- Screens call repositories through a ViewModel. Repositories return `ApiResult`; screens decide what to show from `Failure.code`, never from the message text.
- Every user-visible text is a string resource in **both** `values/strings.xml` (English) and `values-ko/strings.xml` (Korean) with the same keys. Lint fails otherwise.
- Values from the server that look like enums (`status`, `mode`, ...) stay `String` so a new value never crashes the app.
- Never hard-code a server address in code. Use `ServerConfig`.

## Versions

| Item | Version |
|---|---|
| minSdk / targetSdk | 26 / 36 |
| Kotlin | 2.3.21 |
| Android Gradle Plugin | 8.13.0 |
| Compose BOM | 2025.10.00 |
| Retrofit / OkHttp | 2.11.0 / 4.12.0 |

Even if Android Studio suggests an AGP upgrade, do not upgrade during a phase. Versions are raised together at the end of a phase.
