# 인계 문서 (Phase 19)

Korean Sign Swipe Android 앱과 현장 미션 Worker를 이어받는 사람을 위한 문서다. 요구사항 원문은 [PRD·SRS](../../PRD_SRS.md), 구조와 테스트 설계는 [구현 설계서](../../docs/superpowers/specs/2026-10-20-android-implementation-design.md), 진행 기록은 [구현 계획](../../docs/superpowers/plans/2026-10-20-android-implementation-plan.md)과 [Phase 보고서](phase-reports/)에 있다.

## 1. 무엇이 있나

| 영역 | 위치 | 상태 |
| --- | --- | --- |
| Android 앱(Kotlin, Compose, Hilt, Room, Media3) | `android/` (`:domain`, `:data`, `:app`) | HTML 프로토타입 전체 기능 + SRS 추가 기능(기억 단계, 연속 학습, 퀴즈, 영어·일본어, 현장 미션) 구현·자동 검증 |
| 콘텐츠 | `android/data/src/main/assets/` | 사진 20, 음원 40(부끄·Kore 각 20), 해설 en/ja, 퀴즈 en/ja, 미션 en/ja. 일본어는 감수 전 draft |
| 현장 미션 Worker | `server/` (Cloudflare Worker `korean-sign-study`) | 배포됨(2026-10-28 버전 b3f52fe7). 판정 임계값 0.70 |
| HTML 프로토타입 | 저장소 루트 `index.html`, `src/` | 시각·행동 기준. 변경하지 않는다 |

## 2. 실행

- 빌드·검사: [Android README](../README.md)의 명령. 요약은 `android/`에서 `.\gradlew.bat :domain:check :data:check :app:check :app:assembleDebug`.
- QA 설치본 만들기와 패키지 검사: [QA 설치본 점검표](release-checklist.md), 스크립트 `android/tools/verify-package.ps1`.
- 실제 프로세스 종료 복원: `android/tools/verify-process-death.ps1`.
- Worker 운영(배포, 데모 토큰 발급, 폐기, 비활성화): [server README](../../server/README.md). 비밀 값은 저장소 밖(`.env`, `server/.dev.vars`, `server/demo-token.secret`)에 있고 git에 넣지 않는다.
- 현장 미션 평가 runner와 사진 세트 준비: `server/tools/evaluate.ts`, `server/tools/prepare_eval_set.py`([검증 기록](field-mission-validation.md)).

## 3. 지켜야 할 규칙

- 앱 언어는 플랫폼(앱별 언어)만 보관한다. 학습 DB·선호 테이블에 언어를 넣지 않는다.
- 일본어 문안(`values-ja/strings.xml`, `explanations/ja.json`, `quiz/questions-ja.json`, `missions/ja.json`)은 사람 감수 기록 없이 승인으로 바꾸지 않는다. release 빌드는 `:data:verifyEditorialRelease`가 draft를 막는다.
- `AppCompatLanguageAdapter.keepOsLanguageOnFirstLaunch`는 Android 13+ 첫 실행 언어 소실을 막는다. 지우지 않는다.
- TDD: RED → 구현 → GREEN, 로그는 git 제외 `artifacts/phase-NN/`. 처음부터 통과한 테스트는 "RED 없음, 회귀 방지"로 적는다.
- production 서명·Play 업로드는 하지 않는다.

## 4. 검증 증거

| 범위 | 증거 |
| --- | --- |
| AC-01~40 전체 | [인수 매트릭스](acceptance-matrix.md): Passed 35, Blocked 5(사람 gate), Failed 0. 최종 회귀 JVM 309·0, API 26 data 41·0/app 84·0(건너뜀 2), API 33 app 84·0, 패키지 검사 3·0 |
| P18 인수·접근성 | [Phase 18 보고서](phase-reports/phase-18.md) |
| P19 설치본·패키지 | [Phase 19 보고서](phase-reports/phase-19.md), `artifacts/phase-19/package-report.md` |
| 현장 미션 판정 | [Phase 17D 보고서](phase-reports/phase-17d.md), [검증 기록](field-mission-validation.md) |

## 5. 남은 일

사람이 해야 해서 자동화로 끝낼 수 없는 일이다. 이 셋이 끝나기 전에는 프로젝트 완료를 선언하지 않는다.

1. **일본어 독립 감수**: [감수 인계](localization-review.md)대로 UI·20해설·퀴즈·미션 문안을 감수하고 `localization-review.csv`에 reviewer·날짜·source revision을 기록한다.
2. **실제 휴대폰 통합**: 휴대폰에 QA APK 설치 → 데모 토큰 발급(sub `demo-device`) → 실제 간판 촬영 → 배포 Worker → JEV 결과, 임시 사진 삭제, TalkBack 음성 탐색.
3. **시험자 5명 관찰**: [관찰 기록](user-observation.md)의 절차와 양식.

기술적으로 알려진 문제와 우회는 [알려진 문제](known-issues.md)에 있다.

## 6. 저장소 상태

- 작업 브랜치 `codex/android-phase-1`. `main`에 병합하지 않았다.
- git remote가 설정되어 있지 않아 푸시하지 않았다. 원격을 정한 뒤 이 브랜치만 푸시한다.
