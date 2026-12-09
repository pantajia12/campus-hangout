# 시연 가이드

클라우드 서버에 올린 앱으로 수업 시연을 하는 순서입니다. 휴대폰 1대와 PC의 에뮬레이터 1대로 두 사람이 대화하는 장면을 보여 줍니다.

## 하루 전 준비

1. 서버 상태 확인 (꺼져 있으면 `-Action start`)
   ```powershell
   powershell -ExecutionPolicy Bypass -File tools\deploy\azure-deploy.ps1 -Action status
   ```
2. 시연 데이터 넣기 (여러 번 실행해도 됨)
   ```powershell
   powershell -ExecutionPolicy Bypass -File tools\dev\demo-data.ps1 -BaseUrl https://<서버 주소>
   ```
   계정 목록은 `%LOCALAPPDATA%\CampusHangout\demo-accounts.txt`에 저장됩니다. 비밀번호는 모두 `Campus2026!`입니다.
3. 앱 설치: 휴대폰을 USB로 연결(USB 디버깅 켜기)하고 에뮬레이터를 켠 뒤
   ```powershell
   powershell -ExecutionPolicy Bypass -File tools\dev\android-apk.ps1
   ```
   다운로드 폴더의 `CampusHangout-demo.apk`를 다른 휴대폰에 보내서 설치해도 됩니다. 휴대폰은 인터넷(모바일 데이터나 아무 Wi-Fi)만 있으면 됩니다.
4. 로그인: 휴대폰은 **Minji Kim** (`demo.minji@cau.ac.kr`), 에뮬레이터는 **Hakon Berg** (`demo.hakon@cau.ac.kr`).
5. 청중용 QR: APK를 GitHub 릴리스에 올리고(`tools\dev\demo-apk-release.ps1`), 발표 화면에 Netlify 소개 페이지의 `/qr.html`을 띄웁니다. 자세한 내용과 부하 테스트는 [소개 페이지와 부하 테스트 가이드](demo-and-load-test.md)에 있습니다.

## 시연 순서 (약 7분)

| 순서 | 화면 | 보여 줄 것 |
|---|---|---|
| 1 | 가입 (에뮬레이터, 새 이메일) | 이메일 가입, 프로필, 학생증 사진 제출, 승인 상태 화면. 시연 서버는 바로 승인됩니다 |
| 2 | 둘러보기 (휴대폰, Minji) | 카테고리 칩, 검색, 모임 카드의 방장과 참여자 미리보기 |
| 3 | 모임 상세와 참여 | "Korean BBQ near Heukseok" 상세, 정원, 위치, 참여자 |
| 4 | 실시간 채팅 | 휴대폰과 에뮬레이터(Hakon이 참여)에서 서로 보낸 메시지가 바로 뜨는 것, 안 읽은 수 배지 |
| 5 | 승인제 모임 | Sofia의 "Korean and English language exchange": 참여 요청과 방장 승인 |
| 6 | 익명 모임 | "Hangang night walk": 닉네임으로 참여, 실명이 보이지 않는 것 |
| 7 | 친구 추천 | 친구 탭 > 추천: 공통 관심사와 언어, 맞는 정도(%) |
| 8 | 노크 | 휴대폰(Minji)의 노크 탭에 Hakon의 노크가 와 있음 > 수락 > 1:1 대화가 노크 메시지로 시작 |
| 9 | 신고 | 채팅에서 상대 이름을 눌러 메시지 신고, 모임 메뉴에서 모임 신고 |
| 10 | 마무리 | 서버는 Azure VM에서 HTTPS로 동작, Docker Compose, GitHub PR과 CI 흐름 |

## 문제가 생기면

| 증상 | 해결 |
|---|---|
| 앱이 서버에 연결하지 못함 | `azure-deploy.ps1 -Action status`, 꺼져 있으면 `-Action start` |
| 서버 오류 | `azure-deploy.ps1 -Action logs`의 내용을 팀에 보내기 |
| 클라우드를 쓸 수 없음 (네트워크 차단 등) | 로컬 서버로 시연: 설정 스크립트의 `-Step server`, `-Step android`. 휴대폰은 USB의 `adb reverse`로 PC 서버에 연결됩니다 |
| 시연 데이터를 처음 상태로 | `demo-data.ps1`을 다시 실행 (이미 있는 계정과 모임은 그대로 두고 빠진 것만 추가) |
