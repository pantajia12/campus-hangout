# Profile API 구현 문서

Campus Hangout 백엔드의 사용자 프로필 및 언어·관심사 관련 기능 구현 내용을 정리한 문서입니다.

## 1. 구현 기능

- 사용자 프로필 생성·조회·부분 수정
- 언어 및 관심사 목록 조회
- 입력값 및 참조 ID 유효성 검사
- 학생증 인증 상태에 따른 접근 권한 제어

### API 목록

| Method | Endpoint | 설명 | 인증 |
|---|---|---|---|
| POST | `/api/v1/users/me/profile` | 프로필 생성 | JWT |
| GET | `/api/v1/users/me` | 내 프로필 조회 | JWT |
| PATCH | `/api/v1/users/me/profile` | 프로필 수정 | JWT + 학생증 승인 |
| GET | `/api/v1/languages` | 언어 목록 조회 | 불필요 |
| GET | `/api/v1/interests` | 관심사 목록 조회 | 불필요 |
| POST | `/api/v1/users/me/profile/photo` | Upload profile photo (multipart `file`) | JWT + 학생증 승인 |
| DELETE | `/api/v1/users/me/profile/photo` | Remove profile photo | JWT + 학생증 승인 |
| GET | `/api/v1/users/{userId}/photo` | Someone's photo (the `photoUrl` in responses) | JWT + 학생증 승인 |

## 2. 주요 구현 사항

### 2.1 프로필 생성 및 조회

- 최초 프로필 생성 시 이름·국적·전공·언어 등록
- 필수 입력값 및 언어 ID 유효성 검사
- 중복 프로필 생성 방지
- 프로필 미생성 시 조회 응답의 `profile`은 `null`
- 초기값: `bio = null`, `color = 1`, `interestIds = []`

### 2.2 프로필 수정

- 수정 가능 항목: `bio`, `color`, `interestIds`, `nickname`
- 학생증 승인 사용자(`verified = true`)만 수정 가능
- PATCH 방식으로 전달된 필드만 수정
- `bio: null` → 자기소개 삭제
- `interestIds: []` → 관심사 전체 해제
- 이름·국적·전공·언어 수정 불가
- 색상 범위(1~4) 및 관심사 ID 검증

### 2.2.1 Nickname and photo (added in release/v1.0)

- `nickname`: 2-20 characters after trimming, no control characters; `null` or `""` removes it (`PROFILE_INVALID_NICKNAME` otherwise). The verified `name` never changes.
- Where each name is shown: docs/api/social.md, "Which name is shown where" (real-name rooms always use `name`; Knocks, friends and 1:1 chats use the nickname when set; anonymous rooms use only room nicknames).
- Photo: JPEG or PNG (checked by the file's first bytes), up to 5 MB (`PROFILE_PHOTO_INVALID`, `PROFILE_PHOTO_TOO_LARGE`). The app shrinks photos to 720 px JPEG first. Stored under `profile.photo-directory` (prod: `uploads/profile-photos`, in the `uploads` volume) with a random key; the old file is deleted after the commit.
- Responses (`GET /users/me`, `PATCH`, photo upload/remove) carry `profile.nickname` and `profile.photoUrl` (`/api/v1/users/{id}/photo?v=<first 8 characters of the key>`).
- `GET /api/v1/users/{userId}/photo` answers `PROFILE_PHOTO_NOT_FOUND` (404) when there is no photo or the user is not approved. `Cache-Control: private, max-age=30 days`; the `?v=` part changes with each new photo.

### 2.3 언어 및 관심사

- `languages`, `interests` 테이블에서 목록 조회
- ID 기준 오름차순 반환
- Flyway 초기 데이터: 언어 4개, 관심사 14개
- `user_languages`, `user_interests`로 사용자별 선택 항목 관리

### 2.4 학생증 인증 연계

- 회원가입 → 로그인 → 프로필 생성 → 학생증 제출 순서
- 프로필 미생성 상태에서 학생증 제출 시 `409 Conflict` (`VERIFY_PROFILE_REQUIRED`)
- 학생증 승인 전에도 프로필 생성·조회 가능
- 미승인 사용자의 프로필 수정 요청은 `403 Forbidden` (`VERIFY_NOT_APPROVED`)

### 2.5 오류 코드

| 오류 코드 | HTTP 상태 | 설명 |
|---|---|---|
| `PROFILE_USER_NOT_FOUND` | 404 | 사용자 조회 실패 |
| `PROFILE_NOT_FOUND` | 404 | 프로필 조회 실패 |
| `PROFILE_ALREADY_EXISTS` | 409 | 프로필 중복 생성 |
| `PROFILE_LANGUAGE_REQUIRED` | 400 | 언어 선택 필요 |
| `PROFILE_INVALID_LANGUAGE` | 400 | 존재하지 않는 언어 ID |
| `PROFILE_INVALID_BODY` | 400 | 잘못된 요청 본문 |
| `PROFILE_INVALID_FIELD` | 400 | 수정 불가능한 필드 |
| `PROFILE_INVALID_BIO` | 400 | 잘못된 자기소개 형식 |
| `PROFILE_INVALID_COLOR` | 400 | 잘못된 색상 값 |
| `PROFILE_INVALID_INTEREST_IDS` | 400 | 잘못된 관심사 ID 배열 형식 |
| `PROFILE_INVALID_INTEREST` | 400 | 존재하지 않는 관심사 ID |
| `PROFILE_INVALID_NICKNAME` | 400 | Nickname too short/long or with control characters |
| `PROFILE_PHOTO_INVALID` | 400 | Not a JPEG or PNG |
| `PROFILE_PHOTO_TOO_LARGE` | 400 | Photo over 5 MB |
| `PROFILE_PHOTO_NOT_FOUND` | 404 | No photo, or the user is not approved |
| `VERIFY_NOT_APPROVED` | 403 | 학생증 미승인 |
| `UNAUTHORIZED` | 401 | JWT 누락 또는 인증 실패 |
| `INVALID_INPUT` | 400 | 요청 데이터 유효성 검사 실패 |

프론트엔드는 서버 메시지가 아닌 오류 코드를 기준으로 처리합니다.

## 3. 데이터베이스

| 테이블 | 역할 |
|---|---|
| `user_profiles` | 사용자 프로필 |
| `languages` | 언어 목록 |
| `user_languages` | 사용자별 언어 |
| `interests` | 관심사 목록 |
| `user_interests` | 사용자별 관심사 |

**마이그레이션**

- `V3__create_user_profiles.sql`: 프로필·언어·관심사 관련 테이블 및 언어 초기 데이터
- `V4__seed_interests.sql`: 관심사 초기 데이터

## 4. 테스트

프로필 생성·조회·수정, 입력값 검증, 중복 요청, 부분 수정, 학생증 승인 여부에 따른 접근 제어를 테스트했습니다.

```bash
./gradlew clean test
```

**전체 백엔드 테스트 통과 (2026-12-01)**

## 5. 향후 작업

- 관리자 학생증 승인·반려 API
- 반려된 학생증 재제출
- 다른 사용자의 공개 프로필 조회
- 친구 추천에 필요한 사용자 데이터 제공
- 프론트엔드 연동 검증

## 6. API 명세서

프론트엔드용 요청·응답 JSON, 오류 코드 및 상세 사용 방법은 별도 **Notion API Specification**에서 관리합니다.
