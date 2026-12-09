# Local load test

How many people can use the server at the same time? `run-loadtest.ps1` answers that roughly, on one Windows PC, without touching the cloud server. It starts from a fresh Windows install and ends with a report in Korean.

```powershell
# from the project folder (or the review folder)
powershell -ExecutionPolicy Bypass -File tools\loadtest\run-loadtest.ps1
```

It checks first, then acts, and is safe to run again. No administrator rights, nothing installed system-wide.

## What it does

1. **Tools**, in `%LOCALAPPDATA%\CampusHangout\loadtest\tools` (each download checked with its SHA-256):
   - JDK 21: an installed one if there is one, else Eclipse Temurin 21 (zip)
   - PostgreSQL 17.12 binaries (zip from EDB). They need the Microsoft Visual C++ 2015-2022 runtime; when a fresh Windows does not have it, the script asks before installing it (the only step that asks for administrator rights).
   - k6 2.4.0 (Grafana's load testing tool)
2. **Server jar**: `server\gradlew.bat bootJar`, skipped when the jar is newer than the sources.
3. **Test database and server**, both on 127.0.0.1 only, so Windows does not ask about the firewall:
   - PostgreSQL on port 55432, its own data folder, a random password in `loadtest\db-password.txt`
   - the server on port 18080 with the `prod` profile (8 database connections, like the cloud) and student IDs approved right away
4. **Test data** (`seed.js`): accounts `lt-user-0001@loadtest.local` and up with profiles and approved student IDs, and 40 hangouts. Created once and reused.
5. **Scenarios** at several sizes, then the report.

| Scenario | Script | What one virtual person does | Main number |
|---|---|---|---|
| browse | `browse.js` | Opens home, a hangout, the chat list, friend recommendations and My profile, 1 to 2 s apart, again and again | Response time p95 |
| chat | `chat.js` | Joins a new room of 30, keeps a WebSocket open and sends a message every 5 to 15 s | Time until a message reaches every member (the sender too), share delivered |
| signup | `signup.js` | Everyone at the same moment: sign up, log in, profile, student ID photo, home (people scanning the QR code) | Whole flow p95, share that succeeded |

Sizes: browse 10, 50, 100, 200, 300 people; chat 30, 90, 150 (rooms of 30); signup 30, 60. 45 s per browse and chat run. `-Quick`: browse 10, 50, 150; chat 30, 90; signup 30; 30 s.

## Two modes

| Mode | Server and database | Why |
|---|---|---|
| `vm` | Pinned to 2 CPU cores, `-Xmx320m -XX:+UseSerialGC -XX:ActiveProcessorCount=2`, PostgreSQL `shared_buffers=64MB max_connections=30` (the Azure VM settings in `infra/deploy/compose.yml`). k6 runs on the other cores. | An estimate for the cloud VM (Standard_B2ats_v2) |
| `pc` | No limits | What the code can do on this PC |

Default `-Mode both` runs `vm` first. About 10 minutes per mode, plus 5 to 10 minutes the first time for downloads and the build.

## Report

`Documents\CampusHangout-loadtest\<time>\`:

| File | What |
|---|---|
| `report.html` | Summary, charts and tables (opens at the end) |
| `report.md` | The same in Markdown |
| `results.json` | All numbers, one row per run |
| `console.txt` | Everything the script printed |
| `raw\` | k6 summaries and CPU and memory samples of the server and the database (every 2 s) |
| `k6\` | One k6 page per run with graphs over time |

Verdicts: browse p95 under 300 ms is "쾌적" (smooth), under 1 s "양호" (fine); chat delivery p95 under 500 ms smooth, under 1 s fine; signup flow p95 under 5 s smooth, under 10 s fine. 1 % or more errors or lost messages is flagged.

## Options

| Option | |
|---|---|
| `-Mode vm`, `-Mode pc` | Only one mode |
| `-Quick` | About 5 minutes per mode |
| `-BrowseUsers "10,100"`, `-ChatUsers "30,60"`, `-SignupUsers "20"` | Own sizes |
| `-Duration 60` | Seconds per browse and chat run |
| `-Reset` | Delete the test database first (the tools stay) |
| `-SkipBuild` | Use the last jar |
| `-KeepRunning` | Leave the test server and database running (for trying the k6 scripts by hand) |
| `-Stop` | Stop a test server and database left running |
| `-OutDir <folder>` | Where the report goes |

## Reading the numbers

- Everything runs on one PC: no internet round trip, no HTTPS, no phone network. Real phones add tens to hundreds of milliseconds.
- `vm` is an approximation: the PC's cores are usually faster than the VM's, and a B-series VM slows down to its base speed when its CPU credits run out.
- k6 itself uses CPU on the same PC. In `vm` mode it runs on other cores than the server.
- The chat delivery share counts messages sent after the first 5 s, the time everyone has to connect. People who connect later miss earlier messages and lower the share.

## Cleaning up

Everything lives in `%LOCALAPPDATA%\CampusHangout\loadtest` (tools, downloads, the test database): delete that folder to remove it all. Reports stay in `Documents\CampusHangout-loadtest`.

## Troubleshooting

| Message | What to do |
|---|---|
| Port 18080 or 55432 is in use | A test left running: `-Stop`. Otherwise another program uses the port. |
| PostgreSQL cannot start, Visual C++ runtime missing | Answer `y` to install it, or install `vc_redist.x64.exe` from Microsoft and run again |
| A download fails | School networks sometimes block GitHub or EDB downloads; try another network |
| The server did not start | `%LOCALAPPDATA%\CampusHangout\loadtest\logs\server-*.log` |

Running a scenario by hand against a server started with `-KeepRunning`:

```powershell
$k6 = "$env:LOCALAPPDATA\CampusHangout\loadtest\tools\k6\k6.exe"
& $k6 run -e VUS=20 -e DURATION=30 -e TOKENS="$env:LOCALAPPDATA\CampusHangout\loadtest\run\tokens.json" tools\loadtest\browse.js
```
