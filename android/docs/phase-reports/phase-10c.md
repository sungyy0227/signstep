# Phase 10C — 4지선다 어휘 퀴즈

기준일: 2026-10-25. 범위는 [구현 계획](../../../docs/superpowers/plans/2026-10-20-android-implementation-plan.md)의 **Phase 10C만**이다.

- 기준은 SRS FR-29/30·5.6절, 설계서 MCQ-01~12·AC-31/32와 HTML 프로토타입 `src/mcq.js`·`src/quiz-bank.js`·`src/app.js`(`quizStart`, `quizScreen`, `quizResult`, `submitQuiz`, `leaveQuiz`, 설정의 Quiz grading)다.
- 일본어 문제 문장은 P17, 퀴즈 피드백의 듣기는 P11이다.

## 구현 결과

| 영역 | 내용 |
| --- | --- |
| `D/model/Quiz.kt` | `QuizMode`(RANDOM·MISTAKE·CATEGORY), `QuizItemType`, `QuizGrading`(INSTANT·CHECK), `QuizItem`, `QuizBank`(혼동 쌍 포함), `QuizQuestion`, `QuizPlan`(shortfall), `QuizBankResult` |
| `D/port/QuizBankPort.kt`, `R/catalog/BundledQuizBankAdapter.kt` | `assets/quiz/questions.json`(프로토타입 `quiz-bank.js`에서 추출한 40개 문장·혼동 쌍 3개·원본 해시). `QuizBankValidator`가 카드 연결·유형·중복 ID·한글 없는 영어 문장·혼동 쌍을 검사하고, 하나라도 어긋나면 은행 전체를 쓰지 않는다 |
| `D/policy/QuizPolicies.kt` | `DistractorPolicy.pick`: 같은 단어·같은 뜻·혼동 쌍을 빼고 같은 카테고리 먼저, 부족하면 다른 카테고리, 3개가 안 되면 null. `QuizSelectionPolicy.candidates/build`: Random=문제 있는 전체, Mistake=1~2단계∧everMissed, Category=해당 카테고리, 오답 보기 3개를 만들 수 없는 카드는 제외, 카드당 한 문제, 무작위 문장·정답 위치, 최대 10문제와 부족분. `QuizGrader`는 채점만 한다 |
| `D/model/LearningCommand.kt` `AnswerQuiz(cardId, chosenId, itemId)`, `D/policy/LearningReducer.kt` | 답 하나를 기억 단계 QUIZ 규칙(첫 정답 2단계·오답 1단계·도래 후 정답 +1)으로 기록·이력·학습일에 반영한다. 스와이프 세션은 건드리지 않고 Undo 토큰을 끝낸다. 명령 digest에 포함 |
| `D/model/PreferencesResult.kt`, `R/storage/{Entities,PreferencesDao,RoomPreferencesStore}.kt` | `quizGrading` 선호(기본 INSTANT, 모르는 값은 INSTANT). 학습 Reset과 무관. 배포 전이라 Phase 6B처럼 schema v1에 열을 추가하고 export를 갱신했다 |
| `A/ui/quiz/{QuizViewModel,QuizScreen}.kt` | SC-11 모드·카테고리 칩·모드별 가능 수·안내(없음/부족/10문제)·채점 방식 안내·Start quiz. SC-12 진행률·유형·영어 문장·보기 4개(선택·정답 ✓·오답 ✕·흐림)·Correct/Not quite와 정답 단어·뜻·Next/See results, Check first에서는 Check answer. 저장 실패 Retry/Cancel. 답이 있으면 나갈 때 "Leave this quiz?". SC-13 정답 수·정답률·틀린 단어·Review wrong words·Play again·Back to home |
| `A/ui/home/HomeScreen.kt`, `A/ui/settings` | 홈 Quiz 가로 타일(확정 디자인 `.tile.wide`). 설정 Quiz grading 칩(Instant / Check first)과 설명 |

## 요구 ID와 테스트

| 요구 | 테스트 | 실행 위치 |
| --- | --- | --- |
| MCQ-01 | QuizPolicyTest › `randomIncludesUnlearned`(문장 없는 카드는 제외) | JVM |
| MCQ-02 | `mistakeNeedsLevelOneTwoAndMissedBefore` | JVM |
| MCQ-03·07 | `categoryCountsPerCategory`(10/7/3), `shortPoolReportsAvailableCount`; QuizViewModelTest › `startShowsCountsPerModeAndCategory`; QuizFlowTest › `finishingShowsTheResult`(3문제 안내) | JVM, API 26/37 |
| MCQ-04 | `optionsAreFourDistinctWithOneAnswer`(한글 없는 문장, 정답 위치가 바뀜) | JVM |
| MCQ-05 | `confusablePairsNeverShareOptions`(30개 seed × 20문제) | JVM |
| MCQ-06 | `oneQuestionPerCardPerQuiz` | JVM |
| MCQ-08 | `sameCategoryDistractorsComeFirst`, `noValidOptionsSkipsQuestion`(같은 뜻도 오답 보기에서 제외) | JVM |
| MCQ-09 | `answerCommitsOnceEvenOnDoubleTap`; QuizFlowTest › `instantAnswerIsSavedOnceAndCountsTheDay`(답한 뒤 다른 보기를 눌러도 이력 1개) | JVM, API 26/37 |
| MCQ-10 | `leavingMidQuizKeepsAnswered`; QuizFlowTest(Keep going / Leave quiz, 남은 문제는 기록 없음) | JVM, API 26/37 |
| MCQ-11 | LearningReducerTest › `quizAnswerUsesQuizLevelsAndCountsTowardStudyDay`, `quizAnswerLeavesTheSwipeSessionAlone`; `wrongAnswerShowsBothAndStartsAtLevelOne`; `resultShowsAccuracyAndReviewsWrongWords`(2/3, 67%, 틀린 단어로 복습 세션) | JVM |
| MCQ-12 | `checkModeSubmitsOnlyOnConfirm`; SettingsViewModelTest › `gradingIsAPreferenceResetKeeps`; PreferencesStoreTest › `learningResetKeepsPreferences`(실제 Room); QuizFlowTest › `checkFirstSavesOnlyOnCheck` | JVM, API 26/37 |
| AC-31 | QuizBankValidatorTest › `bundledBankMatchesThePrototype`(quiz-bank.js와 같고 해시 일치), `damagedBankIsUnavailableNeverPartial` | JVM |
| AC-32 | `quizAnswerCountsTowardStudyDay`; QuizFlowTest(기기 오늘 날짜 1, 홈 Today 1 / 10 words) | JVM, API 26/37 |
| 스와이프 Undo 만료 | `quizAnswerEndsTheSwipeUndo` | JVM |
| 은행 읽기 실패 | `unreadableBankCannotStart` | JVM |

## TDD 증거

로그는 git에서 제외되는 저장소 루트 `artifacts/phase-10c/`에 있다.

| 단계 | 명령 | 결과 |
| --- | --- | --- |
| RED domain | `.\gradlew.bat :domain:test` | 정책은 빈 결과, AnswerQuiz는 거절인 상태. 99개 중 10개 실패. 예: `expected Applied for AnswerQuiz(…), got Rejected(reason=INVALID_STATE)`, `expected:<[g01, g02]> but was:<[]>` |
| RED data | `.\gradlew.bat :data:testDebugUnitTest` | 어댑터는 항상 MISSING. 26개 중 2개 실패 |
| RED app | `.\gradlew.bat :app:testDebugUnitTest` | QuizViewModel 빈 함수. 97개 중 9개 실패 — 메시지는 `red-jvm-messages.txt` |
| GREEN | 위 구현 | 아래 최종 결과 |

**최종 GREEN.** `android/`에서 실행했다. 에뮬레이터는 한 번에 하나씩 띄웠다.

```text
.\gradlew.bat :domain:check :data:check :app:check :app:assembleDebug → BUILD SUCCESSFUL (green-check.log)
ANDROID_SERIAL=emulator-5556 … :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest → data 19/19, app 51/51, exit 0 (green-api37.log)
ANDROID_SERIAL=emulator-5554 … 같은 명령 → data 19/19, app 51/51, exit 0 (green-api26.log)
```

| 결과 | 테스트 수 · 실패 |
| --- | --- |
| JVM 합계 | 223 · 0 (domain 99 / data 26 / app 98) |
| data instrumented | API 26 19 · 0, API 37 19 · 0 |
| app instrumented | API 26 51 · 0, API 37 51 · 0 (QuizFlow 3 추가) |

화면 확인: API 37에서 퀴즈 시작(`quiz-start2-api37.png`)과 오답 뒤 문제 화면(`quiz-question-api37.png`)을 캡처해 HTML과 비교했다. 오답 뒤 Mistakes 수가 0→1로 바뀌는 것도 확인했다.

## 기기·버전

`SignSwipe_API26`(Android 8.0.0, emulator-5554), `SignSwipe_API37`(Android 17, emulator-5556), 헤드리스. 새 의존은 없다(`kotlin.random`).

## 결정·계획과의 차이

1. **같은 문제 두 번 제출(MCQ-09)**: 계획의 "같은 itemId는 receipt로 한 번만"을, 화면이 한 문제에 한 번만 명령을 만들고(저장 중·답한 뒤에는 무시) 저장소가 같은 명령 id를 한 번만 반영하는 두 단계로 지켰다. 같은 itemId를 다른 퀴즈에서 다시 푸는 것은 새 답이다.
2. **Review wrong words의 범위**: 세션 복습 범위(`ReviewScope.Session`)를 이름 "quiz"로 재사용해 틀린 카드 중 아직 복습 대상인 것만 고른다. 새 범위 종류는 만들지 않았다.
3. **오답 보기의 뜻 비교**: 프로토타입처럼 같은 뜻의 단어를 오답 보기에서 빼기 위해 언어 팩의 영어 뜻을 정책에 넘긴다(뜻이 없으면 이 조건은 생략).
4. **schema v1 열 추가**: 배포 전이라 계획대로 마이그레이션 없이 `app_preferences.quizGrading`을 추가했다. 이전 Phase APK로 만든 개발용 DB는 앱을 다시 설치해야 한다(P14 배포 후 migration).

## 잔여 이슈·다음 Phase 인계

| 항목 | 소유·조건 |
| --- | --- |
| 퀴즈 피드백의 Listen | P11 |
| 일본어 문제 문장·검수 | P16·P17 |
| Back 우선순위(퀴즈 나가기 대화상자) 전체 회귀 | P13 |
