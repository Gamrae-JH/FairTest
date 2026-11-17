# FairTest v6 — BLE 식별 단서·미분류 사유 개선

> 제공해 주신 현재 FairTest v5 Android Studio 프로젝트를 기준으로 수정한 **소스코드**입니다.
> 설치 가능한 APK는 포함하지 않습니다. 앱의 분류 결과는 기술적 참고이며 부정행위의 증거가 아닙니다.

## 추가·수정 기능

- **광고 Appearance(AD type `0x19`) 해석**: BLE 광고 원문에서 기기 자체가 선언한 범주를 읽고, 안경형(0x01C0), 워치(0x00C0~), 키보드·마우스 등 일부 표준 범주를 표시합니다.
- **표준 Service UUID 해석 확대**: HID, 미디어/오디오, 배터리, 운동·환경 센서 등 서비스가 광고됐을 때 그 뜻을 표시합니다. *서비스가 곧 제품 종류를 증명하지는 않습니다.*
- **이름 없는 장비의 미분류 이유 표시**: `제조사 정보 확인 · 제품 미확인`, `전용 서비스 광고 · 제품 미확인`, `광고 식별정보 부족` 등으로 구분합니다.
- **카메라·스마트안경 검토 확대**: ESP32-CAM, GoPro, Insta360, 안경형 Appearance, 관심 회사 ID, 등록 UUID 등 단서를 화면에 표시합니다.
- **오탐 감소**: 범용 블루투스 칩 회사(Nordic/Espressif/Cypress) ID만으로 `자작 보드·카메라`로 표시하던 오래된 규칙을 없앴습니다.
- **3단계 검토 유지**: `의심`(관련 단서 1유형), `주의`(서로 다른 광고 필드의 단서 2유형 이상), `경고`(사전에 실측·검증 후 등록한 광고 패턴). 기본 검증 패턴 목록은 비어 있습니다.
- **짧게 누르면 상세 보기/길게 누르면 복사**: 이제 식별 상태·근거·Appearance·Company ID·UUID도 포함됩니다. 원본 MAC/이름/SSID/광고 원문은 복사하지 않습니다.
- **기존 기능 유지**: 순찰·10초 스캔·입실 비교·이용 안내·문의 이메일·네이비 FairTest 아이콘 및 `applicationId` 유지.

## Android Studio 적용 순서

**기존 v5 프로젝트를 쓰고 있다면** `FairTest_v6_Update_Only.zip` 안에 든 동일 상대 경로의 파일만 기존 프로젝트 폴더에 덮어쓰세요. 새 파일 `BleInsights.kt`와 `BleInsightsTest.kt`는 신규 추가합니다.

1. Android Studio에서 실행 중인 앱을 정지합니다.
2. 기존 프로젝트를 다른 폴더에 백업합니다.
3. 업데이트 ZIP의 `app`, `rfscan` 폴더를 프로젝트 루트에 같은 경로로 복사해 덮어씁니다.
4. `File → Sync Project with Gradle Files` 실행.
5. `Build → Assemble Project` 또는 `Build APK(s)` 실행.
6. 빌드 성공 시 ▶ Run으로 스마트폰에 업데이트 설치하거나 Debug APK를 휴대전화로 전달합니다.

앱 ID는 기존 `kr.exam.rfdetector`로 유지, `versionCode=6`, `versionName=6.0`입니다. 기존 앱과 **서명 키가 같아야** 업데이트 설치됩니다. 다른 키로 빌드하면 설치가 거부될 수 있습니다. 기존 앱을 삭제하면 입실 기준 데이터도 삭제됩니다.

## 변경 파일

- `app/build.gradle.kts` (버전 번호)
- `app/src/main/java/kr/exam/bledetector/MainActivity.kt` (상세 정보 및 항목 표시)
- `app/src/main/java/kr/exam/bledetector/GuidanceScreen.kt` (탐지 한계 안내)
- `rfscan/src/main/java/kr/exam/rfscan/BleInsights.kt` (**신규**, Appearance 파서·식별 근거)
- `rfscan/src/main/java/kr/exam/rfscan/Classifier.kt` (제조사 ID·오탐 개선)
- `rfscan/src/main/java/kr/exam/rfscan/Models.kt` (식별 상태·Appearance 필드)
- `rfscan/src/main/java/kr/exam/rfscan/ReviewRules.kt` (안경 Appearance, 관심 회사 ID, 서비스 해석)
- `rfscan/src/main/java/kr/exam/rfscan/internal/Sources.kt` (BLE 광고 데이터 수집 및 통합 분석)
- `rfscan/src/test/java/kr/exam/rfscan/BleInsightsTest.kt` (**신규**, 단위 테스트)

## 분류 결과의 의미와 제한

**광고에 실리지 않는 정보는 알 수 없습니다.** BLE 검색이 꺼진 장비, 연결 후 광고를 중단한 장비, 일반 Bluetooth Classic만 사용하는 장비는 이 기능으로 발견되지 않을 수 있습니다. BLE 광고의 이름·Appearance는 기기가 자체 선언한 값입니다. 회사 ID는 해당 광고의 제조사 데이터에 붙은 등록 식별자일 뿐 완제품의 모델·사용자·카메라 작동 여부를 확정하지 않습니다.

`의심·주의·경고`는 기술적 검토 우선순위입니다. 두 광고 필드가 서로 다르다고 해서 반드시 통계적으로 독립이거나 두 배 정확해지는 것은 아닙니다. RSSI는 강의실 내부 존재 확률이 아닙니다. **이 정보를 근거로 특정 학생을 지목하거나 시험 중단을 단독 결정하면 안 됩니다.**

**개인정보:** 원본 MAC은 앱 내부에서 스캔 세션·입실 비교용으로 해시 처리하지만, 해시만으로 익명화가 보장되지는 않습니다. 상세 정보 복사 시 **전용 128-bit UUID가 드물게 식별 단서가 될 수 있으므로** 외부 공유 전에 확인하세요. 기준 스캔 데이터는 종료 후 직접 초기화하세요.

## 검증 상태

`BleInsights.kt`, `Classifier.kt`, `Models.kt`, `ReviewRules.kt`, `RoomComparison.kt`를 Kotlin/JVM 컴파일러로 컴파일했고, 분류·파서 등 11개 시나리오 검증을 통과했습니다. **Android SDK와 Gradle 빌드 실행 환경이 없어 Android Studio 전체 앱 APK 빌드·실기기 검증까지 수행한 것은 아닙니다.** 원본 프로젝트의 `.gradle`, `build`, `.idea`, `local.properties`, 기존 APK, nested ZIP, 서명 키 등 빌드 산출물·기기별 파일은 배포 소스에서 제외했습니다.

### 확인한 공식 기술 자료

- Bluetooth SIG Assigned Numbers (Company Identifiers, AD type 0x19, Appearance, 서비스 UUID): https://www.bluetooth.com/specifications/assigned-numbers/
- Android `ScanRecord`: https://developer.android.com/reference/android/bluetooth/le/ScanRecord
