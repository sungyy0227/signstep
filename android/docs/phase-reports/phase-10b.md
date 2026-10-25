# Phase 10B — 연속 학습·하루 목표·학습 달력

기준일: 2026-10-25. 범위는 [구현 계획](../../../docs/superpowers/plans/2026-10-20-android-implementation-plan.md)의 **Phase 10B만**이다.

- 기준은 SRS FR-27·5.4절, 설계서 STK-01~08·AC-27/28과 HTML 프로토타입 `src/learning.js`(`studyDays`, `streak`, `weekKeys`)·`src/app.js`(`home`, `weekStrip`, `summary`, `streakScreen`)다.
- 퀴즈 답의 학습일 포함과 홈의 Quiz 타일은 P10C다.

## 구현 결과

| 영역 | 내용 |
| --- | --- |
| `D/model/StudyDays.kt` | `LocalDateKey`(yyyy-MM-dd, 실제 날짜만 유효), `DayMark`, `StreakSummary`(current·best·todayCount·goal·week, goalMet·toGo 계산) |
| `D/model/LearningState.kt` | `studyDays: Map<LocalDateKey, Int>`. 수가 1 미만이면 불변식 위반 |
| `D/port/LocalDateProvider.kt`, `R/time/SystemLocalDateAdapter.kt` | 처리 시각을 그 순간의 기기 시간대 날짜로 바꾼다. 저장된 날짜는 다시 계산하지 않는다 |
| `D/policy/LearningReducer.kt`, `D/application/ExecuteLearningCommand.kt` | 분류 전이가 처리 시각의 현지 날짜 수를 1 늘린다. 날짜는 실행기가 처리 시각과 함께 한 번 정해 envelope의 다음 상태에 들어가므로 Retry가 다시 계산하지 않는다. Undo는 이전 상태 전체를 되돌려 날짜 수도 돌아가고(0이면 날짜가 사라짐), 정정은 I know it 이전 상태에서 다시 분류하므로 그날 수가 그대로이며, Reset은 빈 상태다 |
| `D/policy/StreakPolicy.kt` | 오늘(또는 오늘이 아직 비었으면 어제)부터 거꾸로 이어진 날 수, 전체 기록의 최장 연속, 월요일 시작 이번 주, 한 달 달력 |
| `R/storage/LearningStateCodec.kt` | aggregate 한 행의 `studyDays` 필드. 비어 있으면 쓰지 않아 기존 payload·digest가 그대로다. 필드가 없는 예전 행은 빈 학습일, 잘못된 날짜·0 이하·숫자 아님은 손상 |
| `A/ui/home/HomeScreen.kt`, `HomeViewModel.kt` | 확정 디자인으로 다시 구성: 로고·Sign Swipe, Good morning/afternoon/evening!, 연속 카드(불꽃·N-day streak·Best·이번 주 7칸·Today x / 10 words·n to go/Goal met·막대, 누르면 SC-10), Continue learning(카테고리 · word i of n) 또는 Start learning(카테고리 칩과 준비 수, Start 카테고리), Review n·All signs 타일, 하단 3탭 |
| `A/ui/learning/SessionSummaryScreen.kt` | 결과 머리: 불꽃, N-day streak!, "Session complete · x of 10 today(또는 today’s goal met) · n signs", 이번 주 칸 |
| `A/ui/streak/{StreakViewModel,StreakScreen,StreakParts}.kt` | SC-10: N days와 안내 문장, Best streak·이번 달 학습일·분류 수, 월 달력(목표 달성·학습·오늘·미래 표시, 첫 학습 달까지 이전 달, 이번 달까지 다음 달), 범례, 하루 계산 안내. 알림·배지·자동 세션 없음 |

## 요구 ID와 테스트

| 요구 | 테스트 | 실행 위치 |
| --- | --- | --- |
| STK-01 | StreakPolicyTest › `firstClassificationOfDayStartsStudyDay`; LearningReducerTest › `choicesCountTowardTheLocalStudyDay`(확인·건너뛰기는 세지 않음); StreakFlowTest › `homeShowsWeekAndTodayGoal`(실제 Room에 기기 오늘 날짜 1) | JVM, API 26/37 |
| STK-02 | `yesterdayKeepsStreakUntilTodayEnds` | JVM |
| STK-03 | `twoDayGapResetsToZero` | JVM |
| STK-04 | `undoToZeroRemovesStudyDay`; StreakFlowTest(Undo 뒤 학습일 없음) | JVM, API 26/37 |
| STK-05 | `correctionKeepsDayCount` | JVM |
| STK-06 | `resetClearsStudyDays`; StreakFlowTest › `calendarAndResetAndTabsBack`(Reset 뒤 Start a streak today) | JVM, API 26/37 |
| STK-07 | SystemLocalDateAdapterTest › `localMidnightSplitsDays`(서울 23:59/00:01), `theZoneAtTheMomentOfTheChoiceDecides` | JVM |
| STK-08 | `bestStreakAcrossHistory`(월 경계를 넘는 5일); LearningStateCodecTest › `studyDaysRoundTripAndOldRowsReadAsNone` | JVM |
| AC-27 | HomeViewModelTest › `homeShowsWeekAndTodayGoal`; LearningViewModelTest › `summaryShowsStreakAndGoal`; StreakFlowTest › `summaryShowsStreakAndGoal` | JVM, API 26/37 |
| AC-28 | StreakPolicyTest·StreakViewModelTest › `calendarMarksGoalStudiedTodayFuture`, `monthsGoBackToTheFirstStudiedMonthAndNotPastToday`, `heroMessageFollowsToday` | JVM |
| 탭 Back | StreakFlowTest(Settings에서 Back → 홈, 연속 화면 Go back → 홈) | API 26/37 |

## TDD 증거

로그는 git에서 제외되는 저장소 루트 `artifacts/phase-10b/`에 있다.

| 단계 | 명령 | 결과 |
| --- | --- | --- |
| RED domain/data | `.\gradlew.bat :domain:test :data:testDebugUnitTest --continue` | 상태 필드와 리듀서 날짜 인자만 있고 계산·저장은 없는 상태. domain 87개 중 9개, data 24개 중 3개 실패. `undoToZeroRemovesStudyDay`·`resetClearsStudyDays`는 날짜가 아예 쌓이지 않아 처음부터 통과했다 |
| RED app | `.\gradlew.bat :app:testDebugUnitTest --continue` | 홈·결과의 연속 요약과 StreakViewModel이 비어 있는 상태. 88개 중 7개 실패 — 메시지는 `red-jvm-messages.txt` |
| GREEN | 위 구현 | 아래 최종 결과 |

**최종 GREEN.** `android/`에서 실행했다. 에뮬레이터는 한 번에 하나씩 띄웠다.

```text
.\gradlew.bat :domain:check :data:check :app:check :app:assembleDebug → BUILD SUCCESSFUL (green-check.log)
ANDROID_SERIAL=emulator-5556 … :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest → data 19/19, app 48/48, exit 0 (green-api37.log, 조기 반환 수정 뒤 재실행)
ANDROID_SERIAL=emulator-5554 … 같은 명령 → data 19/19, app 48/48, exit 0 (green-api26.log)
```

| 결과 | 테스트 수 · 실패 |
| --- | --- |
| JVM 합계 | 199 · 0 (domain 87 / data 24 / app 88) |
| data instrumented | API 26 19 · 0, API 37 19 · 0 |
| app instrumented | API 26 48 · 0, API 37 48 · 0 (StreakFlow 3 추가) |

화면 확인: API 37에서 한 장 분류 뒤 홈(`home-api37.png`)과 연속 화면(`streak-api37.png`)을 캡처해 HTML 확정 디자인과 비교했다. 재생 아이콘을 HTML처럼 채운 삼각형으로, 비활성 아이콘 버튼을 40% 투명도로 맞췄다.

## 기기·버전

`SignSwipe_API26`(Android 8.0.0, emulator-5554), `SignSwipe_API37`(Android 17, emulator-5556), 헤드리스. 새 의존은 없다(java.time은 minSdk 26에서 기본 제공).

## 결정·계획과의 차이

1. **홈의 세션 교체 경로**: 확정 디자인(HTML)은 진행 중인 세션이 있으면 Continue learning만 보이고 카테고리 칩은 숨긴다. Android도 같게 했다. 그래서 DG-02는 Review·All signs(·P10C Quiz)에서 열리고, 기존 계측 테스트 `StartSessionTest.replaceCancelPreservesSession`은 All signs 경로로 바꿨다(교체 후 세션은 BROWSE).
2. **결과 화면**: HTML의 stat 카드 대신 Phase 5의 원형 숫자 표시를 유지하고, HTML의 연속 머리와 이번 주 칸을 위에 더했다. 결과 제목이 "N-day streak!"가 되어 계측 테스트는 "Session complete"를 포함하는 문장으로 기다리도록 바꿨다.
3. **실제 기기 시간대 변경 확인**: 시스템 날짜·시간대를 바꾸는 기기 조작은 하지 않았다. 대신 어댑터가 호출 순간의 시간대를 쓰는 것과 저장된 날짜를 다시 계산하지 않는 것을 JVM 테스트로 확인했다.
4. **컴포저블의 조기 반환 제거**: API 26에서 화면 정리(dispose) 중 Compose 슬롯 테이블 오류(ArrayIndexOutOfBounds)로 프로세스가 죽었다. 인라인 레이아웃 람다 안의 `return@Box`·`return@Column`과 홈 카드의 `return`을 if/else와 하위 컴포저블로 바꾼 뒤 두 기기에서 모두 통과했다.
5. **리듀서 날짜 기본값**: 테스트 편의를 위해 `reduce(...)`의 날짜 인자는 UTC 기본값을 갖는다. 제품 경로는 실행기만 리듀서를 부르며 항상 기기 날짜를 넘긴다.

## 잔여 이슈·다음 Phase 인계

| 항목 | 소유·조건 |
| --- | --- |
| 퀴즈 답도 학습일에 포함, 홈 Quiz 타일 | P10C |
| 날짜·월 이름의 일본어 표기 | P16 |
| 자정이 지나는 순간 열린 화면의 오늘 표시 갱신 | 현재는 다음 저장·화면 재진입·resume 때 갱신. P13에서 수명주기 회귀에 포함 |
