# Phase 2 — 카탈로그·순수 학습 규칙

기준일: 2026-10-20. 범위는 [구현 계획](../../../docs/superpowers/plans/2026-10-20-android-implementation-plan.md)의 **Phase 2만**이다. Room 저장·명령 실행(Phase 3)과 화면 연결(Phase 4~)은 구현하지 않았다. 브랜치는 `codex/android-phase-1`을 이어서 사용했다.

## 구현 결과

| 영역 | 내용 |
| --- | --- |
| 모델 `domain/model` | Ids(값 클래스: Card/Category/Session/Asset/Location/Voice/LearnerLocale), Card·Category·LocalizedExplanation·LocalizedLabels, LearningState(records/session/pendingAnswer와 `invariantViolations()`), SessionRequest·ReviewScope, LearningCommand 6종·UndoToken, TransitionResult·UndoEffect·RejectionReason, LearningChange, CommandEnvelope, CommandResult, StoreResults(Read/Commit 결과·StoreFailure), CatalogResult·ExplanationResult·LabelsResult, PreferencesResult·AppPreferences, AudioModels(AudioAssetRef·Availability·PlaybackState·StopReason) |
| 포트 `domain/port` | LearningStore, PreferencesStore, CatalogPort, IdGenerator, KoreanSpeechPort (설계서 4.1절 시그니처) + 기존 EpochClock |
| 정책 `domain/policy` | `SelectionPolicy.select(...)`: NEW(due REVIEW→미학습→due KNOWN, 복습 시각, ID)·BROWSE(카테고리 ID 순 10개 묶음)·REVIEW(전체/세션, 현재 REVIEW만), 중복 제거·최대 10. `LearningReducer.reduce(...)`: StartSession/Classify/AcknowledgeAnswer/Undo/SkipImage/ResetLearning, 입력·출력 불변식 검사, Rejected는 상태를 바꾸지 않음. `ResumePolicy.resolve(...)`: 읽기 오류→미확인 답→안내→홈 |
| 자산 `data/src/main/assets` | `catalog/cards.json`(언어 독립 20카드·3카테고리·장면 SHA-256·원본 content.js SHA-256), `catalog/languages.json`(번들 언어 en, fallback en), `explanations/en.json`(의미·맥락·카테고리·지역 18개, 모두 `draft`), `scenes/g01~g20.jpg`(원본과 SHA-256 동일) |
| 어댑터 `data/catalog` | `BundledCatalogAdapter(AssetSource, ioDispatcher)`: 카드·장면 존재·참조 검증, 손상 시 Unavailable(MISSING/MALFORMED/INVALID), 요청 언어 팩→en 항목 전체 fallback, 음원은 실제 파일이 있을 때만 Available |
| 테스트 대역 | domain `java-test-fixtures`: `FixtureCards`(실제 20카드+합성 카드), `InMemoryLearningStore`(receipt·revision·불변식·실패/응답 소실 주입), `FixedClock`·`SequenceIds`. data/app `testImplementation(testFixtures(project(":domain")))` 연결 |
| golden | `android/test-fixtures/learning-golden.json`: 손으로 계산한 선정 11·전이 7 시나리오. JS 규칙(`android/tools/learning-golden.test.cjs`)과 Kotlin(`LearningGoldenReplayTest`) 양쪽에서 검증 |
| 감수 준비 | [영어 의미 브리프·일본어 작업 목록](../localization/phase-02-meaning-brief.md). 일본어 문안은 작성하지 않았다 |

20카드의 ID·원문·분류·지역·영어 의미/맥락과 카테고리 이름/안내는 `src/content.js`에서 스크립트로 추출했다. 이 파일이 index.html에 그대로 포함됨을 테스트가 확인한다(`cardsAndEnglishPackMatchPrototypeContentJs`). 분류 수는 food 10 / shops 7 / places 3이다. 초기 카드 데이터에 meaningEn·contextJa 같은 언어별 열을 두지 않았고 DB schema는 아직 없다(번역 DB 열 없음).

## 요구 ID와 테스트

| 요구 | 테스트 (클래스 › 메서드) |
| --- | --- |
| SEL-01 | SelectionPolicyTest › `dueReviewComesBeforeNewAndKnown`; golden selection SEL-01 |
| SEL-02 | SelectionPolicyTest › `dueBoundaryIncludesExactInstant`; golden 2건 |
| SEL-03 | SelectionPolicyTest › `sessionSizeIsActualCountCappedAtTen`; LearningReducerTest › `startSessionNeedsIdAndRealSelection` (빈 세션·중복·11개 거절) |
| SEL-04 | SelectionPolicyTest › `outOfScopeDeletedAndDuplicateIdsAreExcluded`; golden 2건 |
| SEL-05 | SelectionPolicyTest › `notYetDueReviewOnlyInManualReview`; golden 2건 |
| SEL-06 | SelectionPolicyTest › `browseKeepsWholeSetInIdOrder`; golden 1건 |
| SEL-07 | SelectionPolicyTest › `sameReviewTimeOrdersById`; golden 2건 |
| SEL-08 | SelectionPolicyTest › `sessionReviewSkipsCardsNowKnown`; golden 1건 |
| SEL-09 | SelectionPolicyTest › `intervalsAreExactEpochMillisInEveryTimeZone` (UTC/New York/Seoul/Lord Howe, 미국 서머타임 직전 분류, 시계 역행) |
| QUIZ-08 | LearningReducerTest › `invalidCurrentCardDoesNotMutate`; golden "commands for another card change nothing" |
| QUIZ-09 | LearningReducerTest › `reclassifyKeepsOneLatestRecord`; golden 1건 |
| QUIZ-02~06 (순수 규칙 선행) | `rightSchedulesKnownWithoutAnswer`, `leftCreatesPendingAnswer`, `pendingAnswerBlocksClassifyReplaceAndSkip`, `acknowledgeClearsOnlyPendingAnswer`, `lastLeftCompletesButKeepsAnswerPending`. UI 검증은 P5 소유 |
| UND-01~05·09 (순수 규칙 선행) | `undoRestoresStateBeforeClassification`, `replacingActiveSessionNeedsExplicitChoiceAndKeepsRecords`. 메모리 token·화면 진입점은 P7/P4 소유 |
| PRD 5.3 skip·FR-16 학습 부분 | `skipRemovesCardWithoutRecord`, `resetClearsLearningOnly` |
| PRD 4.2/8.1 재개 | ResumePolicyTest 3개 |
| NFR-09 (P2분: 20사진·ID·hash) | BundledCatalogAdapterTest › `loadsTwentyLanguageIndependentCardsTenSevenThree`, `cardsAndEnglishPackMatchPrototypeContentJs`, `everySceneIsBundledWithTheSourceHash` |
| AP-07 언어·ID 분리, 손상 보호 | `unsupportedLanguageFallsBackToWholeEnglishItem`, `damagedEnglishItemIsUnavailableNotMixed`, `damagedCatalogIsUnavailableNeverEmpty`, `audioStaysMissingUntilClipsAreBundled` |
| P3 계약 준비 | InMemoryLearningStoreTest 2개 (fake의 중복·충돌·실패 의미) |

고정 now=1,000ms의 핵심 assertion: REVIEW 다음 시각 `86_401_000L`, KNOWN `604_801_000L` (`leftCreatesPendingAnswer`, `rightSchedulesKnownWithoutAnswer`).

## TDD 증거

로그는 git에서 제외되는 저장소 루트 `artifacts/phase-2/`에 있다.

**준비 실패(RED로 계산하지 않음).** 첫 필터 실행은 테스트 helper의 `vararg CardId`(값 클래스 vararg 금지) 컴파일 오류였다. helper를 `List<CardId>`로 바꿨다.

**RED 1 — domain 정책.** 모델·포트와 동작 없는 계약 stub(`select`는 빈 목록, `reduce`는 상태를 바꾸지 않고 Applied, `resolve`는 항상 Home)으로 실행했다.

```text
.\gradlew.bat :domain:test --tests "com.koreansignswipe.domain.policy.SelectionPolicyTest" --tests "com.koreansignswipe.domain.policy.LearningReducerTest" --tests "com.koreansignswipe.domain.policy.ResumePolicyTest"
25 tests completed, 25 failed — BUILD FAILED (red-domain.log, red-domain-messages.txt)
leftCreatesPendingAnswer | expected:<LearningRecord(cardId=g01, status=REVIEW, lastClassifiedAtMs=1000, nextReviewAtMs=86401000)> but was:<null>
rightSchedulesKnownWithoutAnswer | expected:<LearningRecord(cardId=g01, status=KNOWN, lastClassifiedAtMs=1000, nextReviewAtMs=604801000)> but was:<null>
invalidCurrentCardDoesNotMutate | Classify(sessionId=s1, cardId=g02, status=KNOWN) expected:<Rejected(reason=NOT_CURRENT_CARD)> but was:<Applied(...)>
dueReviewComesBeforeNewAndKnown | expected:<[g05, g03, g04, g06, g07, g08, g09, g10, g01]> but was:<[]>
sessionReviewSkipsCardsNowKnown | expected:<[g01]> but was:<[]>
readFailureIsNeverAnEmptyStart | expected:<ReadFailure(reason=CORRUPTED)> but was:<Home>
```

25개 중 20개는 위와 같은 기대값 assertion 실패다. 5개(`skipRemovesCardWithoutRecord`, `startSessionFreezesOrderAtCursorZero`, `undoRestoresStateBeforeClassification`, `intervalsAreExactEpochMillisInEveryTimeZone`, `dueBoundaryIncludesExactInstant`)는 stub이 세션/기록/Undo를 만들지 않아 같은 테스트의 기대 결과 접근에서 예외로 실패했다. 모두 stub의 동작 부재가 원인이며 컴파일·환경 오류가 아니다.

**RED 2 — 카탈로그 어댑터.** 항상 MISSING/Invalid를 반환하는 stub으로 `:data:testDebugUnitTest --tests "...BundledCatalogAdapterTest"` 실행: 7/7 실패(`red-catalog.log`). 예: `expected:<Unavailable(reason=MALFORMED)> but was:<Unavailable(reason=MISSING)>`, `audioStaysMissing… expected:<Missing> but was:<Invalid>`.

**golden 교차 확인.** 손으로 계산한 golden을 먼저 JS 규칙으로 실행했다: `node --test android/tools/learning-golden.test.cjs` 19/19 통과(sha256으로 고정한 현재 `src/learning.js`·`quiz.js`·`content.js`). 같은 파일을 Kotlin `LearningGoldenReplayTest` 3/3 통과. 검사가 실제로 비교하는지 확인하려고 golden의 `86401000` 하나를 `86401001`로 바꾸자 Kotlin `transitionsMatchHandComputedStates`와 JS 1건이 모두 실패했고, 원본으로 복원(cmp 일치)했다. data 테스트 task에 golden·content.js·index.html·장면 폴더를 입력으로 선언해 이 파일이 바뀌면 Gradle이 다시 실행한다.

**GREEN.** `android/`에서:

```text
.\gradlew.bat :domain:check :data:check :app:check   → BUILD SUCCESSFUL, exit 0 (green-check.log)
.\gradlew.bat :app:assembleDebug                     → BUILD SUCCESSFUL, exit 0 (assemble.log)
node --test tests/*.test.cjs                         → 43/43 (기존 웹 회귀, 저장소 루트)
node --test android/tools/learning-golden.test.cjs   → 19/19
```

| JVM 결과 | 테스트 수 · 실패 |
| --- | --- |
| domain: LearningReducerTest / SelectionPolicyTest / ResumePolicyTest / InMemoryLearningStoreTest | 13 / 9 / 3 / 2 · 0 |
| data: BundledCatalogAdapterTest / LearningGoldenReplayTest / SystemClockAdapterTest | 7 / 3 / 1 · 0 |
| app: DependencyRuleTest (QLT-01/02 회귀) | 6 · 0 |

- domain runtime 의존: `kotlin-stdlib:2.2.10`, `kotlinx-coroutines-core-jvm:1.10.2`, `annotations:23.0.0`. Android/Room/Hilt/JSON 파서 없음(`domainDoesNotDependOnAndroid` 통과).
- debug APK의 assets: catalog 2개·explanations/en.json·scenes 20장. APK와 app runtime classpath에 test fixture 없음.
- Lint: data 0건. app 경고 18건 = Phase 1의 16건 + 새 고정 의존(coroutines, org.json 테스트 전용)의 새 버전 알림 2건. 오류 0, 기준선/비활성화로 숨기지 않음.
- `index.html` SHA-256 `1535c506…bec3` 변경 없음. 웹 코드·사진 원본·음원은 수정하지 않았다.
- Phase 2는 기기 동작을 바꾸지 않아 instrumented test를 다시 실행하지 않았다. 카탈로그 어댑터의 Android 런타임(실제 AssetManager·플랫폼 org.json) 실행은 아직 없다(아래 잔여 이슈).

## 버전

Phase 1 표와 같다(Gradle 9.5.0, AGP 9.3.2, Kotlin 2.2.10, JDK 17.0.12, SDK 26/37). 추가: `kotlinx-coroutines-core 1.10.2`(domain `api`; 포트의 Flow/StateFlow용), `org.json:json 20240303`(data JVM 테스트 전용, Android 런타임은 플랫폼 org.json 사용), Gradle `java-test-fixtures`. Node v24.19.0(golden JS 실행).

## 결정·계획과의 차이

1. **CatalogPort에 `readLabels(locale)` 추가.** 설계서 8.3절이 카테고리·지역 표시를 언어 팩에 두게 하지만 4.1절 포트 윤곽에는 조회 메서드가 없었다. SC-02(카테고리 이름)·SC-04(지역)가 쓰므로 Phase 2에 넣었다.
2. **StartSession은 선정 결과 `cardIds`와 `replaceActive`를 담는다.** Reducer 시그니처에 카탈로그가 없으므로, Phase 3 실행기가 SelectionPolicy로 고른 ID를 envelope에 고정한다. Retry가 다시 선정하지 않는다. 활성 세션 교체는 DG-02의 명시적 선택이 있을 때만 허용한다.
3. **BROWSE 요청은 `(category, setIndex)`.** 카테고리 카드를 ID 순 10개씩 나눈 묶음이다. 현재 카탈로그에서는 app.js의 순서 slice와 결과가 같다(golden으로 확인).
4. **JS보다 엄격한 순수 규칙.** JS `skip`·`startSession`·`acknowledge`·`undo`는 일부 검사를 app.js 화면 조건에 맡긴다. Kotlin 코어는 pending 중 skip/교체 거절, 확인 시 session/card 일치, Undo token이 최신 분류와 일치하는지까지 검사한다. 정상 흐름의 결과는 golden에서 JS와 같다.
5. **세션 ID는 주입값**(JS는 `String(now)`). `Session.mode`는 origin에서 도출해 불일치를 원천 차단했다. JS 검증기의 `ABANDONED`는 어떤 코드도 만들지 않아 모델에 넣지 않았다.
6. **golden Kotlin 재생은 data 테스트**에 있다. domain은 테스트에서도 JSON 파서를 들이지 않기 위해서다.
7. **영어 팩은 draft.** 프로토타입 문구 그대로이며 독립 감수 기록이 없다. 출시 승인 gate는 P17/P19이다.

## 잔여 이슈·다음 Phase 인계

| 항목 | 소유·조건 |
| --- | --- |
| `BundledCatalogAdapter`를 Hilt로 조립하고 Android `AssetManager` 기반 `AssetSource` 추가, 기기에서 카탈로그 읽기 smoke test | P4 (홈이 카탈로그를 처음 소비). 현재 JVM에서만 검증 |
| `ExecuteLearningCommand`, Room `LearningStore`, digest·receipt 200개, 실제 DB 계약 | P3. `InMemoryLearningStore`는 같은 계약 suite의 fake 측으로 사용 |
| 음원 40개 번들·hash/헤더 검사(`Invalid`) | P11. 현재 `availableAudio`는 파일이 없으므로 항상 Missing |
| ja 팩·UI, 독립 감수, draft 출시 차단 | P16/P17/P19. 감수자 미확보 상태 유지 |
| 장면 출처 manifest(`assets/photo-credits.json` 이식) | P9 About this scene |
| 수천 단계 생성 명령열 불변식 | P14 `GeneratedCommandSequenceTest` |
