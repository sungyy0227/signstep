# Phase 7 — Undo와 사진 전체 보기

기준일: 2026-10-25. 범위는 [구현 계획](../../../docs/superpowers/plans/2026-10-20-android-implementation-plan.md)의 **Phase 7만**이다.

- 기준은 SRS FR-26·UND-01~05·GST-10·AC-26과 HTML 프로토타입 `src/app.js`(`undoLast`, `changeToReview`, `knownCheck`, `openPhoto`)다.
- 음원 재생(P11)이 없으므로 "확대 시 재생 중단" 회귀는 P11에서 추가한다.
- 브랜치는 `codex/android-phase-1`을 이어서 사용했다.

## 구현 결과

| 영역 | 내용 |
| --- | --- |
| `D/model/LearningCommand.kt` | `CorrectKnownToReview(token, cardId)` 추가. 거절 사유 `INVALID_CORRECTION` 추가 |
| `D/policy/LearningReducer.kt` | 정정은 토큰의 이전 상태(I know it 직전)에서 같은 카드를 REVIEW로 다시 분류하는 **한 번의 전이**다. 그래서 기록·이력·세션 결과가 왼쪽 선택과 같고(정답 수가 늘지 않음), 새 Undo 토큰은 I know it 이전 상태를 가리킨다. 토큰이 최신 분류가 아니거나, 다른 카드이거나, 직전 선택이 KNOWN이 아니거나, 답이 열려 있으면 거절한다. Undo와 같은 "최신 분류" 검사를 `isLatest`로 공유한다 |
| `R/storage/LearningStateCodec.kt` | 명령 digest에 `CORRECT_KNOWN_TO_REVIEW` 추가(같은 id·다른 내용 거절이 정정에도 적용됨) |
| `A/ui/navigation/LearningCoordinator.kt` | `correctToReview(cardId)`: 메모리 토큰이 그 카드의 것일 때만 실행. 성공하면 Issue 효과로 토큰이 교체된다 |
| `A/ui/learning/LearningViewModel.kt` | `undo()`(세 진입점 공통), `classify(status, viaButton)`, `correctToReview()`, `openPhoto()`/`closePhoto()`. 버튼 KNOWN이 저장되고 세션이 아직 진행 중일 때만 4초 확인(KnownCheck)을 띄운다. 다음 명령·Undo·화면 나가기·4초 경과로 닫힌다. 사진이 열려 있으면 분류하지 않는다. 실패는 `UNDO`·`CORRECT`로 구분해 Retry가 같은 envelope를 다시 보낸다 |
| `A/ui/learning/LearningScreen.kt` | 상단 Undo 활성화, `.check-toast`(검은 띠, 한국어·뜻, "I didn’t know", TalkBack polite live region), 오류별 문구, 사진 뷰어 오버레이. 버튼과 스와이프를 `choose`/`classify`로 구분 |
| `A/ui/learning/AnswerSheet.kt`, `SessionSummaryScreen.kt` | "Undo this swipe", "Undo last swipe"와 Undo 실패 Retry/Cancel |
| `A/ui/learning/CardDeck.kt` | 사진 탭(SwipePolicy의 Tap) 또는 오른쪽 위 Expand 버튼으로 SC-09를 연다 |
| `A/ui/photo/{ZoomState,ZoomGestureAdapter,PhotoViewer}.kt` | 1.0~4.0배, 버튼 0.5씩, Reset view, 핀치, 확대 상태에서만 이동(사진 가장자리 안), 원본 해상도 디코딩, 어두운 배경. 뷰어가 모든 터치를 받아 아래 덱에 전달되지 않는다. 닫기 버튼과 Back은 뷰어만 닫는다 |
| `A/ui/theme`, `RES/values/strings.xml` | 아이콘(expand·plus·minus 등)과 HTML 문구 |

## 요구 ID와 테스트

| 요구 | 테스트 | 실행 위치 |
| --- | --- | --- |
| UND-01·02 | LearningReducerTest › `undoRestoresPreviousDates`; UndoFlowTest › `undoRestoresPreviousDates`(Room에서 이전 상태와 같고 revision은 증가) | JVM, API 26/37 |
| UND-03·04 | LearningViewModelTest › `undoFromQuestionPendingAndSummary`; UndoFlowTest › `undoFromPendingAndSummary` | JVM, API 26/37 |
| UND-05 | `secondUndoRejected`(JVM·기기) | JVM, API 26/37 |
| Undo 저장 실패 | `undoFailureKeepsTheChoice` | JVM |
| AC-26 정정 | LearningReducerTest › `didntKnowCorrectsAtomicallyToReview`, `undoAfterCorrectionRestoresBeforeKnown`, `correctionNeedsTheLatestKnownChoice`; LearningViewModelTest 같은 이름 2개; KnownCorrectionTest › `didntKnowOpensTheAnswerThenNext`(commit 1회, 정답 0·오답 1, 세션 결과 1개), `undoAfterCorrectionRestoresBeforeKnown` | JVM, API 26/37 |
| FR-26 4초 확인 | `buttonKnownShowsCheckForFourSeconds`(JVM은 가상 시계 3,999ms/4,000ms, 기기는 실제 시간), `knownCheckClosesOnNextChoiceUndoAndLeaving`, `lastCardButtonKnownSkipsCheck`, `swipeKnownShowsNoCheck`, `correctionSaveFailureKeepsKnown` | JVM, API 26/37 |
| GST-10·SC-09 | ZoomStateTest 5개; LearningViewModelTest › `closePhotoKeepsCard`; PhotoViewerTest › `expandZoomsByFiftyPointsAndResets`, `pinchNeverClassifies`(핀치·좌우 드래그 후 revision 그대로), `closePhotoKeepsCard`(닫기 버튼과 Back) | JVM, API 26/37 |
| QUIZ-02 (FR-26으로 좁힘) | RecallFlowTest › `rightNeverRevealsMeaning`: 계획 5절의 요구 변경대로 "KNOWN은 정답 화면을 열지 않고 다음 카드 뜻이 없다"로 바꿨다. 버튼 뒤 직전 카드 확인은 허용 예외다 | API 26/37 |

## TDD 증거

로그는 git에서 제외되는 저장소 루트 `artifacts/phase-7/`에 있다.

| 단계 | 명령 | 결과 |
| --- | --- | --- |
| RED JVM | `.\gradlew.bat :domain:test :app:testDebugUnitTest --continue` | 정정 명령은 항상 거절, ViewModel의 undo/correct/openPhoto는 빈 함수, ZoomState는 값을 바꾸지 않는 상태. domain 73개 중 2개, app 52개 중 13개 실패. 예: `expected Applied for CorrectKnownToReview(…)`, `one commit for the whole correction expected:<3> but was:<2>`, `expected:<UNDO> but was:<null>` — `red-jvm-messages.txt` |
| RED 기기 | — | 화면 연결을 JVM RED 뒤에 한 번에 했기 때문에 계측 테스트의 RED 실행은 따로 남기지 않았다. 대신 기존 `rightNeverRevealsMeaning`이 새 확인 토스트 때문에 실패하는 것을 API 37에서 확인했고(요구 변경 대상), 계획대로 의미를 좁혀 고쳤다 |
| GREEN | 위 구현 | 아래 최종 결과 |

**최종 GREEN.** `android/`에서 실행했다. 에뮬레이터는 한 번에 하나씩 띄웠다.

```text
.\gradlew.bat :domain:check :data:check :app:check :app:assembleDebug   → BUILD SUCCESSFUL (green-check.log)
ANDROID_SERIAL=emulator-5556 … :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest → data 18/18, app 39/39 (green-api37.log)
ANDROID_SERIAL=emulator-5554 … 같은 명령 → data 18/18, app 39/39, exit 0 (green-api26.log)
```

| 결과 | 테스트 수 · 실패 |
| --- | --- |
| JVM 합계 | 145 · 0 (domain 73 / data 20 / app 52) |
| data instrumented | API 26 18 · 0, API 37 18 · 0 |
| app instrumented | API 26 39 · 0, API 37 39 · 0 (Undo 3, 정정 4, 사진 3 추가) |

## 기기·버전

`SignSwipe_API26`(Android 8.0.0, emulator-5554), `SignSwipe_API37`(Android 17, emulator-5556), 헤드리스. 새 의존은 없다.

## 결정·계획과의 차이

1. **정정 = 이전 상태에서 다시 분류**: 계획의 "Undo snapshot 복원 + 오답 규칙 + pendingAnswer"를 리듀서의 기존 분류 경로를 토큰의 이전 상태에 적용하는 방식으로 만들었다. 단계·횟수·이력 계산이 왼쪽 선택과 완전히 같아진다.
2. **확인 토스트의 위치**: HTML처럼 사진 아래쪽에 고정했다(움직이는 카드가 아님). 마지막 사진은 바로 결과로 가므로 띄우지 않는다.
3. **사진 설명 문구**: HTML은 학습 화면의 확대 사진 대체 텍스트에 한국어 단어를 넣지만, 정답 노출이 되므로 Android는 "Korean storefront sign"을 쓴다.
4. **확대 상태 보존**: 확대율은 화면 회전 등에서 rememberSaveable로 유지하고, 뷰어가 열린 카드 자체는 ViewModel 메모리에 둔다(저장하지 않음).

## 잔여 이슈·다음 Phase 인계

| 항목 | 소유·조건 |
| --- | --- |
| 결과 화면의 "Review again"(세션 복습) | P8 |
| 상세 화면에서 같은 사진 뷰어 사용 | P9 |
| 사진을 열거나 Undo할 때 재생 중단 | P11 |
| Back 우선순위 전체(뷰어 > 답 > 학습) 회귀 | P13 |
