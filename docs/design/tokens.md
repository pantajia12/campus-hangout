# 디자인 토큰

Figma와 앱 코드가 같은 값을 쓰도록 여기서 관리합니다.
코드 위치: `android/app/src/main/java/com/campushangout/android/designsystem/theme/`

## 색 (Color.kt)

팀이 고른 팔레트(coolors.co/2155a4-8ba5cd-c0cde1-f5f5f5-bebebe-878787-191919-d72638)만 씁니다.
파란색만 쓰면 차가워 보여서, 파란색은 주요 동작과 브랜드에 아끼고 선택 상태와 배경은 무채색, 새로운 것과 사람 관련 강조는 빨간색으로 나눴습니다.

| 토큰 | 값 | 쓰임 |
|---|---|---|
| CauBlue | `#2155A4` | primary - 화면의 주요 버튼, 링크, 선택된 탭 아이콘, 내 말풍선 |
| BlueGray | `#8BA5CD` | 아바타 색 하나 |
| LightBlue | `#C0CDE1` | primaryContainer - 조용한 파란 배경 (적게 씀) |
| Background | `#F5F5F5` | 앱 배경, secondaryContainer - 탭 알약, 보조 버튼, 안내 상자, 배지 |
| Gray300 | `#BEBEBE` | 구분선, 카드 테두리, 보조 버튼 테두리 |
| Gray500 | `#878787` | 입력창 테두리, 비활성 텍스트 |
| Gray700 | `#5E5E5E` | 보조 텍스트 (Gray500은 작은 글자에 대비가 부족해서 한 단계 진하게) |
| Ink | `#191919` | 본문, secondary - 선택된 칩, 선택지, 세그먼트 |
| Red | `#D72638` | error, 위험한 동작(나가기, 취소), tertiary - 안 읽은 수와 새 노크 배지, 아바타 색 하나 |
| RedLight | `#FBE9EB` | 오류 배경, 받은 노크 메시지와 추천 점수 배지 배경 |

역할 정리
- 파란색: 한 화면에 주요 동작 하나 (만들기, 참여, 노크 보내기). 선택 상태에는 쓰지 않습니다.
- 무채색: 선택된 칩과 세그먼트는 Ink, 탭 알약과 보조 버튼은 Background.
- 빨간색: 새로운 것(배지)과 사람 관련 강조(받은 노크, 추천 점수). 위험한 동작 버튼은 확인 창에서만 씁니다.
- 아바타 4색: CauBlue, Red, BlueGray, Ink. 사람 목록이 한 가지 색으로만 보이지 않게 합니다.

규칙
- 화면 코드에서는 토큰을 직접 쓰지 않고 `MaterialTheme.colorScheme.primary`나 `ChTheme.colors.badge`처럼 **역할**로 접근합니다.
- Material 역할에 없는 것(배지, 선택, 따뜻한 강조)은 `ChTheme.colors`에 있습니다.
- 브랜드 색을 지키기 위해 Android 12+ 동적 색상은 쓰지 않고, Figma처럼 라이트 테마만 씁니다.

## 간격 (Spacing.kt)

| 토큰 | 값 |
|---|---|
| xxs | 2dp |
| xs | 4dp |
| sm | 8dp |
| md | 12dp |
| lg | 16dp (화면 좌우 기본 여백) |
| xl | 24dp |
| xxl | 32dp |

## 모서리 (Shape.kt)

| 토큰 | 값 | 예시 |
|---|---|---|
| extraSmall | 4dp | 배지 |
| small | 8dp | 칩, 작은 버튼 |
| medium | 12dp | 카드, 입력창 |
| large | 16dp | 바텀시트, 말풍선 |
| extraLarge | 24dp | 다이얼로그 |

## 글꼴 (Type.kt)

- 지금은 Material 3 기본 크기를 쓰고, 제목(titleLarge, titleMedium) 굵기만 키웠습니다.
- Phase 7에서 한글 가독성이 좋은 글꼴(예: Pretendard)을 적용할 예정입니다.

## 공통 컴포넌트

| 컴포넌트 | 설명 |
|---|---|
| `ChTopAppBar` | 화면 상단 바 |
| `EmptyState` | 데이터가 없을 때 아이콘 + 제목 + 설명 |

새 공통 컴포넌트는 `designsystem/component/`에 `Ch`(Campus Hangout) 접두어를 붙여 추가합니다. 예: `ChButton`, `ChProfileCard`
