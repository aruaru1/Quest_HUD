# Quest HUD 새 대화 인수인계

작성일: 2026-08-10

대상 저장소: `C:\Users\ks\CLOUD\Projects\Quest_HUD`

GitHub: [aruaru1/Quest_HUD](https://github.com/aruaru1/Quest_HUD) — 비공개 저장소

## 새 대화에서 먼저 붙여 넣을 요청

```text
C:\Users\ks\CLOUD\Projects\Quest_HUD 프로젝트를 계속 개발해.

먼저 AGENTS.md, README.md, docs/PROJECT_STATUS.md, docs/DECISIONS.md,
docs/IMPLEMENTATION_PLAN.md, docs/CHATGPT_HANDOFF_2026-08-10.md를 읽고
git status, 현재 브랜치, origin/main을 확인해.

기능 기준점은 main의 20524b3(Spatial Reader 통합)이다.
다음 목표는 DeX companion을 연결해 웹에서 선택한 텍스트와 원문 URL을
Quest HUD의 Spatial Reader로 명시적으로 전달하는 최소 흐름이다.

기존 Quest/Reader 전용 모드, 중앙 시야 비움, 2D fallback, 권한 최소화,
로컬 우선 원칙을 유지해. 구현은 codex/* 브랜치에서 진행하고
testDebugUnitTest, lintDebug, assembleDebug, PR CI를 통과시킨 뒤 main에 병합해.
```

## 현재 기준점

- 기능 기준 `main`: `20524b3bca86f9e95858509191697c8c77476edd`
- 마지막 기능 PR: [#17 Integrate spatial reader mode](https://github.com/aruaru1/Quest_HUD/pull/17)
- 마지막 기능 CI: [Android CI run 31397857204](https://github.com/aruaru1/Quest_HUD/actions/runs/31397857204) — 성공
- 원격: `https://github.com/aruaru1/Quest_HUD.git`
- 앱 ID: `com.aruaru.questhud`
- 기술: Kotlin, Jetpack Compose, Compose for XR, SceneCore, Android SDK 36, JDK 17
- 프로젝트는 명시적으로 실행하는 Android XR 앱이며 시스템 전체 오버레이가 아니다.

> 이 문서 작성 뒤 문서 전용 커밋이 `main`에 추가될 수 있다. 기능 구현 기준점은 위 SHA이고, 실제 작업 시작점은 항상 최신 `origin/main`으로 잡는다.

## Codex 프로젝트 경계

- Codex 데스크톱의 프로젝트 이름은 `Quest_HUD`로 둔다.
- 새 폴더를 만들지 않고 기존 `C:\Users\ks\CLOUD\Projects\Quest_HUD`를 프로젝트 폴더로 등록한다.
- 제품, Codex 프로젝트, 로컬 폴더, Git 저장소, GitHub 저장소의 경계를 모두 `Quest_HUD`에 맞춘다.
- `Creation_Application`에는 범용 XR 아이디어와 원형 구현 이력을 남기되 Quest HUD 작업에서 임의로 수정하지 않는다.
- 최신 진행 상태는 `docs/PROJECT_STATUS.md`, 장기 결정은 `docs/DECISIONS.md`를 정본으로 사용한다. 이 인수인계 문서는 당시 맥락을 보존하는 snapshot이다.

## 제품 의도와 확정된 UX

Quest HUD는 현실의 일정과 할 일을 게임 퀘스트처럼 보여 주는 생활형 XR HUD다. 멋진 효과보다 중앙 시야를 방해하지 않는 것이 우선이다.

- 화면 맨 위에는 게임식 방향 리본을 얇고 투명하게 표시한다.
- 방향 리본에는 현재 방위, 목표 방향 마커, 거리를 표시한다.
- 나침반 프레임은 알파 채널 PNG를 앱 안에서 선택해 교체할 수 있다.
- 좌우 퀘스트 레일은 접혔을 때 얇고 투명하며 최소 정보만 표시한다.
- 레일은 손잡이 탭 또는 화면 가운데 방향 드래그로 펼친다.
- 미니맵은 좌측 하단에 둔다.
- Google Calendar와 Google Tasks를 하나의 퀘스트 모델로 표시한다.
- 퀘스트 완료 시 짧고 주변부에 머무는 보상 이펙트를 표시한다.
- Spatial Reader를 사용할 때 Quest 패널은 숨긴다. 두 경험을 같은 시야에 겹치지 않는다.

## 구현 완료 범위

### Quest HUD

- Android XR 3패널 공간 UI와 반응형 2D fallback
- 얇은 상단 방위·거리 리본과 화면 밖 목표의 좌우 회전 안내
- 알파 PNG 나침반 스킨 선택·초기화
- 좌우 투명 퀘스트 drawer와 일정 기준 Today/Next 분류
- 좌측 하단 원형 미니맵과 100 m/250 m 범위 전환
- rotation-vector 센서 기반 방위와 센서 미지원 demo fallback
- foreground approximate location 및 메모리 전용 시험 waypoint
- Calendar 위치를 사용자가 **Navigate**한 뒤에만 좌표/Android geocoder로 해석
- 목표 퀘스트 강조, 내비게이션 취소, 퀘스트 완료 시 자동 종료
- 짧은 완료 보상 애니메이션

### Google Workspace

- 명시적 Google Authorization 요청
- Calendar read-only와 Tasks read/write scope
- access token 메모리 보관
- Calendar/Tasks REST 동기화와 부분 실패 복구
- Calendar 최대 100개, open Tasks 최대 200개로 제한된 pagination
- 최대 20개 Tasks list, 최대 4개 list 동시 요청
- list 필터, stale-list 보존, parent/subtask 계층과 sibling 순서 표시

### Spatial Reader

- `Creation_Application` 커밋 `a48535b`의 reader 상태·모션 모델을 재사용 가능한 `spatial-reader` Android library로 이전
- Quest/Reader 전용 모드 전환
- vertical, horizontal, depth, cylinder 읽기 모드
- 재생/정지, 깊이 조절, 드래그 이동, 핀치 글자 크기 조절
- XR에서는 투명 SceneCore `SurfaceEntity`, 비 XR에서는 Compose Canvas fallback
- Reader 직접 검증용 Activity extra:
  `com.aruaru.questhud.extra.START_IN_READER=true`

현재 Reader 입력은 로컬 sample paragraph다. 웹 URL 수집, 출처가 보존되는 clip, DeX companion은 아직 연결하지 않았다.

## 주요 코드 진입점

```text
app/src/main/java/com/aruaru/questhud/MainActivity.kt
app/src/main/java/com/aruaru/questhud/ui/QuestHudApp.kt
app/src/main/java/com/aruaru/questhud/state/QuestHudStore.kt
app/src/main/java/com/aruaru/questhud/data/WorkspaceQuestGateway.kt
app/src/main/java/com/aruaru/questhud/data/GoogleWorkspaceQuestGateway.kt
spatial-reader/src/main/java/com/aruaru/questhud/reader/ReaderState.kt
spatial-reader/src/main/java/com/aruaru/questhud/reader/ReaderStore.kt
spatial-reader/src/main/java/com/aruaru/questhud/reader/SpatialReader.kt
spatial-reader/src/main/java/com/aruaru/questhud/reader/TransparentSpatialReader.kt
```

전체 milestone과 Google Cloud 설정은 `docs/IMPLEMENTATION_PLAN.md`를 기준으로 한다.

## 빌드와 검증

PowerShell:

```powershell
$env:JAVA_HOME = 'C:\Users\ks\DevTools\android-xr\jdk17'
$env:ANDROID_HOME = 'C:\Users\ks\DevTools\android-xr\android-sdk'
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

Spatial Reader 직접 실행 예시:

```powershell
$adb = 'C:\Users\ks\AppData\Local\Android\Sdk\platform-tools\adb.exe'
& $adb install -r '.\app\build\outputs\apk\debug\app-debug.apk'
& $adb shell am start -n com.aruaru.questhud/.MainActivity `
  --ez com.aruaru.questhud.extra.START_IN_READER true
```

PR #17에서 다음을 확인했다.

- `testDebugUnitTest --rerun-tasks` 통과
- `lintDebug assembleDebug` 통과
- Android XR AVD에서 full-space focused activity 유지
- 투명 Reader 표시, Quest 패널 미표시, 하단 Reader controls 표시
- `AndroidRuntime` fatal exception 없음
- PR CI와 병합 후 `main` CI 통과

## 다음 구현 목표

### 1. DeX companion → Spatial Reader 전달

우선 `Creation_Application`의 `app-dex`를 검토하되 그대로 복사하지 않는다. 다음 최소 계약부터 확정한다.

```text
ReaderClip
  id
  title
  sourceUrl
  selectedText
  capturedAt
  sourceApp
```

권장 첫 흐름:

1. DeX companion에서 사용자가 웹 문단을 명시적으로 선택한다.
2. 제목·원문 URL·선택 텍스트를 `ReaderClip`으로 만든다.
3. 로컬 Android intent/share 또는 검토된 로컬 저장 경계를 통해 Quest HUD에 전달한다.
4. Quest HUD가 sample paragraph 대신 전달받은 clip을 Reader에 표시한다.
5. Reader에서 원문 출처를 확인하고 Quest 모드로 안전하게 돌아간다.

서버 계정, 클라우드 동기화, 자동 페이지 전체 수집은 첫 단계에 넣지 않는다.

### 2. 후속 우선순위

- source-preserving local clip collection
- Reader 재진입과 마지막 위치 복원
- 실제 XR 기기에서 대비·글자 크기·멀미·중앙 시야 방해 검증
- 실제 Google Cloud Android OAuth client로 Calendar/Tasks UAT
- 필요할 때만 Prompt/Caption 모드 검토

## 미확인 또는 미구현

- 실제 Android XR 하드웨어 착용 테스트
- 운영 배포 또는 Play Store 배포
- 실제 사용자 Google Calendar/Tasks 데이터로 end-to-end UAT
- 웹 URL ingestion, clip collection, DeX 전송
- background 동기화, offline queue, 서버 backend
- 시스템 전체 overlay

## 지켜야 할 경계

- 중앙 시야를 비우고 완료 효과는 짧게 유지한다.
- 카메라, 마이크, 연락처, 얼굴 인식, 연속 녹화를 추가하지 않는다.
- 위치는 foreground approximate permission만 사용하고 저장·외부 전송하지 않는다.
- Google scope는 사용자 동작 뒤에만 요청한다.
- OAuth client secret, access token, Calendar/Tasks 데이터, signing key, APK를 커밋하지 않는다.
- Jetpack XR은 preview이므로 runtime spatial capability 확인과 2D fallback을 유지한다.
- 기능 작업은 `codex/*` 브랜치에서 정확한 파일만 stage하고 PR·CI 뒤 `main`에 병합한다.

## 관련 프로젝트와 기록

- 원형 공간 브라우저 구현: `C:\Users\ks\CLOUD\Projects\Creation_Application`
- 원형 구현 기준 커밋: `a48535b`
- Obsidian 기획: `Projects/See-Through XR Browser/See-Through XR Browser - 기획 메모.md`
- Obsidian Quest HUD 개발 기록: `Projects/Quest HUD/Quest HUD - 개발 기록.md`

과거 Codex 세션:

- Quest HUD 초기 검토: provider session `019f3099-5282-7bd3-8772-bd37e9129e97`, ctx session `0a737490-7187-7637-8a4d-c1bd1176ac58`
- See-Through XR Browser/Spatial Reader: provider session `019fbf7e-6a48-7a13-9586-03c27657e26a`, ctx session `81bd029d-22d5-7b02-8c16-16fc75cd4261`
