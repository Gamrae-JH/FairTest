# FairTest 개선 코드를 친구 GitHub 저장소에 올리기

## 방법 A — 친구가 Collaborator 권한을 준 경우 (추천)

친구가 자신의 GitHub 저장소에서 `Settings > Collaborators > Add people`을 눌러 본인의 GitHub 계정을 초대하고, 본인이 초대를 수락합니다. 저장소 규칙/보호 브랜치에 따라 `main` 직접 푸시는 금지될 수 있으므로 **개발용 브랜치와 Pull Request**를 사용하세요.

### GitHub Desktop으로 (초보자 추천)

1. GitHub Desktop에 본인 GitHub 계정으로 로그인합니다.
2. `File > Clone repository`에서 친구의 저장소를 복제합니다. 기존 ZIP을 그대로 업로드하는 것보다 원본 커밋 기록이 보존됩니다.
3. `Current Branch > New Branch`에서 `feature/ble-arrival-comparison`을 만듭니다.
4. **v4 업데이트 ZIP의 파일**을 clone한 폴더의 동일한 상대 경로로 복사합니다. `.git` 폴더, `local.properties`, 키스토어, 개인 로그는 복사/커밋하지 않습니다.
5. GitHub Desktop의 `Changes`에서 바뀐 파일을 확인한 뒤 제목 `feat: compare BLE before and after room entry`로 **Commit to feature/ble-arrival-comparison**을 누릅니다.
6. **Publish Branch** 또는 **Push origin**을 누릅니다.
7. **Create Pull Request**로 친구에게 검토를 요청합니다. 친구가 검토해 merge하면 반영됩니다.

### 명령어로

```bash
git clone https://github.com/FRIEND/REPO.git
cd REPO
git switch -c feature/ble-arrival-comparison
# 여기서 v4 업데이트 ZIP의 소스 파일을 해당 경로에 복사
git status
git add app/build.gradle.kts app/src/main/java/kr/exam/bledetector/MainActivity.kt app/src/main/java/kr/exam/bledetector/RoomBaselineStore.kt rfscan/src/main/java/kr/exam/rfscan/RfScanner.kt rfscan/src/main/java/kr/exam/rfscan/internal/Sources.kt rfscan/src/main/java/kr/exam/rfscan/RoomComparison.kt rfscan/src/test/java/kr/exam/rfscan/RoomComparisonTest.kt
git commit -m "feat: compare BLE before and after room entry"
git push -u origin feature/ble-arrival-comparison
```

`FRIEND`와 `REPO`는 실제 친구 계정/저장소 이름으로 바꿔 주세요.

## 방법 B — Collaborator 권한이 없는 경우

공개 저장소라면 **Fork**한 뒤 본인의 fork를 clone → 새 브랜치 만들기 → 수정 파일 반영 → Commit & Push → **Pull Request**를 친구 원본 저장소로 보내면 됩니다. 비공개 저장소는 권한/설정에 따라 Fork가 제한될 수 있습니다.

## 주의

- `Commit`은 내 컴퓨터의 변경 이력을 만드는 작업이고, `Push`는 GitHub 서버에 올리는 작업입니다. **Push에는 해당 저장소 또는 내 fork에 대한 권한이 필요합니다.**
- `main`에 바로 커밋하지 말고 브랜치를 이용하세요.
- GitHub에 올리기 전 Android Studio에서 **빌드 및 휴대전화 작동 테스트**를 권장합니다. 이 소스는 아직 실제 Android 기기에서 검증되지 않았습니다.
- 원본 `LICENSE`, `NOTICE`는 유지하고, 친구의 동의를 받아 함께 관리하세요.
- 기기 탐지 결과, MAC 주소, 캡처 화면, 시험 정보 등을 저장소에 올리지 마세요.
