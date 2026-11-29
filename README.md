# ⛽ 스마트 오일 (Smart Oil) — Android 앱

> **리터당 최저가가 아닌, 내 차 기준 실주유비가 가장 낮은 주유소를 찾아 주는 내비게이션 앱**

주유소를 고를 때 보통은 리터당 가격만 봅니다. 하지만 싼 주유소까지 돌아가는 데 드는 기름값,
내가 가진 카드의 할인까지 따지면 결과가 달라집니다.
스마트 오일은 **목적지로 가는 경로 위에서** 우회 이동비와 카드 할인까지 계산해
실제로 가장 이득인 주유소를 추천하고, **앱 안의 카카오내비 길안내에 바로 경유지로 추가**합니다.

이 저장소는 스마트 오일의 **Android 프론트엔드(클라이언트)** 입니다.
주유소 데이터 수집과 추천 계산은 백엔드 서버(Node.js, Railway)가 맡습니다.

---

## 주요 기능

| 화면 | 기능 |
| --- | --- |
| **시작** | 카카오 로그인 (개발 빌드에서는 테스트 계정 로그인) |
| **홈** | 목적지 검색 → 현재 위치 기준으로 경로상 실주유비 1위 주유소 추천 → 경유지로 추가하고 안내 |
| **비교** | 1~5위 주유소 비교, 계산 과정(주유비 · 우회 이동비 · 카드 할인) 공개 |
| **기록** | 주유량과 주행거리를 기록하면 실제 연비로 자동 보정, 월별 절감액 |
| **내 차** | 유종, 공인연비, 주유 방식(주유량 고정 / 금액 고정), 보유 할인카드 선택 |
| **앱 내 길안내** | 카카오내비 화면 + 위쪽 프로필 · 추천 배너. 주행 중 `주유소 찾기` → `경유지 추가` **2번 터치** |

### 이렇게 계산해요

주유 방식에 따라 기준이 다릅니다.

- **주유량 고정** (예: 30L 넣기) → **실주유비가 가장 낮은 순**
  ```
  실주유비 = 주유량 × 단가 + 우회 이동비 − 카드 할인
  ```
- **금액 고정** (예: 5만 원 넣기) → **실제로 넣을 수 있는 기름이 가장 많은 순**
  ```
  확보 주유량 = (주유 금액 − 우회 이동비 + 카드 할인) ÷ 단가
  ```
- 공통: `우회 이동비 = 우회 거리(km) ÷ 내 차 연비 × 단가`
- 내 차 연비는 주유 기록이 쌓이면 **최근 5회 가중 이동평균**으로 자동 보정됩니다.

### 서버가 느리거나 응답이 없을 때
- 같은 목적지로 **30분 이내에 받은 추천이 있으면** 그 결과를 대신 보여 줍니다.
- 없으면 오류만 알리고 **길안내는 그대로 계속**합니다.
- 서버가 경로 API 대신 직선거리로 계산한 경우(`isFallbackApplied`)에는 화면에 안내 문구를 띄웁니다.

---

## 기술 스택

| 구분 | 사용 기술 |
| --- | --- |
| 언어 · UI | Kotlin, Jetpack Compose (Material 3) |
| 길안내 | 카카오모빌리티 내비 SDK `knsdk_ui 1.9.4` |
| 로그인 | 카카오 로그인 SDK `v2-user 2.11.1` |
| 위치 · 검색 | Google Play Services Location, 카카오 로컬 키워드 검색 API |
| 서버 통신 | `HttpURLConnection` + `org.json` (외부 네트워크 라이브러리 없음), JWT Bearer 인증 |
| 빌드 | Gradle Kotlin DSL, minSdk 24 / targetSdk 37 |

> 카카오 로그인 SDK는 **반드시 2.11.1**을 써야 합니다. 내비 SDK 1.9.4가 이 버전의 공통 라이브러리를 쓰기 때문에,
> 더 높은 버전을 넣으면 앱이 길안내 준비 단계에서 꺼집니다(`NoSuchMethodError: getKAHeader`).

---

## 시작하기

### 1. 준비물
- Android Studio (최신 버전)
- [카카오 디벨로퍼스](https://developers.kakao.com)에 등록한 앱
  - **플랫폼 → Android**: 패키지명 `com.example.smartoil`, 내 PC의 디버그 키 해시 등록
  - **카카오 로그인**: 사용 설정 ON, 동의항목에서 **닉네임** 설정
  - **카카오맵**: 사용 설정 ON (목적지 검색에 필요)
- 백엔드 서버 주소 (없으면 Mock 서버로 동작)

### 2. 저장소 받기
```bash
git clone https://github.com/rrth9821-eng/smart-oil-front-.git
```
Android Studio에서 **Open**으로 폴더를 엽니다.

### 3. `local.properties`에 키 넣기
프로젝트 맨 바깥 폴더의 `local.properties` 맨 아래에 추가합니다.
**이 파일은 `.gitignore`에 들어 있어 GitHub에 올라가지 않습니다. 키는 절대 커밋하지 마세요.**

```properties
KAKAO_NATIVE_APP_KEY=카카오_네이티브_앱_키
KAKAO_REST_API_KEY=카카오_REST_API_키
API_BASE_URL=https://백엔드-서버-주소
```

| 항목 | 필수 | 비워 두면 |
| --- | --- | --- |
| `KAKAO_NATIVE_APP_KEY` | ✅ | 로그인 · 길안내 불가 |
| `KAKAO_REST_API_KEY` | 선택 | 목적지 검색이 예시 장소 7곳으로 동작 |
| `API_BASE_URL` | 선택 | **Mock 서버**(예시 주유소 데이터)로 동작 |

### 4. 실행
1. **File → Sync Project with Gradle Files**
2. ▶ **Run 'app'**

PowerShell에서 실행할 때:
```powershell
# 에뮬레이터 (그래픽 오류가 나면 swiftshader 옵션 사용)
& "$env:ANDROID_HOME\emulator\emulator.exe" -avd Medium_Phone -gpu swiftshader_indirect

# 다른 창에서 빌드 · 설치 · 실행
.\gradlew installDebug
& "$env:ANDROID_HOME\platform-tools\adb.exe" shell am start -n com.example.smartoil/.MainActivity
```

### 5. 에뮬레이터 팁
- **위치**: 기본 위치가 미국이라 경로가 만들어지지 않습니다. `⋯ → Location`에서 서울로 바꾸세요.
  디버그 빌드는 위치를 못 받으면 서울시청을 출발지로 씁니다.
- **주행 시험**: 구글 지도는 한국 자동차 경로를 지원하지 않아 Routes 탭이 실패합니다.
  `⋯ → Location → Routes → Import GPX/KML`로 GPX 파일을 불러와 재생하세요.
- **한글 입력**: 에뮬레이터 키보드 ⚙ → Languages → 한국어 추가.

---

## 백엔드 연동

서버 API 규격은 백엔드 명세서(API_DOCS.md)를 따릅니다. 공통 응답은 `{ success, data, meta }`,
오류는 `{ success: false, error: { code, message } }` 입니다.

| 앱 기능 | API | 인증 |
| --- | --- | --- |
| 카카오 로그인 → JWT 발급 | `POST /api/v1/auth/kakao` | – |
| 할인카드 전체 목록 | `GET /api/v1/master/cards` | – |
| 내 차 설정 불러오기 | `GET /api/v1/users/profile` | 필수 |
| 내 차 설정 저장 | `PUT /api/v1/users/profile` | 필수 |
| 주유소 추천 | `POST /api/v1/stations/recommend` | 선택 |
| 주유 기록 · 연비 보정 | `POST /api/v1/records` | 필수 |

- 추천 요청에는 화면의 차량 설정(유종 · 주유 방식 · 금액/리터 · 연비)을 함께 보내, 서버가 그 값으로 계산합니다.
- 실주유비 · 확보 주유량 · 순위는 **서버 계산값을 그대로** 씁니다. 앱의 `CostCalculator`는 서버 엔진과 같은 식이며 Mock 서버에서만 씁니다.
- 서버가 `401`을 주면 자동 로그아웃 후 다시 로그인 화면으로 이동합니다.
- 개발 빌드의 **"개발용 테스트 계정으로 시작"** 은 `DEV_TEST_TOKEN`으로 로그인합니다. 카카오는 건너뛰지만 **서버는 필요**합니다.

---

## 프로젝트 구조

```
app/src/main/java/com/example/smartoil/
├── KNApplication.kt        카카오내비·카카오 로그인 SDK 초기화
├── MainActivity.kt         로그인 전/후 화면 분기
├── GuideActivity.kt        앱 내 길안내 (카카오내비 화면 + 헤더)
├── data/
│   ├── Models.kt           데이터 모델
│   ├── SmartOilApi.kt      서버 통신(HttpSmartOilApi) + Mock 서버
│   ├── AppRepository.kt    화면 공유 상태, 로그인, 추천, Fallback, 기록
│   ├── CostCalculator.kt   실주유비 계산식 (서버 엔진과 동일)
│   ├── LocalStore.kt       기기 저장
│   ├── Json.kt             서버 응답 ↔ 모델 변환
│   ├── PlaceSearch.kt      목적지 검색 (카카오 로컬)
│   └── LocationHelper.kt   현재 위치
├── kakao/
│   ├── KakaoAuth.kt        카카오 로그인
│   └── KakaoNavi.kt        내비 SDK 인증, 좌표 변환, 경로 생성
└── ui/
    ├── screens/            시작 · 홈 · 검색 · 비교 · 기록 · 내 차
    ├── guide/              길안내 위쪽 프로필 · 추천 배너
    └── Components.kt       공통 컴포넌트, 색상 (노란색 중심 다크 테마)
```

---

## 알려진 제한 사항

- **주유소 데이터는 수도권(서울 · 인천 · 경기)만** 있습니다. 다른 지역 목적지는 추천이 비어서 나옵니다.
- **고급휘발유**는 서버가 가격을 수집하지 않아 유종에서 제외했습니다.
- **주유 기록 목록**은 기기에만 저장됩니다. 서버에 목록 조회 API가 없기 때문이며, 연비 보정값은 서버에 저장됩니다.
- **첫 로그인 판별**: 서버 로그인 응답에 프로필 설정 여부가 없어, 기록이나 카드가 없는 회원은 처음에 내 차 화면이 나옵니다.
- **내비 SDK 1.9.4**는 Android 15 이상 일부 기기의 16KB 페이지 크기를 지원하지 않습니다. 출시 전 SDK 업데이트가 필요합니다(이때 카카오 로그인 SDK 버전도 다시 맞춰야 합니다).
- **REST API 키가 앱 안에 포함**됩니다. 시연용으로는 문제없지만, 출시할 때는 장소 검색도 서버를 거치도록 바꾸는 것이 안전합니다.
- 음성 명령("주유소 찾아줘")은 확장 기능으로, 설정 스위치만 있고 아직 동작하지 않습니다.

---

## 팀

| 역할 | 담당 |
| --- | --- |
| 프론트엔드 (Android 앱) | [@rrth9821-eng](https://github.com/rrth9821-eng) |
| 백엔드 (API 서버 · 주유소 데이터 · 추천 엔진) | [@jungbin0310](https://github.com/jungbin0310) |

데이터 출처: 한국석유공사 오피넷(주유소 가격), 카카오모빌리티(길찾기 · 내비), 카카오(로그인 · 장소 검색)
