# Campus Hangout

An Android app for Chung-Ang University students to meet international friends and study partners.
Students create or join **meetup rooms** by category (date, place, capacity), chat in real time, and send "knocks" to make friends.
Only students verified by their student ID card can sign up.

**Team docs (English):** [Team Guide](docs/team/TEAM_GUIDE.md) / [API conventions](docs/api/conventions.md) / [Social API](docs/api/social.md)

## Team

| Member | GitHub | Role |
|---|---|---|
| Yechan Han | [@pantajia12](https://github.com/pantajia12) | Backend (meetup rooms, chat, knocks, reports), Android (app foundation and screens) |
| Hyeonsu | [@usernamehs](https://github.com/usernamehs) | Backend (sign-up, login, student ID verification, profile) |
| Håkon Mælum | [@haakmae](https://github.com/haakmae) | Android UI (screens from Figma) |
| Jinho Park | [@czat1346](https://github.com/czat1346) | Design: made the Figma screens and design system |

## Status

Deadline: December 10, 2026. Dates and owners are in the [Team Guide](docs/team/TEAM_GUIDE.md).

| Phase | What | Server | App |
|---|---|---|---|
| 0 | Project skeleton, CI, team docs | Done | Done |
| 1 | Sign-up with student ID, login | Done | Done |
| 1 | Admin review of student IDs (approve, reject) | Done | - |
| 2 | Profile, languages, interests | Done | Done |
| 3 | Meetup rooms: create, explore, search, join, host approval, anonymous rooms | Done | Done |
| 4 | Real-time group chat, My chats, unread counts | Done | Done |
| 5 | Knocks, friends, 1:1 chat | Done | Next |
| 5 | Friend recommendations | Planned | Planned |
| 6 | Reports | Planned | Planned |
| 7 | Deployment, demo data, `v1.0.0` | Planned | Planned |

Cut for this deadline (unless everything else is done): push notifications, room tags, photo messages, blocking, email verification, password reset.

## Features

- Sign-up with a student ID photo, reviewed before the account can be used
- Admin web dashboard for student ID review, approval and rejection
- Student ID resubmission after rejection, with review history preserved
- Profile with nationality, major, languages and interests
- Meetup rooms by category with date, time, place and capacity; real-name or anonymous (nickname) rooms; join right away or after host approval
- Real-time group chat with unread counts, day dividers and older messages on scroll
- Korean and English, following the phone's language
- Knocks: a friend request with a short message; accepting it makes you friends and opens a 1:1 chat that starts with that message (server done, app next)
- Coming next: friend recommendations by shared interests and languages, reports

## Tech stack

| Area | Technology |
|---|---|
| App | Kotlin, Jetpack Compose, Material 3, Navigation Compose, OkHttp (REST and WebSocket) |
| Server | Kotlin, Spring Boot 4, JDK 21, Spring Security (JWT), Flyway |
| Database | PostgreSQL 17, Redis 7 (H2 in tests) |
| Infra | Docker Compose, GitHub Actions, Azure for Students (planned for deployment) |

## Repository layout

```
campus-hangout/
|-- android/   Android app            -> android/README.md
|-- server/    REST API and WebSocket -> server/README.md
|-- infra/     Docker Compose for PostgreSQL and Redis -> infra/README.md
|-- docs/      team guide, API specs, roadmap, design notes
|-- tools/     dev scripts (tools/dev) and the Figma export tool (tools/figma)
`-- .github/   CI, PR and issue templates
```

## Run it locally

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

The server is up when `http://localhost:8080` answers. Every API needs a login token, so a plain request returns 401; that is expected.

App: open `android/` in Android Studio and press Run. The emulator reaches the server at `10.0.2.2:8080`; a phone on USB uses `adb reverse tcp:8080 tcp:8080`. See [android/README.md](android/README.md).

## Admin dashboard

The student ID review dashboard is served directly by Spring Boot.
No separate frontend setup is required.

- Local URL: http://localhost:8080/admin/index.html
- Login with an account that has the `ADMIN` role.
- Review submitted student ID images and approve or reject pending applications.
- Rejected students can resubmit their student ID through the Android app.

### Enable manual approval locally

Automatic approval is enabled by default in the local profile.
To test manual review, restart the server with automatic approval disabled.

macOS or Linux:

```bash
cd server
export STUDENT_VERIFICATION_AUTO_APPROVE=false
./gradlew bootRun
```

Windows (PowerShell):

```powershell
cd server
$env:STUDENT_VERIFICATION_AUTO_APPROVE = "false"
.\gradlew.bat bootRun
```

Keep the existing database and JWT environment settings when restarting the server.

### Create an admin account

1. Register a dedicated account using the existing sign-up API.
2. Connect to PostgreSQL using an authorized database account.
3. Assign the `ADMIN` role to the registered account:

```sql
UPDATE users
SET role = 'ADMIN'
WHERE email = 'your-admin-email@example.com';
```

4. Log in to the admin dashboard using the registered credentials.

Admin accounts do not require student ID approval to access the admin dashboard.
Public sign-up always creates accounts with the `USER` role.

### Deployment and security

- Keep automatic approval disabled in production.
- Use HTTPS and a strong, unique admin password.
- Do not commit admin credentials, JWT secrets or uploaded student ID images.
- Configure persistent, private storage for uploaded student ID images.
- Do not expose the upload directory as a public static resource.
- Local database records and uploaded images are not transferred through Git.

## Documents

- [Team Guide](docs/team/TEAM_GUIDE.md): roles, two-week plan, workflow, rules
- API: [conventions](docs/api/conventions.md) / [account](docs/api/account.md) / [profile](docs/api/profile.md) / [rooms, chat, knocks, reports](docs/api/social.md)
- [Roadmap](docs/ROADMAP.md) (Korean)
- [Development conventions: Git, API, code style](docs/conventions.md) (Korean)
- [Architecture, ERD, anonymous and real-name design](docs/architecture.md) (Korean)
- [Design tokens](docs/design/tokens.md) / [Figma review](docs/design/figma-review.md) (Korean)
- [Local testing before a push](docs/guides/local-testing.md) (Korean)
- [Azure for Students setup](docs/guides/azure-for-students-setup.md) (Korean)

---

## 한국어

중앙대학교 학생이 **관심사가 같은 외국인 친구**, **같이 공부할 친구**를 찾는 앱입니다.
카카오톡 오픈채팅처럼 카테고리별 **모임 방**(날짜, 장소, 정원)을 만들고 참여해 대화하고, "노크"로 친구가 됩니다.
학생증 인증을 거친 학생만 가입할 수 있습니다.

### 진행 상황

마감은 2026년 12월 10일입니다. 날짜별 담당은 [Team Guide](docs/team/TEAM_GUIDE.md)에 있습니다.

| Phase | 내용 | 서버 | 앱 |
|---|---|---|---|
| 0 | 프로젝트 뼈대, CI, 팀 문서 | 완료 | 완료 |
| 1 | 학생증으로 가입, 로그인 | 완료 | 완료 |
| 1 | 관리자 학생증 심사 (승인, 반려) | 완료 | - |
| 2 | 프로필, 사용 언어, 관심사 | 완료 | 완료 |
| 3 | 모임 방: 만들기, 둘러보기, 검색, 참여, 방장 승인, 익명방 | 완료 | 완료 |
| 4 | 실시간 그룹 채팅, 내 채팅, 안 읽은 수 | 완료 | 완료 |
| 5 | 노크, 친구, 1:1 대화 | 완료 | 다음 |
| 5 | 친구 추천 | 예정 | 예정 |
| 6 | 신고 | 예정 | 예정 |
| 7 | 배포, 시연 데이터, `v1.0.0` | 예정 | 예정 |

이번 마감에서 빼는 것(다른 것이 모두 끝나면 다시 검토): 푸시 알림, 방 태그, 사진 메시지, 차단, 이메일 인증, 비밀번호 찾기.

### 로컬에서 실행

JDK 21과 Docker Desktop이 필요합니다. Windows에서는 위 영어 절의 PowerShell 명령을 그대로 쓰면 됩니다. 자세한 내용은 [tools/dev/README.md](tools/dev/README.md)와 [로컬 테스트 가이드](docs/guides/local-testing.md)에 있습니다.

서버가 켜졌는지는 `http://localhost:8080`이 응답하는지로 봅니다. 모든 API가 로그인 토큰을 요구하므로 토큰 없이 부르면 401이 오는 것이 정상입니다.

### 문서

위 영어 절의 [Documents](#documents) 목록을 보세요. 로드맵, 개발 규칙, 아키텍처, 디자인 문서는 한국어입니다.
