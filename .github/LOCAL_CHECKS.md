# 로컬 개발 검사
2026-10-14 사용자 지시: 개발 검사는 가능한 로컬에서 실행하고 GitHub PR·검토·병합 이력을 유지한다. 자동 push/PR 실행은 제거하고 workflow_dispatch를 명시적 예외 실행 경로로 보존한다. 생략된 원격 검사를 성공으로 기록하지 않는다.
검사 전에 정확한 commit SHA/tree와 clean 상태를 기록하고, 아래 도구의 고정/잠금 의존성·동일 검사 명령을 사용한다. 실행 종료 코드·원본 로그·해시를 저장소 밖에 보존하고 PR에 결과/한계를 남긴다. 실제 운영 데이터·키·배포/외부 쓰기 작업은 개발 검사를 대체하는 범위가 아니다.
Windows/Linux 차이, JVM/Android SDK, Go race용 C compiler, Chrome와 Python/Node/.NET 버전은 기존 workflow의 조건에 맞춘다. 로컬 한 OS 성공을 다른 OS의 성공으로 표시하지 않는다. GitHub setup/upload 액션은 로컬 명령이 아니며 도구 설치/산출물 보존 조건이다. 필요한 환경을 확보하지 못하면 한계를 기록하고 원격 예외 실행은 명시적으로 선택한다.

## .github/workflows/ci.yml

### verify
실행 환경: `ubuntu-latest`; workflow의 matrix·defaults·env와 setup 액션의 버전/도구 조건을 함께 따른다.

- Test, lint, and assemble — 위치 `저장소 루트`, shell `workflow OS 기본 shell`

```text
./gradlew testDebugUnitTest lintDebug assembleDebug :app:assembleDebugAndroidTest :dex-companion:assembleDebugAndroidTest --no-daemon
```
