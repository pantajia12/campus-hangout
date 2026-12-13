<p align="center">
  <img src="website/icon-192.png" width="96" height="96" alt="Campus Hangout app icon">
</p>

<h1 align="center">Campus Hangout</h1>

<p align="center">
  Meet international friends and study partners at Chung-Ang University.<br>
  중앙대 학생이 외국인 친구, 같이 공부할 친구를 만나는 앱
</p>

<p align="center">
  <a href="https://github.com/pantajia12/campus-hangout/releases/download/demo-apk/CampusHangout.apk"><img src="docs/readme/download-apk.svg" height="56" alt="Download the APK (Android 8.0 or later)"></a>
  &nbsp;
  <a href="https://campus-hangout.netlify.app/"><img src="docs/readme/open-website.svg" height="56" alt="Open the website"></a>
</p>

<p align="center">
  <b><a href="https://github.com/pantajia12/campus-hangout/releases/download/demo-apk/CampusHangout.apk">APK 바로 다운로드</a></b>
  &nbsp;|&nbsp;
  <b><a href="https://campus-hangout.netlify.app/">웹사이트</a></b>
  &nbsp;|&nbsp;
  <a href="https://github.com/pantajia12/campus-hangout/releases/tag/demo-apk">Release notes</a>
</p>

<p align="center">
  <img src="docs/readme/qr-website.svg" width="150" height="150" alt="QR code of https://campus-hangout.netlify.app/"><br>
  <sub>Scan with your phone to open the website | 휴대폰 카메라로 스캔</sub>
</p>

## Install on Android

1. On your Android phone, tap **[Download APK](https://github.com/pantajia12/campus-hangout/releases/download/demo-apk/CampusHangout.apk)** (or open the [website](https://campus-hangout.netlify.app/) and tap the download button there).
2. Open the downloaded `CampusHangout.apk`. When Android asks, allow your browser to install unknown apps; Google Play Protect may also ask you to confirm once.
3. Open Campus Hangout, sign up with your email address and a photo of your student ID card, and start exploring.

Good to know:

- Needs Android 8.0 or later. There is no iPhone version.
- The app connects to the class's cloud server by itself; there is nothing to set up.
- If the install fails, remove an older Campus Hangout from your phone first (an earlier build signed with a different key) and install again.

## What it does

Students create or join **meetup rooms** by category (date, place, capacity), chat in real time, and send **Knocks** to make friends. Only students verified by their student ID card can use the app.

- Sign-up with a student ID photo, reviewed before the account can be used; the password is typed twice and the terms, privacy policy and age (14 or older) are agreed to first
- Profile with nationality, major, languages and interests, plus an optional nickname and photo (real-name rooms always show the verified name; anonymous rooms never show photos)
- Meetup rooms by category with date, time, place and capacity; real-name or anonymous (nickname) rooms; join right away or after host approval
- Real-time group chat with unread counts, day dividers and older messages on scroll
- Knocks: a friend request with a short message; accepting it makes you friends and opens a 1:1 chat that starts with that message
- Friend recommendations scored by shared interests, shared languages and a different nationality
- Reports of a hangout, a chat message or a user, and blocking (no more Knocks or messages from that person)
- Push notifications for new messages and Knocks while the app is closed
- Korean and English, following the phone's language
- Account deletion in the app and on the web
- Admin web dashboard for student ID review, approval and rejection, with resubmission after a rejection

## Team

| Member | GitHub | Role |
|---|---|---|
| Yechan Han | [@pantajia12](https://github.com/pantajia12) | Backend (meetup rooms, chat, knocks, reports), Android (app foundation and screens) |
| Hyeonsu | [@usernamehs](https://github.com/usernamehs) | Backend (sign-up, login, student ID verification, profile) |
| Håkon Mælum | [@haakmae](https://github.com/haakmae) | Android UI (screens from Figma) |
| Jinho Park | [@czat1346](https://github.com/czat1346) | Design: made the Figma screens and design system |

## Status

Version 1.0.0 (December 2026): every planned phase is done on the server and in the app.

| Phase | What |
|---|---|
| 0 | Project skeleton, CI, team docs |
| 1 | Sign-up with student ID, login, admin review of student IDs |
| 2 | Profile, languages, interests |
| 3 | Meetup rooms: create, explore, search, join, host approval, anonymous rooms |
| 4 | Real-time group chat, My chats, unread counts |
| 5 | Knocks, friends, 1:1 chat, friend recommendations |
| 6 | Reports |
| 7 | Cloud deployment (Azure VM, HTTPS), demo data |
| 8 | Store readiness: consent at sign-up, account deletion, blocking, nickname and profile photo, push notifications |
| 9 | APK for users (release build, fixed to the cloud server), demo website with QR code, local load test |

Not in 1.0.0: room tags, photo messages, email verification, password reset.

### Load test

Measured on one PC with the cloud VM's limits (2 CPU cores, the VM's Java and database settings), without the internet in between ([how](docs/guides/demo-and-load-test.md#3-load-test-on-one-windows-pc)):

| Scenario | Result |
|---|---|
| 300 people browsing the main screens at once | 180 requests per second, 95 % answered within 3 ms |
| 150 people chatting in rooms of 30 | All 14,910 message copies delivered, 95 % within 3 ms |
| 60 people signing up at the same moment (the QR code in a class) | All succeeded, 95 % done within 3.3 s |

On a phone, network time (tens to hundreds of milliseconds) comes on top. The only failures in the whole run were refused connections in the first second of the 200 and 300 people runs, when every virtual user connected at the same instant; after that second there were none.

## Tech stack

| Area | Technology |
|---|---|
| App | Kotlin, Jetpack Compose, Material 3, Navigation Compose, OkHttp (REST and WebSocket), Firebase Cloud Messaging |
| Server | Kotlin, Spring Boot 4, JDK 21, Spring Security (JWT), Flyway |
| Database | PostgreSQL 17, Redis 7 (H2 in tests) |
| Infra | Docker Compose, Caddy (HTTPS), GitHub Actions, Azure for Students (one VM), Netlify (website), GitHub Releases (APK) |

## Repository layout

```
campus-hangout/
|-- android/   Android app            -> android/README.md
|-- server/    REST API and WebSocket -> server/README.md
|-- infra/     Docker Compose: local (infra/README.md), cloud VM (infra/deploy/)
|-- website/   demo website with the QR code page, served by Netlify (netlify.toml)
|-- docs/      team guide, API specs, roadmap, design notes, guides
|-- tools/     dev scripts (dev/), local load test (loadtest/), Figma export (figma/)
`-- .github/   CI, PR and issue templates
```

## For developers

### Run it locally

Needs JDK 21 and Docker Desktop. Details and troubleshooting: [tools/dev/README.md](tools/dev/README.md).

Windows (PowerShell), from the project folder:

```powershell
# window 1: starts PostgreSQL and Redis in Docker, then the server on port 8080 (keep it open)
powershell -ExecutionPolicy Bypass -File tools\dev\server-run.ps1

# window 2: server tests, then API checks against the running server
powershell -ExecutionPolicy Bypass -File tools\dev\server-test.ps1
powershell -ExecutionPolicy Bypass -File tools\dev\api-test-rooms.ps1
powershell -ExecutionPolicy Bypass -File tools\dev\api-test-chat.ps1
```

macOS or Linux:

```bash
cd infra && cp .env.example .env && docker compose up -d && cd ..
cd server && ./gradlew bootRun
```

The server is up when `http://localhost:8080/api/v1/ping` returns 200. Every other API needs a login token.

App: open `android/` in Android Studio and press Run. Debug builds can point at any server (the **Server** button on the login screen); the emulator reaches the local server at `10.0.2.2:8080`, a phone on USB uses `adb reverse tcp:8080 tcp:8080`. Release builds always use the cloud server. See [android/README.md](android/README.md).

### Release the APK and the website

| What | How |
|---|---|
| APK for users | `tools\dev\demo-apk-release.ps1`: release build signed with the team key (kept outside the repository), checked, and published as `CampusHangout.apk` in the release [`demo-apk`](https://github.com/pantajia12/campus-hangout/releases/tag/demo-apk). The download link above never changes. |
| Website | Netlify builds `website/` from `main` (`netlify.toml`); only pushes that change `website/` are deployed. |
| Cloud server | [infra/deploy/README.md](infra/deploy/README.md) (Azure, one command from Windows) |

Full guide: [demo page, APK release and load test](docs/guides/demo-and-load-test.md).

### Admin dashboard

The student ID review dashboard is served by the server itself at `/admin/index.html` (locally `http://localhost:8080/admin/index.html`). Log in with an account that has the `ADMIN` role; public sign-up always creates `USER` accounts. To make an admin, sign up normally, then in PostgreSQL:

```sql
UPDATE users SET role = 'ADMIN' WHERE email = 'your-admin-email@example.com';
```

Admin accounts do not need student ID approval to open the dashboard.

Student IDs are approved automatically in the local profile, and on the cloud server unless it was deployed with `-AutoApprove false`. To test manual review locally, restart the server with `STUDENT_VERIFICATION_AUTO_APPROVE=false` (PowerShell: `$env:STUDENT_VERIFICATION_AUTO_APPROVE = "false"`). For real use, keep automatic approval off, use a strong admin password, and never commit admin credentials, JWT secrets or uploaded student ID images.

## Documents

- [Team Guide](docs/team/TEAM_GUIDE.md): roles, plan, workflow, rules
- API: [conventions](docs/api/conventions.md) / [account](docs/api/account.md) / [profile](docs/api/profile.md) / [rooms, chat, knocks, reports](docs/api/social.md)
- [Roadmap](docs/ROADMAP.md) (Korean)
- [Development conventions: Git, API, code style](docs/conventions.md) (Korean)
- [Architecture, ERD, anonymous and real-name design](docs/architecture.md) (Korean)
- [Design tokens](docs/design/tokens.md) / [Figma review](docs/design/figma-review.md) (Korean)
- [Local testing before a push](docs/guides/local-testing.md) (Korean)
- [Azure for Students setup](docs/guides/azure-for-students-setup.md) (Korean)
- [Cloud deployment](infra/deploy/README.md)
- [Push notifications setup (Firebase)](docs/guides/push-notifications.md)
- [Demo script](docs/guides/demo.md) (Korean)
- [Demo page, APK release and local load test](docs/guides/demo-and-load-test.md)

---

## 한국어

중앙대학교 학생이 **관심사가 같은 외국인 친구**, **같이 공부할 친구**를 찾는 앱입니다.
카테고리별 **모임 방**(날짜, 장소, 정원)을 만들고 참여해 실시간으로 대화하고, **노크**로 친구가 됩니다. 학생증 인증을 거친 학생만 쓸 수 있습니다.

### 바로 설치하기

**[APK 바로 다운로드](https://github.com/pantajia12/campus-hangout/releases/download/demo-apk/CampusHangout.apk)** | **[웹사이트](https://campus-hangout.netlify.app/)** | [릴리스 노트](https://github.com/pantajia12/campus-hangout/releases/tag/demo-apk)

1. Android 휴대폰에서 위의 **APK 바로 다운로드**를 누르거나, 웹사이트(맨 위 QR 코드)에서 다운로드 버튼을 누릅니다.
2. 받은 `CampusHangout.apk`를 엽니다. Android가 물으면 브라우저의 "출처를 알 수 없는 앱 설치"를 허용하고, Play 프로텍트 확인 창이 뜨면 설치를 계속합니다.
3. 앱을 열고 이메일 주소와 학생증 사진으로 가입하면 됩니다.

참고:

- Android 8.0 이상에서 동작합니다. iPhone 버전은 없습니다.
- 앱은 수업용 클라우드 서버에 자동으로 연결되므로 따로 설정할 것이 없습니다.
- 설치가 되지 않으면 예전에 설치한 Campus Hangout(다른 키로 서명된 이전 빌드)을 지우고 다시 설치하세요.

### 진행 상황

버전 1.0.0 (2026년 12월): 계획한 모든 단계가 서버와 앱에서 완료되었습니다. 가입과 학생증 심사, 프로필, 모임 방, 실시간 채팅, 노크와 친구, 친구 추천, 신고와 차단, 푸시 알림, 회원 탈퇴, 클라우드 배포, 배포용 APK와 소개 웹사이트까지 끝났습니다. 1.0.0에서 빠진 것: 방 태그, 사진 메시지, 이메일 인증, 비밀번호 찾기.

부하 테스트(클라우드 VM 사양으로 제한한 PC 한 대, 네트워크 시간 제외): 동시 300명 화면 이동 시 95 %가 3 ms 안에 응답, 30명 방 5개(150명) 채팅에서 메시지 사본 14,910개 모두 전달, 60명 동시 가입 전원 성공(95 %가 3.3초 안). 실패는 200명, 300명 실행이 시작된 첫 1초에 모든 가상 사용자가 한꺼번에 접속하면서 거절된 연결뿐이었고, 그 뒤로는 없었습니다. 실제 휴대폰에서는 네트워크 시간이 더해집니다.

### 개발자용

로컬 실행은 위 영어 절의 [Run it locally](#run-it-locally) 명령을 그대로 쓰면 됩니다 (JDK 21, Docker Desktop 필요). 자세한 내용은 [tools/dev/README.md](tools/dev/README.md)와 [로컬 테스트 가이드](docs/guides/local-testing.md)에 있습니다. APK와 웹사이트 배포는 [소개 페이지, APK 릴리스, 부하 테스트 가이드](docs/guides/demo-and-load-test.md), 클라우드 서버는 [infra/deploy/README.md](infra/deploy/README.md), 시연 순서는 [시연 가이드](docs/guides/demo.md)에 있습니다.

### 문서

위 영어 절의 [Documents](#documents) 목록을 보세요. 로드맵, 개발 규칙, 아키텍처, 디자인 문서는 한국어입니다.
