# Phase 8 — 전체 보기·자유 학습·복습

기준일: 2026-10-25. 범위는 [구현 계획](../../../docs/superpowers/plans/2026-10-20-android-implementation-plan.md)의 **Phase 8만**이다.

- 기준은 SRS SEL-10·QUIZ-12와 HTML 프로토타입 `src/app.js`(`browse`, `requestSession`의 REVIEW/BROWSE, `session-review`)다.
- 홈은 아직 Phase 4의 카테고리 캐러셀 화면이다. 확정 디자인 홈(인사·연속 카드·Review/All signs 타일)은 P10B에서 다시 구성하고, 이번 Phase는 기존 홈의 Review·Browse all signs·Browse this category를 실제로 연결했다.

## 구현 결과

| 영역 | 내용 |
| --- | --- |
| `D/application/ObserveReviewAvailability.kt` | `nextDueAfter(records, now)`: 아직 오지 않은 가장 이른 복습 시각. 지금 정확히 도래한 카드는 이미 ready이므로 `now`보다 큰 시각만 본다 |
| `A/ui/home/HomeViewModel.kt` | 저장 상태가 바뀔 때마다 다음 도래 시각까지 기다렸다가 ready를 다시 센다(`collectLatest` + `delay`, 주입된 Clock 기준). `refresh()`는 화면 resume에서 호출해 잠든 사이 지난 시각을 반영한다. `startReview()`는 Review(All), `browse(categoryId)`는 SC-03을 연다. 활성 세션이 있으면 DG-02를 거친다 |
| `A/ui/catalog/{BrowseViewModel,BrowseScreen}.kt` | 카테고리 칩, ID 순 10개 묶음(10/7/3), 한국어 단어와 상태 점(Known·Review·New, 뜻 없음), Start this set. 시작은 BROWSE 요청이며 이미 아는 카드·날짜 전 카드도 포함한다(SEL-10). 활성 세션이 있으면 저장소의 `ACTIVE_SESSION_EXISTS` 거절을 받아 같은 DG-02 질문을 띄운다 |
| `A/ui/learning/LearningViewModel.kt`, `SessionSummaryScreen.kt` | 결과 화면 Review again = Review(Session(이번 세션, 이번 세션의 REVIEW 카드)). 끝난 세션을 대체하므로 질문 없이 시작하고 새 세션으로 이동한다. 실패는 `START`로 Retry/Cancel |
| `A/ui/components/ReplaceSessionDialog.kt` | 홈의 DG-02 대화상자를 홈·전체 보기가 함께 쓰도록 옮겼다 |
| `A/ui/navigation/{Route,AppCoordinator,AppScreen}.kt` | `Route.Browse(categoryId)`, `openBrowse()`. Back은 홈으로 |

## 요구 ID와 테스트

| 요구 | 테스트 | 실행 위치 |
| --- | --- | --- |
| SEL-10 | BrowseViewModelTest › `browseIncludesNotYetDueKnown`(30일 뒤 복습인 5단계 카드도 묶음에 포함), `setsAreTenSevenThree`; ReviewScopeTest › `allSignsStartsAKnownSetAgain`(Known g18 포함, 목록에 뜻 없음) | JVM, API 26/37 |
| QUIZ-12 | HomeViewModelTest › `readyUpdatesAtExactDueTime`(4,999ms 전 9개, 정확한 시각 10개), `resumeRefreshesReady`; ObserveReviewAvailabilityTest | JVM |
| 두 복습 범위 | LearningViewModelTest › `homeReviewDiffersFromSessionReview`; HomeViewModelTest › `homeReviewStartsEveryReviewCard`(날짜 전 복습 허용); ReviewScopeTest › `homeReviewDiffersFromSessionReview`(세션 복습 g15·g20, 홈 복습 g11·g15·g20) | JVM, API 26/37 |
| 결과 수 | `summaryCountsExcludeSkipped`(본 수 = Known + Review, 건너뛴 사진은 따로) | JVM |
| DG-02 공유 | `startSetWithActiveSessionAsksFirst`(취소는 그대로, 새로 시작하면 BROWSE) | JVM |
| 목록 정답 비노출 | `wordsShowStatusButNoMeaning` | JVM |

## TDD 증거

로그는 git에서 제외되는 저장소 루트 `artifacts/phase-8/`에 있다.

| 단계 | 명령 | 결과 |
| --- | --- | --- |
| RED JVM | `.\gradlew.bat :domain:test :app:testDebugUnitTest --continue` | `nextDueAfter`는 항상 null, BrowseViewModel·홈의 refresh/startReview/browse·reviewAgain은 빈 함수. domain 74개 중 1개, app 62개 중 9개 실패. 예: `a card due exactly now is already ready expected:<1500> but was:<null>` — `red-jvm-messages.txt`. `summaryCountsExcludeSkipped`는 기존 동작이라 처음부터 통과했다 |
| GREEN | 위 구현 | 아래 최종 결과 |

**최종 GREEN.** `android/`에서 실행했다. 에뮬레이터는 한 번에 하나씩 띄웠다.

```text
.\gradlew.bat :domain:check :data:check :app:check :app:assembleDebug → BUILD SUCCESSFUL (green-check.log)
ANDROID_SERIAL=emulator-5554 … :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest → data 18/18, app 41/41 (green-api26.log)
ANDROID_SERIAL=emulator-5556 … 같은 명령 → data 18/18, app 41/41, exit 0 (green-api37.log)
```

| 결과 | 테스트 수 · 실패 |
| --- | --- |
| JVM 합계 | 156 · 0 (domain 74 / data 20 / app 62) |
| data instrumented | API 26 18 · 0, API 37 18 · 0 |
| app instrumented | API 26 41 · 0, API 37 41 · 0 (ReviewScope 2 추가) |

## 기기·버전

`SignSwipe_API26`(Android 8.0.0, emulator-5554), `SignSwipe_API37`(Android 17, emulator-5556), 헤드리스. 새 의존은 없다(`LifecycleResumeEffect`는 기존 lifecycle-runtime-compose).

## 결정·계획과의 차이

1. **`ObserveReviewAvailability`는 순수 함수**: 계획의 "Clock과 주입된 scheduler"는 ViewModel의 코루틴(테스트에서는 가상 시계)과 주입된 `EpochClock`으로 구현했다. 알림·서버는 없다.
2. **활성 세션 판단**: 전체 보기는 화면이 가진 상태로 미리 판단하지 않고, 시작을 시도해 저장소가 `ACTIVE_SESSION_EXISTS`로 거절하면 질문을 띄운다. 오래된 화면 상태로 잘못 교체하는 경우가 없다.
3. **홈 디자인**: Review·Browse 진입점은 기존 캐러셀 홈에 연결했다. 확정 디자인 홈은 P10B 범위다.

## 잔여 이슈·다음 Phase 인계

| 항목 | 소유·조건 |
| --- | --- |
| 확정 디자인 홈의 Review·All signs 타일 | P10B |
| 퀴즈 결과의 Review wrong words(Mistake 범위) | P10C |
| My words 탭 | P9 |
