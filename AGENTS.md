# 작업 인계 (Codex·Claude 공통)

이 저장소에서 이어서 작업하는 에이전트는 이 파일부터 읽는다. 사용자와의 대화·질문·보고는 **한국어로만** 한다.

## 프로젝트

한글을 대략 읽는 한국 방문자를 위한 간판 암기 앱 **Korean Sign Swipe**. 루트의 `index.html`(+`src/`)은 영어 HTML 프로토타입이고, 실제 개발 대상은 `android/`의 Kotlin Android 앱이다.

읽는 순서:

1. [PRD·SRS](PRD_SRS.md) — 요구사항(FR/SC/DG/ER/EM/NFR/AC/AP). 최종 기준이다.
2. [구현 설계서](docs/superpowers/specs/2026-10-20-android-implementation-design.md) — 경량 헥사고날·생성자 DI·TDD, 요구 ID(LOC/AUD/UND/QUIZ 등)와 테스트 케이스.
3. [구현 계획서](docs/superpowers/plans/2026-10-20-android-implementation-plan.md) — Phase 1~19, Phase별 Files/Interfaces/RED/GREEN/커밋 문구. 체크박스가 진행 상태다.
4. [Android README](android/README.md) — 실행법·구조·시험 장치.
5. [Phase 보고서](android/docs/phase-reports/) — Phase마다 한 개. 가장 최근 것은 [Phase 16](android/docs/phase-reports/phase-16.md).

## 현재 상태 (2026-10-27)

- Phase 1~16 완료. 마지막 커밋은 브랜치 `codex/android-phase-1`의 Phase 16 마무리(`40cd2f9`)와 이 인계 문서 커밋이다. 아직 `main`에 병합하거나 푸시하지 않았다.
- 남은 Phase: **17(문화 해설·감수·확장) → 18(SRS 전체 인수·접근성) → 19(보정·최종 설치본·인계)**.
- 일본어 UI 문자열(`android/app/src/main/res/values-ja/strings.xml`)은 **미감수 초안**이다. 승인으로 바꾸지 않는다.
- 카테고리·지역·뜻·맥락의 일본어(`explanations/ja.json`)는 아직 없다. 지금은 영어 전체 항목 fallback이다.

## 다음 작업: Phase 17

계획서의 "Phase 17" 절을 그대로 따른다. 요점:

- 만들 것: `android/data/src/main/assets/explanations/ja.json`, `ExplanationResolver`·`EditorialValidator`와 테스트, `android/docs/localization-review.csv`.
- RED 먼저: `missingJapaneseContextFallsBackWholeItem`, `bothPacksMissingKeepsPendingAndShowsError`, `draftCannotShip`, `newLanguageDoesNotChangeLearningSchema`(LOC-09~15/17/18/20·UI-12·QLT-04).
- 20개 표현의 en/ja 의미·맥락·분류·지역, 퀴즈 문제 문장(ja)을 문화에 맞게 쓴다. 김밥·국수·소품샵·한복대여 등을 단어별로 직역하지 않는다.
- **완료 gate**: 사람의 독립 감수(승인·날짜·reviewer·source revision)가 있어야 완료다. 감수자가 없으면 draft로 두고 보고서에 "Phase 미완료/감수 대기"로 적는다. 기계 생성 초안이나 영어 fallback만으로 일본어 완료를 주장하지 않는다.
- P18은 시험자 5명(영어·일본어 각 2명 이상) 관찰이 gate다. 참여자를 못 구하면 숨기지 말고 미완료로 기록한다.

## 작업 방식 (지금까지의 규칙)

- **TDD**: RED(실패 확인) → 구현 → GREEN. 실행 로그는 저장소 루트 `artifacts/phase-NN/`에 남긴다(git 제외). 처음부터 통과한 테스트는 "RED 없음, 회귀 방지"로 정직하게 적는다.
- **Phase 보고서**: `android/docs/phase-reports/phase-NN.md`에 완료한 것, 요구 ID↔테스트, TDD 증거, 실행 결과(기기·테스트 수·실패), 계획과의 차이, 남은 일을 적는다. 형식은 [Phase 16 보고서](android/docs/phase-reports/phase-16.md)를 따른다. 끝나면 계획서 체크박스, 계획서 머리말의 진행 문장, `android/README.md`의 구현 범위·보고서 링크를 갱신한다.
- **커밋**: 한국어 Conventional Commits(`feat:`/`fix:`/`test:`/`docs:`/`chore:`). 계획서에 커밋 문구가 있으면 그것을 쓴다. 사용자가 요청할 때만 커밋·푸시한다.
- 줄 끝은 CRLF 파일이 많다. 기존 파일의 줄 끝을 유지한다.
- 앱 언어는 플랫폼(앱별 언어)만 보관한다. 학습 DB·선호 테이블에 언어를 넣지 않는다.
- production 서명·Play 업로드는 하지 않는다.

## 실행·검증

`android/`에서 (Windows):

```powershell
.\gradlew.bat :domain:check :data:check :app:check :app:assembleDebug
.\gradlew.bat :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest
.\gradlew.bat :app:pixelApi33DebugAndroidTest
```

- 마지막 결과(2026-10-27): JVM 275·0, API 26 data 32·0 / app 72·0(건너뜀 2), API 32·33 LocaleRecreationTest 5·0.
- 에뮬레이터는 한 번에 하나만 띄운다. AVD `SignSwipe_API26`, `SignSwipe_API37`. API 32/33은 Gradle 관리 기기 `pixelApi32/33`이다.
- 특정 클래스만: `-Pandroid.testInstrumentationRunnerArguments.class=com.koreansignswipe.locale.LocaleRecreationTest`.

## 알려진 함정

- **API 37 Espresso 멈춤**: `LocaleRecreationTest.photoViewerAndSummaryUndoSurviveTheChange`가 API 37에서 가끔 끝나지 않는다. 메인 스레드가 Espresso 유휴 확인(`TestLooperManager`, Android 17 `nextDeliQueue`)에서 돈다. 앱 결함이 아니다(실제 앱 8회 반복 정상). 실행이 멈추면 `timeout`으로 끊고 API 33에서 확인한다. P18에서 Espresso 갱신이나 우회를 다시 본다.
- `uiAutomation.executeShellCommand`는 셸을 거치지 않는다. `''` 같은 따옴표는 글자 그대로 전달된다(`--locales ''`가 `[und]`가 됨). 앱 언어를 비울 때는 `--locales` 인자를 빼고 `cmd locale set-app-locales <pkg>`를 쓴다.
- AppCompat 1.7.1의 Android 13+ 첫 실행 동기화가 설치 직후 OS에서 고른 언어를 지운다. `AppCompatLanguageAdapter.keepOsLanguageOnFirstLaunch`가 이를 막는다. 지우지 않는다.
- 계측 테스트는 `HiltTestApplication`으로 돌아서 `SignSwipeApplication.onCreate`가 실행되지 않는다.
- 일본어 줄바꿈은 테마의 `LineBreak.WordBreak.Phrase`(Android 13+)에 기대고 있다. 새 글자 스타일은 `Theme.kt`의 `Base`에서 만든다.
