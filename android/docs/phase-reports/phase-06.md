# Phase 6 — 화면 경계에 맞춘 모바일 스와이프

기준일: 2026-10-24. 범위는 [구현 계획](../../../docs/superpowers/plans/2026-10-20-android-implementation-plan.md)의 **Phase 6만**이다.

- FR-26(오른쪽 누름 유지 미리보기, 커밋 `976f1f2`·`e20e97d`)과 확정 디자인(`bf01385`)이 반영된 계획·PRD·설계서를 기준으로 했다.
- I know it 버튼 뒤 4초 확인·I didn’t know 정정, Undo, 사진 확대는 Phase 7이다. 홈·결과·3탭·연속 학습은 Phase 10B다. 둘 다 구현하지 않았다.
- 브랜치는 `codex/android-phase-1`을 이어서 사용했다.
- 작업 도중 다른 세션에서 사용자 요청으로 에뮬레이터·adb·Gradle 데몬을 강제 종료했다. 재개할 때 작업 트리가 그대로인지 확인했다. 두 AVD는 snapshot 없이 정상 cold boot됐다(API 37 약 30초).

## 디자인 기준 변경 (회귀 아님)

Phase 4의 Warm 팔레트(bg `#fbf7f0`)를 사용자가 확정한 디자인(`src/styles.css :root`, 2026-10-24)으로 바꿨다.

| 항목 | Phase 4~5 | Phase 6 (확정 디자인) |
| --- | --- | --- |
| 색 토큰 | Warm bg #fbf7f0, 주황 review, 진한 초록 known | bg #ffffff, card #f5f6f8, card-2/line #eceef1, back #dfe2e6, ink #191b1f, text2 #4a5059, muted #6b7079, known #3a9468 / ink #2a7853 / soft #e3f2ea, review #c9342c / ink #b83229 / soft #f6dcda, streak 계열(P10B용) |
| 모양 | 카드 22dp, pill 버튼 | 카드 20dp, 학습 덱 24dp, 주 버튼 16dp·56dp, 칩 10dp |
| 둥근 버튼 | 테두리 원 | 테두리 없음: 왼쪽 연한 빨강 바탕 + 빨간 ✕, 오른쪽 초록 바탕 + 흰 ✓(초록 그림자), 라벨 #b83229 / #2a7853 |
| SC-01 | 가운데 정렬, 둥근 안내 아이콘 | 왼쪽 정렬, `간` 로고, 회색 예시 카드, Swipe left / Swipe right 안내 카드 2개("You know it. Hold to check the meaning.") |
| SC-04 | 제목 줄에 카테고리 | 닫기 · 가운데 `i / n` · Undo, 초록 진행선, 사진 위 New word·지역 칩, 안내 "Not sure? Swipe right and hold to check" |
| DG-01 | 아래쪽 시트(Dialog) | 학습 화면을 덮는 전체 화면: 위에 사진, 회색 단어 카드(Review tomorrow·지역·한국어·뜻·맥락·Listen), 아래 Got it, next sign 버튼 |
| `LaunchTest` 기대값 | 배경 RGB 251/247/240 | 255/255/255, 새 안내 문구 |

- 모든 색·모양·크기는 `ui/theme/Theme.kt`에 있고, 둥근 버튼·안내용 굵은 아이콘(선 굵기 2.6)은 `SignIcons`에 있다.
- 홈(SC-02)·결과(SC-05)·설정은 새 토큰 색만 적용됐다. 배치는 Phase 4~5 그대로이며 Phase 10B/10이 확정 디자인으로 다시 그린다.

## 구현 결과

| 영역 | 내용 |
| --- | --- |
| `D/model/Gesture.kt` | GestureSample(Down/Move/Up/Cancel), GestureFrame(고정 앱 영역), GestureConfig(10dp 축·8dp 탭·25dp당 1°·경계 2dp, `forDensity`), GestureState(Idle/Tracking/Finished), GestureDecision(state·outcome Continue/Cancel/Commit/Tap·SwipeVisual·PeekChange SHOW/HIDE) |
| `D/policy/SwipePolicy.kt` | 순수 판정(src/swipe.js와 같은 규칙). 주 포인터 하나만 추적, 다른 손가락 무시. 축은 10단위 초과 때 한 번 고정(dx=dy면 세로). 유효 = 가로·카드 폭 25% 이상·세로보다 큼. 해제 시 유효하면 Commit(오른쪽 KNOWN/왼쪽 REVIEW). 앱 프레임 경계에 닿으면 그 순간 한 번 처리하고 나머지 이동·해제는 흡수. 취소는 항상 Cancel. 표시 이동 dx×0.65(±45%), 회전 ±8°. 오른쪽 유효 상태에 들어가고 나갈 때만 미리보기 SHOW/HIDE를 내고, 왼쪽은 미리보기를 내지 않음. 한 번도 움직이지 않은 해제만 Tap |
| `A/ui/learning/SwipeGestureAdapter.kt` | Compose pointer 입력을 window 좌표(움직이지 않는 카드 컨테이너 기준)로 바꾸고, 학습 화면 전체를 고정 프레임으로 전달. dp→px는 `forDensity(density)`. 시스템 ACTION_CANCEL(이미 소비된 up)과 입력 종료는 Cancel. 가로로 결정된 포인터만 소비해 세로 스크롤과 분리. 저장 중·실패·정답 대기에는 입력 자체를 받지 않음 |
| `CardDeck` | 앞 카드만 스와이프. 손가락을 따라 이동·회전하고 취소되면 180ms 동안 제자리로 돌아감. 떠나는 쪽 가장자리에 I KNOW IT / DON’T KNOW 도장(기준 전 45% 투명도). 뒷카드 깊이·투명도(13/26dp, .6/.35)는 HTML과 같음 |
| 미리보기(FR-26) | 움직이는 카드가 아닌 학습 화면 고정 위치(덱 아래쪽)에 한국어·뜻·"Let go: I know it · Drag back: cancel · Far left: I didn’t"를 표시. `clearAndSetSemantics`로 접근성 트리에서 제외. `LearningViewModel.peek(on)`이 현재 카드의 뜻을 Question 상태에 실을 때만 나타나며, 저장 중·실패 중에는 열리지 않고, 선택이 저장되면 닫힘. 저장하는 동작은 없음 |
| 학습·정답 화면 | 위 디자인 표대로 다시 작성. 정답 화면은 Dialog 대신 학습 화면을 바꿔 그리며, Back을 막아 미확인 답을 유지(PRD 8.2) |
| SC-01 | 확정 디자인으로 다시 작성(안내 문구 포함) |
| 기타 | `themes.xml` 창 배경 #ffffff, 사용하지 않게 된 문자열(answer_kicker/answer_note/intro_brand) 제거, golden의 `src/learning.js` 해시 갱신(아래 참고) |

## 요구 ID와 테스트

| 요구 | 테스트 | 실행 위치 |
| --- | --- | --- |
| GST-01 (24.9/25/25.1%) | SwipePolicyTest › `quarterWidthCommits` — 폭 320에서 79.68 → Cancel, 80·80.32 → Commit, 양방향 | JVM |
| GST-08 밀도 | `equivalentDpInputDecidesTheSameAtEveryDensity`(밀도 1/2/2.625/3.5에서 같은 결정), `largeDragIsLimitedToFortyFivePercentAndEightDegrees`(shift 144=0.45×320, 8°) | JVM |
| GST-02 축 | `axisIsChosenOnlyAfterTenUnits`(정확히 10은 미결정, dx=dy는 세로) | JVM |
| GST-03 | `verticalFirstNeverClassifies`; SwipeTest › `shortOrVerticalDragDoesNothing` | JVM, API 26/37 |
| GST-04/05 경계 | `frameExitCommitsOnce`(경계에서 손 떼기 전에 1회, 이후 이동·해제 흡수, 짧은 경계 이탈은 취소); SwipeTest › `frameExitCommitsOnce`(손을 떼기 전에 DB에 KNOWN, 이후 기록 1개·cursor 1) | JVM, API 26/37 |
| GST-06 다른 손가락 | `secondPointerCannotFinishFirst`; SwipeTest › `secondPointerCannotFinishFirst` | JVM, API 26/37 |
| GST-07 취소 | `cancelNeverCompletes`; SwipeTest › `cancelLeavesNoRecord`(실제 ACTION_CANCEL 주입) | JVM, API 26/37 |
| GST-09 | `dragDoesNotOpenPhoto`(되돌아온 드래그는 Tap 아님, 진짜 탭만 Tap). 확대 화면 자체는 P7 | JVM |
| QUIZ-10 버튼=스와이프 | SwipeTest › `swipeRightSavesKnownLikeTheButton`(상태·7일 간격·cursor가 버튼 결과와 같음), `swipeLeftOpensTheAnswer` | API 26/37 |
| FR-26·AC-25·QUIZ-13 | SwipePolicyTest › `heldRightPastThresholdPeeksWithoutSaving`, `releaseWhilePeekingCommitsKnown`, `dragBackFromPeekCancels`, `farLeftFromPeekCommitsReview`, `leftDragNeverPeeks`, `peekClosesOnCancelAndFrameExit`; LearningViewModelTest › `heldRightSwipeShowsTheMeaningWithoutSaving`, `previewNeverOpensWhileSavingOrFailed`; SwipeTest › `holdRightPeeksThenReleaseSavesKnown`(누르는 동안 기록 없음·TalkBack 트리에 뜻 없음), `dragBackFromPeekSavesNothing`, `farLeftFromPeekSavesReview` | JVM, API 26/37 |
| 확정 디자인 | LearningScreenDesignTest 3개(칩·안내 문구·미리보기 접근성 제외·전체 화면 정답), LaunchTest(흰 배경·새 안내 문구), LearningViewModelTest › `newWordChipOnlyForNeverClassifiedCards` | JVM, API 26/37 |

## TDD 증거

로그는 git에서 제외되는 저장소 루트 `artifacts/phase-6/`에 있다.

| 단계 | 명령 | 결과 |
| --- | --- | --- |
| RED JVM | `.\gradlew.bat :domain:test --tests "...SwipePolicyTest" :app:testDebugUnitTest --tests "...LearningViewModelTest" --continue` | SwipePolicyTest 15개 중 14개 실패. 예: `expected:<Cancel> but was:<Continue>`, `expected:<144.0> but was:<0.0>`, `expected:<[SHOW]> but was:<[]>`. LearningViewModelTest 새 테스트 2개 실패(`peek` 무동작, New word 미표시). 무동작 stub에서도 통과한 2개(`verticalFirstNeverClassifies`, `previewNeverOpensWhileSavingOrFailed`)는 "아무것도 하지 않음"을 확인하는 테스트다 — `red-jvm-messages.txt` |
| RED 기기 | `.\gradlew.bat :app:connectedDebugAndroidTest --continue` (강제 종료 전, 두 기기 동시) | API 26·37 각 29개 중 15개 실패. SwipeTest 8개 전부(제스처 없음), 확정 디자인 화면·문구 4개, 새 정답 화면 버튼을 찾는 Phase 5 흐름 3개 — `red-device-messages.txt` |
| GREEN 정책 | 재개 후 `SwipePolicy` 구현 | 15/15 |
| GREEN 중 고친 테스트 결함 1건 | API 37 1차 29개 중 27개 | 미리보기가 TalkBack에 노출되는지 검사하면서 unmerged 트리를 봤다. unmerged 트리에는 `clearAndSetSemantics` 아래 자식 텍스트도 남는다. TalkBack이 읽는 merged 트리로 바꿨고, 그려지는 것은 unmerged 트리로 따로 확인한다. 앱 코드 변경 없음 |

**최종 GREEN.** `android/`에서 실행했다. 부하를 줄이려고 에뮬레이터는 한 번에 하나씩 띄웠다.

```text
.\gradlew.bat :domain:check :data:check :app:check :app:assembleDebug   → BUILD SUCCESSFUL, exit 0 (green-check.log)
ANDROID_SERIAL=emulator-5556 .\gradlew.bat :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest → app 29/29, data 16/16 (green-api37-*.log)
ANDROID_SERIAL=emulator-5554 .\gradlew.bat :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest → app 29/29, data 16/16, exit 0 (green-api26.log)
node --test tests/*.test.cjs                      → 61/61 (저장소 루트, 사용자 커밋으로 늘어난 웹 테스트)
node --test android/tools/learning-golden.test.cjs → 19/19
```

| 결과 | 테스트 수 · 실패 |
| --- | --- |
| JVM 합계 | 112 · 0 (domain 59: Swipe 15 추가 / data 17 / app 36: Learning 12) |
| data instrumented | API 26 16 · 0, API 37 16 · 0 |
| app instrumented | API 26 29 · 0, API 37 29 · 0 (Swipe 8, LearningScreenDesign 3 추가) |

- 아키텍처 검사 통과. `SwipePolicy`·제스처 모델은 domain에 Android 의존 없이 있다.
- Lint 오류 0. data 경고 0. app 경고 27로 Phase 5와 같은 구성.
- **golden 해시 갱신**: `bf01385`이 `src/learning.js`에 연속 학습(`studyDays`)을 추가해 golden의 원본 해시 검사가 실패했다(의도된 경고). 같은 golden의 선정·전이 18개 시나리오가 새 JS에서 그대로 통과함을 확인한 뒤 해시만 새 값 `45e3356b…8d81`로 갱신했다. golden은 `studyDays`를 다루지 않는다(P10B).
- `index.html`·웹 코드는 바꾸지 않았다.

## 실제 APK 확인

- **API 37**: `input motionevent`로 실제 손가락 입력을 주입했다. 각 단계 뒤에 앱의 Room 파일(`sign-swipe.db`와 WAL)을 꺼내 읽었다.
  - 기준선을 넘겨 누른 채: revision 1, 기록 없음. 화면에 미리보기와 I KNOW IT 도장이 보임.
  - 손을 뗌: revision 2, g01 KNOWN, cursor 1.
  - 다시 누른 뒤 기준선 아래로 되돌리고 뗌: revision 2 그대로, 기록 변화 없음.
  - 다시 누른 뒤 왼쪽 끝으로 가서 뗌: revision 3, g02 REVIEW, pendingAnswer g02, 정답 화면.
- **API 26**: `input swipe`(누름→이동→해제)로 확인했다. 오른쪽은 g01 KNOWN, 짧은 이동은 변화 없음, 왼쪽은 g02 REVIEW와 정답 화면.
  - API 26에서 누름 유지는 adb로 재현하지 않았다. 대신 instrumented `SwipeTest`의 누름 유지 3개가 같은 기기에서 통과했다.
- 원본 캡처와 단계별 DB 출력은 `artifacts/phase-6/api26|api37/walk.txt`에 있다.

| API 37 첫 안내 | API 37 질문 | API 37 누름 유지 미리보기 |
| --- | --- | --- |
| ![](images/phase-06-api37-onboarding.png) | ![](images/phase-06-api37-question.png) | ![](images/phase-06-api37-hold-right.png) |

| API 37 왼쪽 끝 전환 | API 37 정답 화면 | API 26 질문 |
| --- | --- | --- |
| ![](images/phase-06-api37-far-left.png) | ![](images/phase-06-api37-answer.png) | ![](images/phase-06-api26-question.png) |

## 기기·버전

`SignSwipe_API26`(Android 8.0.0, emulator-5554), `SignSwipe_API37`(Android 17, emulator-5556), 1080×1920, en-US, 헤드리스. 새 의존은 없다.

## 결정·계획과의 차이

1. **`SwipePolicy.reduce(state, sample, config)`**: 계획의 2인자 시그니처에 `GestureConfig`를 더했다. dp 기준 거리(10dp 축·8dp 탭·회전 분모·경계 허용)를 어댑터가 밀도로 환산해 넘긴다. 정책은 단위와 무관하게 같은 결정을 한다.
2. **경계 허용 2dp**: 손가락 좌표는 화면 끝 픽셀을 넘을 수 없다. 그래서 고정 앱 프레임 안쪽 2dp 안에 들어오면 "경계를 넘음"으로 본다. 웹의 `clientX <= left || >= right`를 터치 화면에 맞춘 것이다.
3. **탭 판정이 HTML보다 엄격**: HTML은 마지막 위치가 8px 이내면 탭으로 본다. 그래서 끌었다가 제자리로 돌아오면 확대가 열릴 수 있다. Android는 한 번이라도 10dp를 넘게 움직였으면 탭이 아니다(PRD 6.2 "드래그 직후 탭으로 확대 금지"). Tap은 Phase 7의 사진 확대에 연결된다.
4. **정답 화면 형태**: HTML처럼 학습 화면을 덮는다. Android에서는 별도 창(Dialog)이 아니라 같은 화면의 다른 상태로 그린다. 시스템 바와 접근성 포커스가 자연스럽고, Back은 화면에서 막는다.
5. **홈·결과 화면**: 새 토큰 색만 적용되고 배치는 이전 것이다(P10B 소유). 결과 제목 스타일은 이전 크기에 가까운 토큰으로 옮겼다.
6. 확정 디자인의 사진 확대(Expand) 버튼, Undo 동작, 버튼 뒤 4초 확인은 Phase 7 소유라 아직 없다.

## 잔여 이슈·다음 Phase 인계

| 항목 | 소유·조건 |
| --- | --- |
| I know it 버튼 뒤 4초 확인·I didn’t know 원자적 정정, Undo 3곳, 사진 확대(Tap 연결) | P7 |
| 홈·결과·3탭·연속 학습(studyDays), golden의 studyDays 시나리오 | P10B |
| 시스템 Back 전체 정책(정답 화면 외) | P13 |
| 반복 스와이프 성능·메모리 측정 | P15 |
