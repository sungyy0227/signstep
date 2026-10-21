# Phase 5 — 실제 카드 덱·정답·완료

기준일: 2026-10-21. 범위는 [구현 계획](../../../docs/superpowers/plans/2026-10-20-android-implementation-plan.md)의 **Phase 5만**이다. 화면 기준은 Warm 디자인 HTML(`98b5114`)의 SC-04 학습, DG-01 정답 시트, SC-05 결과다. 스와이프(P6), Undo·사진 확대(P7), 세션 복습(P8), 음성 재생(P11)은 구현하지 않았다. 브랜치는 `codex/android-phase-1`을 이어서 사용했다.

## 구현 결과

| 영역 | 내용 |
| --- | --- |
| `LearningUiState` | Loading / ReadFailure / Empty / Question / AnswerPending / Summary. **모든 상태를 저장된 학습 상태에서 만든다**: 정답 시트는 `pendingAnswer`가 결정하고(별도 커서 없음), 미확인 답이 결과보다 우선이다. Question과 덱 카드 타입에는 뜻·맥락 필드가 아예 없다(QUIZ-01). |
| `LearningViewModel` | `classify(status)`, `acknowledgeAnswer()`, `retry()`, `cancelFailure()`, `close()`, `finishSummary()`. 명령은 Phase 3의 `LearningCoordinator`를 거친다. 저장이 끝날 때까지 버튼이 잠기고 중복 입력은 무시된다. 실패하면 질문이나 시트를 그대로 두고 Retry는 같은 envelope를 다시 보낸다. 결과 화면에서 홈으로 가면 Undo token이 만료된다. |
| SC-04 `LearningScreen`, `CardDeck` | 닫기·카테고리 제목·"1 / 10"·Undo(비활성, P7)·진행 막대·질문·실제 다음 사진 최대 2장(HTML과 같은 깊이별 이동·축소·투명도)·지역 태그·Don’t know(주황)/I know it(초록) 둥근 버튼·안내 문구. 사진은 간판이 보이도록 위쪽 30% 기준으로 잘림 |
| DG-01 `AnswerSheet` | 분류한 같은 사진, "Here’s what it means", 한국어 원문(38sp), 뜻, 맥락, Listen 자리, "Added to your review signs.", Got it, next sign / 마지막이면 See my results. **모달**: Back과 바깥 탭으로 닫히지 않아 미확인 답이 유지됨(PRD 8.2) |
| Listen 자리 | 선택된 음성(선호 저장값, 기본 부끄)에 그 카드 음원이 있는지 `CatalogPort.availableAudio`로 판단한다. 현재 APK에는 음원이 없으므로(P11) 비활성 + "Audio unavailable"이다. 다른 음성으로 대체하지 않고 자동 재생도 없다 |
| SC-05 `SessionSummaryScreen` | Session complete, "N signs", I know it / Review again 링, 건너뛴 수(있을 때), 복습할 표현과 뜻 목록 또는 "No signs marked for review in this session.", Review again(비활성, P8)·Home 둥근 버튼 |
| Empty / ReadFailure | 세션이 없거나 사진을 모두 건너뛴 경우 "No available signs in this session." + Back to home. 읽기 오류는 홈 복귀만 |
| 공통 | 아이콘 repeat·home·speaker 추가(HTML path), 결과·정답용 type/size 토큰 추가, "N sign(s)"·"Review these N signs again"은 plurals |

## 요구 ID와 테스트

| 요구 | 테스트 | 실행 위치 |
| --- | --- | --- |
| QUIZ-01 답 사전 비공개 | LearningViewModelTest › `rightNeverRevealsMeaning`(질문 상태에 뜻 없음); RecallFlowTest › `leftRevealsOnlyAfterSave`(분류 전 화면의 모든 text·content description에 "Coffee"·맥락·"커피"·kicker 없음) | JVM, API 26/37 |
| QUIZ-02 오른쪽 | `rightNeverRevealsMeaning` (VM: g02로 이동, 진행 0→1, pending 없음; 기기: "2 / 10", DB KNOWN) | JVM, API 26/37 |
| QUIZ-03 왼쪽은 저장 후에만 공개 | LearningViewModelTest › `leftRevealsOnlyAfterSave`(commit을 막아 둔 동안 Question+saving, 열면 AnswerPending·같은 사진·순번 1); RecallFlowTest › `leftRevealsOnlyAfterSave`(DB pending g01·REVIEW) | JVM, API 26/37 |
| QUIZ-04/05 | LearningViewModelTest › `pendingAnswerBlocksClassifyUntilConfirmed`(답이 열린 동안 분류 commit 0, 확인은 날짜 불변) | JVM |
| QUIZ-06 마지막 왼쪽 | LearningViewModelTest › `lastLeftWaitsBeforeSummary`; RecallFlowTest › `lastLeftWaitsBeforeSummary`(DB COMPLETED+pending g20인데도 See my results 먼저, 이후 결과 3 signs·공방/Craft workshop) | JVM, API 26/37 |
| QUIZ-07 실제 뒷카드 | LearningViewModelTest › `deckUsesNextRealCards`(g15·g18·g20 → g18·g20 → g20); RecallFlowTest › `deckUsesNextRealCards`(preview 2→1→0) | JVM, API 26/37 |
| ER-01 분류 저장 실패 | LearningViewModelTest › `classifyFailureKeepsTheAnswerHidden`; LearningFailureUiTest › `failedChoiceKeepsTheQuestionAndHidesTheAnswer`(오류 문구, 버튼 비활성, 정답 kicker 없음) | JVM, API 26/37 |
| ER-02 확인 저장 실패 | LearningViewModelTest › `acknowledgeFailureKeepsTheAnswerOpen`(Cancel이 확인을 만들지 않음); LearningFailureUiTest › `failedConfirmationKeepsTheAnswerOpen` | JVM, API 26/37 |
| 저장 잠금·중복 입력 | LearningViewModelTest › `doubleTapSavesOneChoice` | JVM |
| 결과 이탈 시 Undo 만료 | LearningViewModelTest › `summaryHomeEndsTheUndoWindow` | JVM |
| GREEN: 버튼만으로 10개 완주 | RecallFlowTest › `buttonsCompleteATenSignSession`(왼쪽 5·오른쪽 5, 기록 10·COMPLETED·pending 없음, 홈 "5 learned · 5 to review · 10 new") | API 26/37 |

## TDD 증거

로그는 git에서 제외되는 저장소 루트 `artifacts/phase-5/`에 있다. 화면 composable과 상태 타입을 먼저 만들고, ViewModel은 항상 Loading을 내고 동작하지 않는 stub으로 실행했다.

| 단계 | 명령 | 결과 |
| --- | --- | --- |
| RED JVM | `.\gradlew.bat :app:testDebugUnitTest --tests "com.koreansignswipe.learning.LearningViewModelTest"` | 9/9 실패 — 예: `expected Question, got Loading`, `doubleTapSavesOneChoice expected:<1> but was:<0>` (`red-jvm-messages.txt`) |
| RED 기기 | `.\gradlew.bat :app:connectedDebugAndroidTest --continue` | API 26·37 각 17개 중 8개 실패: RecallFlowTest 5개 전부, 그리고 학습 화면을 확인하는 Phase 4 StartSessionTest 3개(stub이 Loading만 내므로). LearningFailureUiTest 2개는 상태를 직접 그리는 UI 테스트라 이미 만든 composable로 통과했다. 이 단계의 RED 근거로 세지 않는다 (`red-device-messages.txt`) |
| GREEN 중 고친 테스트 결함 3건 | — | ① JVM 테스트가 ViewModel을 필드로 만들어 test Main dispatcher 설치 전에 scope가 생겼다 → `by lazy`. stub은 어차피 항상 Loading이라 RED 결과는 같다. ② 둥근 버튼의 보이는 라벨은 HTML처럼 접근성에서 숨기므로 기기 테스트가 라벨 text 대신 content description으로 찾게 했다. 실제 화면에서 버튼과 라벨이 모두 보임을 캡처로 확인했다. ③ API 26에서 홈 carousel이 나타나기 전에 점 버튼을 누르는 경합이 한 번 생겼다(단독 3회 재실행은 모두 통과) → 공통 단계가 점 버튼 존재를 먼저 기다림. 앱 코드 변경 없음 |
| 구현 중 단순화 | — | 해설·음원 가용성을 카탈로그와 함께 한 번 읽어 상태 계산을 순수 함수로 만들었다(`mapLatest` 제거) |

**최종 GREEN.** `android/`에서:

```text
.\gradlew.bat :domain:check :data:check :app:check :app:assembleDebug        → BUILD SUCCESSFUL, exit 0 (green-check.log)
.\gradlew.bat :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest → BUILD SUCCESSFUL, exit 0 (green-device.log)
node --test tests/*.test.cjs                      → 43/43 (저장소 루트)
node --test android/tools/learning-golden.test.cjs → 19/19
```

| 결과 | 테스트 수 · 실패 |
| --- | --- |
| JVM 합계 | 94 · 0 (domain 44, data 17, app 33 = DependencyRule 6, Home 7, Learning 9, AppCoordinator 3, LearningCoordinator 5, Onboarding 3) |
| data instrumented | API 26 16 · 0, API 37 16 · 0 |
| app instrumented | API 26 17 · 0, API 37 17 · 0 (Launch 2, SystemBar 1, ClockReplacement 1, StorageWiring 1, StartSession 5, RecallFlow 5, LearningFailureUi 2) |

- 아키텍처 검사 통과(UI·ViewModel은 domain 포트만 사용).
- Lint 오류 0. data 경고 0. app 경고 27로 Phase 4와 같은 구성(새 버전 알림 20, backup·아이콘 2, 영어 불변 `PluralsCandidate` 5). 이번에 생긴 미사용 문자열 1건은 지웠다.
- `index.html`·웹 코드는 바꾸지 않았다.

## 실제 APK 확인

두 에뮬레이터에 debug APK를 첫 설치 상태로 깔고 adb 입력으로 조작했다. 순서: 첫 안내 → Food & cafés 시작 → 질문(뒷카드 2장) → Don’t know → 정답 시트(커피 / Coffee / 맥락 / Listen 비활성) → Got it, next sign → "2 / 10" → 닫기 → Culture & stays에서 Start new session → I know it ×2 → Don’t know → See my results → 결과(2/1, 공방 · Craft workshop) → Home. 홈에는 "2 learned · 2 to review · 16 new"가 표시되고, 복습 대기 중인 g01 때문에 Food & cafés는 9 ready다. 두 기기 결과가 같았다. 원본 캡처는 `artifacts/phase-5/`에 있다.

| API 37 질문·뒷카드 | API 37 정답 | API 37 마지막 정답 |
| --- | --- | --- |
| ![](images/phase-05-api37-question.png) | ![](images/phase-05-api37-answer.png) | ![](images/phase-05-api37-last-answer.png) |

| API 26 다음 질문 | API 26 결과 | API 26 결과 뒤 홈 |
| --- | --- | --- |
| ![](images/phase-05-api26-next.png) | ![](images/phase-05-api26-summary.png) | ![](images/phase-05-api26-home-after.png) |

## 기기·버전

Phase 4와 같다: `SignSwipe_API26`(Android 8.0.0, emulator-5554), `SignSwipe_API37`(Android 17, emulator-5556), 1080×1920, en-US, 헤드리스. 새 의존은 없다.

## 결정·계획과의 차이

1. **계획 목록 외 파일**: `ui/learning/LearningUiState.kt`, `AI/learning/LearningFailureUiTest.kt`, `AI/flow/FlowSteps.kt`(Phase 4 StartSessionTest의 공통 단계를 옮김). `FixtureCatalog`가 합성 해설("Meaning of 커피")을 돌려주도록 바꿨다. 실제 영어 문구는 기기 테스트가 실제 assets로 확인한다.
2. **다른 Phase 소유 동작**: Undo 버튼은 비활성이고 시트·결과의 Undo 링크는 아직 없다(P7). 결과의 Review again은 비활성이다(P8). 사진 확대·Expand 버튼(P7), 사진 오류·Skip(P10), 스와이프(P6)는 없다. 정답 시트 뒤 배경에는 분류한 사진만 보이고 뒷카드는 그리지 않는다.
3. **Back**: 정답 시트가 열린 동안 Back은 시트를 닫지 않는다(미확인 답 유지). 그 밖의 화면 Back은 아직 OS 기본 동작이다(P13).
4. **해설 읽기 실패**: 뜻 대신 "Couldn’t load the meaning."을 보여주고 맥락은 생략한다. 재시도·영어 fallback 안내는 P17(LOC-09/10)이다.

## 잔여 이슈·다음 Phase 인계

| 항목 | 소유·조건 |
| --- | --- |
| 좌우 스와이프·경계·드래그 스탬프 | P6 (`CardDeck`에 연결, 같은 `classify`) |
| Undo 3곳·사진 전체 보기 | P7 (`LearningCoordinator.undoLast()`가 이미 있음) |
| 세션 복습·전체 복습·자유 학습 | P8 |
| 실제 음원 재생 | P11 (Listen 자리와 가용성 판단은 연결됨) |
| 사진 로딩 캐시·메모리 측정 | P15 |
