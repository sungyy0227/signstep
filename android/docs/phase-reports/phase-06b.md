# Phase 6B — 기억 단계·학습 이력·기존 기록 마이그레이션

기준일: 2026-10-25. 범위는 [구현 계획](../../../docs/superpowers/plans/2026-10-20-android-implementation-plan.md)의 **Phase 6B만**이다.

- 기준은 SRS FR-28·5.5절·7절과 HTML 프로토타입 `src/learning.js`(커밋 `145574a`)다.
- 퀴즈(P10C), 연속 학습·학습일(P10B), My words의 단계 표시(P9)는 구현하지 않았다. 학습일(`studyDays`)은 Android에 아직 없다.
- 브랜치는 `codex/android-phase-1`을 이어서 사용했다.

## 구현 결과

| 영역 | 내용 |
| --- | --- |
| `D/model/LearningState.kt` | `LearningRecord`를 level·nextReviewAtMs·lastStudiedAtMs·correctCount·wrongCount·everMissed로 바꿨다. `isReview`(1~2단계)·`isKnown`·`status`·`stage`·`isDueAt`은 계산 값이며 따로 저장하지 않는다. `LearningState.history`를 추가하고, 범위를 벗어난 단계·음수 횟수·잘못된 이력 단계를 불변식 위반으로 본다. `LearningStatus`는 세션 결과(이번 세션의 선택)로만 남고 간격 값은 없앴다 |
| `D/model/{MemoryLevel,StudyHistory}.kt` | 단계 상수(0 New, 1~5)와 표시 묶음 `MemoryStage`(Learning·Almost there·Mastered), `StudyMethod`(SWIPE/QUIZ), `StudyHistoryEntry`(표현·방식·정답·시각·전후 단계·전후 다음 복습) |
| `D/policy/MemoryPolicy.kt` | `MemoryConfig`(1·3·7·14·30일, 첫 정답 SWIPE 3·QUIZ 2, 오답 1)가 숫자의 유일한 출처다. `apply`는 오답→1단계, 첫 정답→방식별 시작 단계, 예정일 도래 후 정답→+1(최대 5), 예정일 전 정답→단계·날짜 유지·정답 수만 증가 |
| `D/policy/LearningReducer.kt` | 분류가 `MemoryPolicy`로 기록과 이력 한 건을 같은 상태 변경에 만든다. Undo는 이전 상태 전체를 되돌리므로 단계·횟수·이력이 함께 돌아간다 |
| `D/policy/SelectionPolicy.kt` | NEW = 예정일이 된 단어(낮은 단계 → 다음 복습 → ID) 다음 미학습 단어. REVIEW = 1~2단계 |
| `R/storage/StudyHistoryEntity`, `LearningDao` | 이력 전용 `study_history` 테이블(position 0,1,2…). 배포 전이므로 계획대로 schema v1에 추가하고 export(`schemas/…/1.json`)를 갱신했다 |
| `R/storage/RoomLearningStore.kt` | 한 트랜잭션에서 state 행과 이력 행을 함께 쓴다. 평소에는 새 행만 추가하고, Undo·Reset처럼 이력이 짧아지면 공통 부분 뒤를 지우고 다시 쓴다. 읽기·observe도 트랜잭션 안에서 두 테이블을 함께 읽는다. state 행 없이 이력만 있거나 번호가 빠진 이력은 손상(CORRUPTED)이다 |
| `R/storage/LearningStateCodec.kt` | payload 버전 2. 기록은 단계 필드로 저장하고 이력은 payload에 넣지 않는다. digest에는 이력도 포함한다 |
| `R/storage/LearningStateMigration.kt` | payload 버전 1을 읽을 때 REVIEW→1단계·everMissed, KNOWN→3단계, 날짜 보존, 횟수 0, 이력 없음. 읽기만으로 파일을 다시 쓰지 않으며, 다음 커밋이 버전 2로 저장한다. 버전 2는 다시 변환하지 않는다. 버전 1인데 이력 행이 있으면 손상이다 |
| `A/ui/learning/AnswerSheet` | 정답 화면 칩을 HTML과 같은 "Learning · review tomorrow"로 바꿨다 |
| golden | `test-fixtures/learning-golden.json`을 단계 모델(schemaVersion 2, `memory` 설정, 기록 6필드, 이력 투영)로 다시 손으로 계산했다. 시나리오 2개를 추가했다(2단계는 아직 Review, 예정일 전 정답). JS·Kotlin 두 실행기가 같은 기대값을 확인한다 |

## 요구 ID와 테스트

| 요구 | 테스트 | 실행 위치 |
| --- | --- | --- |
| MEM-01 | MemoryPolicyTest › `swipeFirstKnownStartsAtThree`(퀴즈 첫 정답 2단계 포함) | JVM |
| MEM-02 | `firstWrongStartsAtOne`(SWIPE·QUIZ) | JVM |
| MEM-03 | `dueCorrectRaisesOneLevel`(정확히 예정 시각 = 도래, 1→2→3→4→5와 3·7·14·30일) | JVM |
| MEM-04 | `earlyCorrectKeepsLevelAndDate`(같은 날 3번 정답에도 단계·날짜 유지, 정답 수 4); golden "a known answer before the review date…" | JVM, JS |
| MEM-05 | `levelFiveStaysWithThirtyDays` | JVM |
| MEM-06 | `anyWrongResetsToOne`(1~5단계 모두) | JVM |
| MEM-07 | `intervalsComeFromConfig`(다른 설정으로 시작 단계·간격·최대 단계가 바뀜) | JVM |
| MEM-08 | LearningReducerTest › `undoRestoresLevelCountsHistory`; StudyHistoryStoreTest › `classifyUndoAndResetKeepRowsInStepWithTheState`(실제 Room에서 Undo가 이력 행 삭제, 오래된 revision은 아무것도 쓰지 않음, Reset은 0행) | JVM, API 26/37 |
| MEM-09·AC-30 | LearningStateMigrationTest › `legacyReviewBecomesLevelOneWithMistake`; StudyHistoryStoreTest › `versionOneRowIsReadAsLevelsAndRewrittenOnTheNextCommit`(실제 DB 파일에 버전 1 행을 넣고 다시 열어 읽음) | JVM, API 26/37 |
| MEM-10 | `migrationRunsOnce`(재인코딩 결과가 같고, 버전 2의 everMissed=false 1단계는 그대로) | JVM |
| AC-29 | SelectionPolicyTest › `dueWordsComeFirstByLowestLevelThenNewWords`, `reviewMeansLevelsOneAndTwo`; golden SEL-01·AC-29 | JVM, JS |
| 손상 처리 | LearningStateCodecTest › `damagedPayloadIsAReadErrorNeverAnEmptyState`(단계 6·문자열 단계·음수 횟수·필드 누락·잘못된 이력 행); `legacyPayloadWithHistoryRowsOrUnknownValuesIsDamage` | JVM |

## TDD 증거

로그는 git에서 제외되는 저장소 루트 `artifacts/phase-6b/`에 있다.

| 단계 | 명령 | 결과 |
| --- | --- | --- |
| RED JVM | `.\gradlew.bat :domain:test :data:testDebugUnitTest --continue` | 모델 형태만 만들고 `MemoryPolicy`는 `TODO`, 리듀서는 Phase 6 동작(KNOWN 3단계·REVIEW 1단계 고정, 횟수·이력 없음), 코덱은 버전 1 그대로 둔 상태. domain 69개 중 13개, data 20개 중 9개 실패. 예: `expected:<LearningRecord(… wrongCount=1, everMissed=true)>`, `expected:<[g05, g03, g07, g01, …]> but was:<[g05, g07, g03, g04, …]>`, `migrationRunsOnce: must decode: Failed(UNSUPPORTED_SCHEMA)`, `every input must change the digest expected:<16> but was:<14>` — `red-jvm-messages.txt` |
| RED golden(JS) | `node --test android/tools/learning-golden.test.cjs` | 6B 전 golden은 `145574a`의 HTML 단계 모델과 맞지 않아 19개 중 11개 실패. 새 golden을 손으로 쓴 뒤 22/22 |
| GREEN | 위 구현 | 아래 최종 결과 |

**최종 GREEN.** `android/`에서 실행했다. 에뮬레이터는 한 번에 하나씩 띄웠다.

```text
.\gradlew.bat :domain:check :data:check :app:check :app:assembleDebug   → BUILD SUCCESSFUL, exit 0 (green-check.log)
ANDROID_SERIAL=emulator-5556 .\gradlew.bat :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest → data 18/18, app 29/29 (green-api37.log)
ANDROID_SERIAL=emulator-5554 .\gradlew.bat :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest → data 18/18, app 29/29, exit 0 (green-api26.log)
node --test tests/*.test.cjs                      → 94/94 (저장소 루트)
node --test android/tools/learning-golden.test.cjs → 22/22
```

| 결과 | 테스트 수 · 실패 |
| --- | --- |
| JVM 합계 | 125 · 0 (domain 69: MemoryPolicy 8 추가 / data 20: Migration 3 추가 / app 36) |
| data instrumented | API 26 18 · 0, API 37 18 · 0 (StudyHistoryStore 2 추가) |
| app instrumented | API 26 29 · 0, API 37 29 · 0 |

- 아키텍처 검사 통과. `MemoryPolicy`와 단계·이력 모델은 domain에 Android 의존 없이 있다.
- golden 원본 해시를 `145574a`의 `src/learning.js`·`src/quiz.js`·`src/content.js` 값으로 갱신했다.

## 기기·버전

`SignSwipe_API26`(Android 8.0.0, emulator-5554), `SignSwipe_API37`(Android 17, emulator-5556), 헤드리스. 새 의존은 없다.

## 결정·계획과의 차이

1. **이력의 위치**: 이력은 도메인에서는 `LearningState.history`로 다루고, 저장은 aggregate 밖의 `study_history` 테이블에 한다. Undo 토큰이 이전 상태 전체를 들고 있으므로 Undo가 이력까지 되돌린다. 테이블은 평소 추가만 하고, Undo·Reset 때만 뒤쪽 행을 지운다.
2. **`MemoryPolicy.apply`에 `cardId` 인자 추가**: 처음 학습하는 단어는 기존 기록이 없으므로 표현 ID를 따로 받는다.
3. **schema v1에 테이블 추가**: 계획대로 배포 전이라 Room 버전을 올리지 않았다. 그래서 Phase 6B 이전 APK가 만든 개발용 DB는 schema 검사에서 보호 오류(UNSUPPORTED_SCHEMA)가 난다. 데이터를 지우지는 않는다. 개발 기기에서는 앱을 지우고 다시 설치해야 한다. 배포 후에는 실제 migration이 필요하다(P14).
4. **기기 확인 방법**: "버전 1 데이터가 든 DB로 설치·실행"은 instrumented 테스트로 했다. 두 기기의 실제 DB 파일에 버전 1 payload 행을 쓰고 다시 열어 읽었다. 위 3번 때문에 예전 APK로 만든 DB를 그대로 새 APK가 여는 확인은 할 수 없다. adb로 앱을 조작해 확인하는 절차와 화면 캡처는 이번에 하지 않았다.
5. **단계 칩**: 계획의 "학습 화면 New word/단계 칩"은 HTML 프로토타입에 맞췄다. 학습 카드에는 이전처럼 New word만 있고, 정답 화면 칩만 "Learning · review tomorrow"로 바꿨다. 단계 이름·점 표시는 My words·상세(P9) 소유다.

## 잔여 이슈·다음 Phase 인계

| 항목 | 소유·조건 |
| --- | --- |
| I know it 뒤 I didn’t know 정정은 오답 규칙(1단계·+1일)으로 처리. 정정해도 횟수가 이중으로 늘지 않음 | P7 |
| My words 탭 To review(1~2)/Known(3~5)·단계 칩·점, 상세의 단계·누적 정답/오답 | P9 |
| 학습일(studyDays)·연속 학습. 퀴즈 답도 학습일에 포함 | P10B |
| 4지선다 퀴즈, `StudyMethod.QUIZ`로 같은 `MemoryPolicy` 사용, Mistake Quiz = 1~2단계 + everMissed | P10C |
| 배포 후 schema 변경 시 실제 migration 경로 | P14 |
