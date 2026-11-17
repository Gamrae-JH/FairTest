# FairTest — 시험장 무선 신호 검토 앱 (개인 실험용)

친구분의 `cleansuneung` 프로젝트를 기반으로 만든 **FairTest** 개선판입니다. 원래의 `rfscan` SDK와 **순찰 모드 / 10초 스캔**을 유지하면서, BLE 광고의 Company ID와 Service UUID를 화면에 표시하도록 확장했습니다. 앱은 Kotlin + Jetpack Compose 방식입니다.

## FairTest v6 개선 사항

현재 프로젝트는 v6입니다. **광고 Appearance, 표준 Service UUID 해석 확대, 미분류 사유·카메라 단서 개선**을 추가했습니다. 변경 파일과 사용법은 [README_V6.md](README_V6.md)를 참고하세요.

## 이전 변경 사항

- 홈 화면 상단 및 스마트폰에 표시되는 앱 이름: **FairTest**
- Company ID(제조사 식별자)와 등록 회사명(일부 회사만 매핑)
- Service UUID 및 Service Data UUID 목록. 광고에 없으면 `광고에 없음`으로 표시
- 각 BLE/Wi-Fi 항목을 **짧게 탭**하면 상세 정보 팝업
- 항목을 **길게 누르면** 상세 정보가 클립보드에 복사됨 (팝업의 `정보 복사` 버튼도 동일)
- 검토 단계 **미분류 / 의심 / 주의 / 경고** 구분
- 기본 기기 목록은 RSSI 강한 순으로 정렬

## v4 추가 기능: 입실 전·후 BLE 비교

세 번째 **「입실 비교」** 탭에서 시험 전 빈 강의실 기준 BLE 신호를 **45초** 측정·저장하고, 입실 후 다시 **45초** 측정해 기준에 없던 주소만 RSSI 순으로 표시합니다. Wi-Fi AP는 비교 대상에서 제외합니다. 기준은 휴대전화 안에 주소 해시 형태로 **6시간** 보존되며 수동 초기화할 수 있습니다. 자세한 내용은 [README_ARRIVAL.md](README_ARRIVAL.md)를 참고하세요.

### 분류 기준

| 단계 | 조건 | 의미 |
|---|---|---|
| 미분류 | 근거 부족 | 알 수 없는 신호 (안전 인증 아님) |
| 의심 | 관심 Company ID, 제품 관련 광고 이름 등 **서로 다른 단서 1종** | 기기 종류 추가 확인 |
| 주의 | 독립된 단서 **2종 이상** | 우선 확인할 만한 기기 |
| 경고 | 사용자 실험으로 검증된 특정 제품 광고 패턴과 일치 | 그 제품과 기술적으로 일치할 수 있음 |

`rfscan/src/main/java/kr/exam/rfscan/ReviewRules.kt`에 **검증된 제품 광고 패턴 등록 목록은 기본적으로 비어 있습니다.** 따라서 `경고`는 지금 당장 표시되지 않습니다. Bluetooth SIG에 등록된 GoPro/Meta 광고 서비스 UUID는 약한 단서로 쓰고, 같은 회사의 UUID 여러 개는 한 종류로만 셉니다. 일반 Battery Service UUID나 Bluetooth 칩 회사 ID만으로 단계를 높이지 않습니다. 모든 단계는 **기기 종류 식별을 위한 검토 순위**이며, 특정 학생의 부정행위 확률이 아닙니다. BLE가 광고 중단 상태이면 탐지되지 않을 수 있습니다.

## 프로젝트를 Android Studio로 여는 방법

1. ZIP 압축을 풀고 `FairTest` 폴더 전체를 PC의 원하는 곳에 둡니다.
2. Android Studio에서 **File → Open**을 눌러 `FairTest` 폴더(안에 `settings.gradle.kts`가 있음)를 선택합니다.
3. Gradle Sync가 완료되면 `Build → Assemble Project`를 실행합니다.
4. 스마트폰에서 블루투스, Wi-Fi, 위치를 켠 뒤 USB 디버깅으로 연결합니다.
5. `app` 실행 구성을 선택하고 ▶ Run을 누릅니다. 권한 요청이 나타나면 허용합니다.

### 이미 친구분 프로젝트를 열어둔 경우 (파일 교체)

아래 파일만 기존 프로젝트의 **동일한 상대 경로**에 덮어씁니다. **BLE Watcher Plus**가 아니라 친구분의 `cleansuneung` 프로젝트에 적용해야 합니다.

- `app/src/main/java/kr/exam/bledetector/MainActivity.kt`
- `app/src/main/res/values/strings.xml`
- `app/build.gradle.kts`
- `settings.gradle.kts`
- `rfscan/src/main/java/kr/exam/rfscan/Models.kt`
- `rfscan/src/main/java/kr/exam/rfscan/Classifier.kt`
- `rfscan/src/main/java/kr/exam/rfscan/ReviewRules.kt` (**신규 파일**)
- `rfscan/src/main/java/kr/exam/rfscan/internal/Sources.kt`
- `rfscan/src/main/java/kr/exam/rfscan/RfScanner.kt`
- `rfscan/src/main/java/kr/exam/rfscan/RfPatrol.kt`

Compose 앱이라 `activity_main.xml`, `styles.xml`은 필요하지 않습니다. Gradle wrapper 실행 파일(`gradlew`, `gradlew.bat`, `gradle-wrapper.jar`)은 원본 ZIP에도 없어 별도로 생성되지 않았습니다. Android Studio의 Sync/Run 기능을 먼저 사용하세요.

### 기존 앱과의 관계

`applicationId = "kr.exam.rfdetector"`를 그대로 유지했습니다. 기존 `cleansuneung`을 동일한 서명 키로 빌드한 경우 기기에 설치된 앱을 업데이트할 수 있으며, 다른 서명 키이면 제거 후 설치해야 할 수 있습니다. 이전에 만든 **BLE Watcher Plus와는 다른 앱**으로 설치됩니다.

## GitHub 공유/커밋

친구분 저장소에 기여하려면 Collaborator 권한 또는 Fork + Pull Request가 필요합니다. [GITHUB_GUIDE.md](GITHUB_GUIDE.md)를 참고하세요. ZIP 자체는 Git 커밋 이력을 포함하지 않으므로 친구 저장소를 `clone`하고 변경 파일을 복사하세요.

## 개인정보 보호

- 원본 MAC/BSSID 주소는 세션별로 달라지는 Salt 기반 해시로 중복 제거하며, 상세 화면/복사 내용에는 표시하지 않습니다.
- 복사 항목에는 기기 이름·SSID·고유 광고 원문·기기 주소·탐지 시각 및 위치를 넣지 않았습니다.
- Copy 버튼을 누른 분석 정보가 **휴대폰 클립보드**에 남을 수 있으니 외부 공유 전에 확인하십시오.
- 순찰 모드의 위치별 비교 결과는 그 순간 스캔한 신호 세기 비교일 뿐이며, 특정 강의실에 기기가 있다고 확정할 수 없습니다.

## 개발 검증 수준

Kotlin 순수 분류 규칙을 따로 검사했고, XML/Gradle 리소스와 파일 구성을 정적 검토했습니다. **이 실행 환경에서는 Android SDK 및 Gradle 기반 전체 앱 빌드와 실제 폰 테스트를 실행하지 못했습니다.** Android Studio에서 빌드 오류가 나면 Build 창의 첫 오류를 확인해 주세요.

## 라이선스

원본 프로젝트의 [Apache License 2.0](LICENSE), [NOTICE](NOTICE)를 보존했습니다.
