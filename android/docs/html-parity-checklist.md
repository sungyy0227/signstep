# HTML 동등성 인수 체크리스트

Phase 15의 인수 기준표다. 기준은 저장소 루트의 `index.html`과 그 원본 `src/app.js`·`src/styles.css`(2026-10-25, `145574a` 이후)이고, 범위는 [구현 계획](../../docs/superpowers/plans/2026-10-20-android-implementation-plan.md) 5절 중 HTML이 소유한 FR-01~23·SC-01~09·DG-01~04·ER-01~10·EM-01~05, 그리고 프로토타입의 모든 동작(`data-action` 처리기·대화상자 버튼·확대 버튼·스와이프 콜백)이다.

- **결과**는 Passed / Failed / Blocked 중 하나다. 이 표의 모든 행은 Phase 15 최종 실행에서 확인했다(실행 기록은 [Phase 15 보고서](phase-reports/phase-15.md)).
- **증거**는 실제로 실행한 테스트 메서드다. JVM `HtmlParityChecklistTest`가 이 표를 읽어 ① 프로토타입의 동작 목록과 `HtmlParityTest.PROTOTYPE_ACTIONS`가 같은지, ② 위 요구 ID·동작이 모두 행으로 있는지, ③ 증거 메서드가 소스에 실제로 있는지, ④ 모든 행이 Passed인지 검사한다. 표가 비거나 일부만 있으면 실패한다.
- 일본어·문화 해설 감수·전체 SRS 인수는 이 표의 범위가 아니다(P16~P18).

## 1. 기능 요구 (FR-01~23)

| ID | HTML 기준 | Android 화면·경로 | 증거 | 결과 |
| --- | --- | --- | --- | --- |
| FR-01 | 첫 안내 Start 저장, Settings › How swiping works에서 다시 보기·Done | SC-01 → 홈, 다시 보기는 저장 없이 설정 복귀 | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `StartSessionTest.firstLaunchRequiresOnboardingSave`, `OnboardingViewModelTest.replayDoneReturnsToSettingsWithoutWriting` | Passed |
| FR-02 | 카테고리 칩·ready 수·최대 10개 세션 | 홈 Start learning 칩 10/7/3, 세트 Start | `StartSessionTest.homeShowsCountsTenSevenThree`, `SelectionPolicyTest.sessionSizeIsActualCountCappedAtTen`, `HomeViewModelTest.readyUpdatesAtExactDueTime` | Passed |
| FR-03 | 현재 사진·n / N·지역 칩·뒤 카드 2장 | SC-04 덱 | `RecallFlowTest.deckUsesNextRealCards`, `LearningScreenDesignTest.questionShowsChipsAndTheHoldHint`, `RepeatedUsageTest.nextPhotoIsShownInTheFirstFrame` | Passed |
| FR-04 | 왼쪽 → 정답·듣기·Got it/See my results | DG-01 정답 화면 | `RecallFlowTest.leftRevealsOnlyAfterSave`, `RecallFlowTest.lastLeftWaitsBeforeSummary`, `ListenFlowTest.listenPlaysToTheEndAndAgain` | Passed |
| FR-05 | 사진 전체 보기·확대/축소/Reset·이동 | SC-09 | `PhotoViewerTest.expandZoomsByFiftyPointsAndResets`, `PhotoViewerTest.pinchNeverClassifies`, `ZoomStateTest.panStaysInsideTheZoomedPhoto` | Passed |
| FR-06 | 오른쪽 KNOWN·답 팝업 없이 다음 | 스와이프·I know it | `SwipeTest.swipeRightSavesKnownLikeTheButton`, `RecallFlowTest.rightNeverRevealsMeaning` | Passed |
| FR-07 | 왼쪽 REVIEW·24시간·미확인 답 | 스와이프·Don’t know | `SwipeTest.swipeLeftOpensTheAnswer`, `MemoryPolicyTest.firstWrongStartsAtOne`, `LearningReducerTest.leftCreatesPendingAnswer` | Passed |
| FR-08 | 두 원형 버튼으로 같은 분류 | Don’t know / I know it | `RecallFlowTest.buttonsCompleteATenSignSession`, `SwipeTest.swipeRightSavesKnownLikeTheButton` | Passed |
| FR-09 | 스와이프 경계·축·다중 포인터·취소 | SwipeGestureAdapter | `SwipeTest.shortOrVerticalDragDoesNothing`, `SwipeTest.frameExitCommitsOnce`, `SwipeTest.secondPointerCannotFinishFirst`, `SwipeTest.cancelLeavesNoRecord` | Passed |
| FR-10 | 상단 Undo·Undo this swipe·Undo last swipe | 세 진입점 | `UndoFlowTest.undoFromPendingAndSummary`, `UndoFlowTest.secondUndoRejected`, `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes` | Passed |
| FR-11 | 결과: I know it·Review tomorrow·건너뜀·마지막 답 우선 | SC-05 | `LearningViewModelTest.summaryCountsExcludeSkipped`, `RecallFlowTest.lastLeftWaitsBeforeSummary`, `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes` | Passed |
| FR-12 | 홈 Review(전체)와 결과 Review N again(세션) | 두 복습 범위 | `ReviewScopeTest.homeReviewDiffersFromSessionReview`, `SelectionPolicyTest.sessionReviewSkipsCardsNowKnown` | Passed |
| FR-13 | 고정 순서·Continue learning·미확인 답 복원 | 홈 Continue, 재실행 | `StartSessionTest.continueKeepsFixedOrder`, `ReadRecoveryTest.readRetryRestoresPendingThenNext`, `ResumePolicyTest.pendingAnswerWinsOverOnboardingAndHome` | Passed |
| FR-14 | All signs·카테고리 칩·Set n·known 포함 | SC-03 | `ReviewScopeTest.allSignsStartsAKnownSetAgain`, `BrowseViewModelTest.setsAreTenSevenThree`, `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes` | Passed |
| FR-15 | My words 필터·상세·출처·날짜·듣기 | SC-06·SC-07 | `RecordDetailTest.filterDetailAndBackWithoutWriting`, `RecordsViewModelTest.sourceExplainsFictionalScene`, `RecordsViewModelTest.datesUseTheDeviceZone` | Passed |
| FR-16 | Reset 확인/취소·안내·음성·채점 보존 | DG-03 | `SettingsResetTest.resetKeepsOnboardingAndVoice`, `SettingsViewModelTest.resetCancelChangesNothing`, `SettingsViewModelTest.gradingIsAPreferenceResetKeeps` | Passed |
| FR-17 | 설치 자산만으로 동작(사진 30·물리 음원 30(일반/느림 공유)) | 번들 assets | `BundledCatalogAdapterTest.everySceneIsBundledWithTheSourceHash`, `AudioManifestTest.thirtyKoreanRecordingsAreSharedByNormalAndSlow`, `AudioDecodeTest.allThirtyClipsDecodeOfflineAtBothSpeeds` | Passed |
| FR-18 | 듣기·Cancel·Stop audio·Retry audio·끝난 뒤 다시 | ListenControl | `ListenFlowTest.listenPlaysToTheEndAndAgain`, `ListenFlowTest.stopAndLeavingSilenceTheClip`, `ListenViewModelTest.cancelWhileLoadingAndStopWhilePlaying` | Passed |
| FR-19 | 저장·읽기·사진·음원 실패 보호 | 오류 안내·Retry | `LearningFailureUiTest.failedChoiceKeepsTheQuestionAndHidesTheAnswer`, `ReadRecoveryTest.damagedLearningIsKeptUntilAConfirmedReset`, `LearningViewModelTest.photoErrorBlocksChoiceAndZoomThenRetries` | Passed |
| FR-20 | 일반/느림 선택·기본 일반 | SC-08 Korean playback speed | `VoiceSettingsTest.koreIsChosenSampledAndUsedInTheAnswer`, `VoiceSelectionTest.defaultIsBooqooWithCoffeeSample` | Passed |
| FR-21 | 선택 음성의 커피 미리듣기 | 설정 Listen | `VoiceSelectionTest.sampleUsesCoffeeInSelectedVoice`, `VoiceSettingsTest.koreIsChosenSampledAndUsedInTheAnswer` | Passed |
| FR-22 | 음성 교체 시 중지·누락 대체 금지 | ChangeVoice | `VoiceSelectionTest.voiceSwitchStopsWithoutAutoplay`, `PlayKoreanTest.missingVoiceClipDoesNotBorrowOtherVoice` | Passed |
| FR-23 | 뒤로가기·화면 이탈 시 재생 중단 | Android Back·수명주기 | `BackPolicyTest.eachScreenGoesWhereThePrdSays`, `InterruptionTest.backgroundStopsWithoutResume`, `RecreationTest.photoDetailSettingsAndReplayBack` | Passed |

## 2. 화면·대화상자 (SC-01~09, DG-01~04)

| ID | HTML 기준 | Android 화면·경로 | 증거 | 결과 |
| --- | --- | --- | --- | --- |
| SC-01 | 로고·제목·예시 사진·두 안내·Start/Done | OnboardingScreen | `LaunchTest.launchShowsPrototypeThemeAndFirstScene`, `SettingsViewModelTest.howSwipingWorksReplaysTheGuide` | Passed |
| SC-02 | 인사·연속 카드·Start learning/Continue·Review·All signs·Quiz·3탭 | HomeScreen | `StreakFlowTest.homeShowsWeekAndTodayGoal`, `HomeViewModelTest.homeShowsCountsTenSevenThree`, `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes` | Passed |
| SC-03 | 줄바꿈되는 칩, 흰 2열 단어 목록과 상태 점, 범례, Start this set | BrowseScreen | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `BrowseViewModelTest.wordsShowStatusButNoMeaning` | Passed |
| SC-04 | 닫기·n / N·Undo·진행 막대·질문·덱·두 버튼·힌트 | LearningScreen | `LearningScreenDesignTest.questionShowsChipsAndTheHoldHint`, `HtmlParityTest.questionSemanticsNeverContainMeaning` | Passed |
| SC-05 | 제목 없는 닫기, 연속 머리, 이번 주, I know it / Review tomorrow 카드, 복습 목록, Review N again + Back to home, Undo last swipe | SessionSummaryScreen | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `StreakFlowTest.summaryShowsStreakAndGoal` | Passed |
| SC-06 | 밑줄 탭 필터, 오른쪽 위 단계 칩·한국어·단계 점·분류·남은 시간, 빈 화면 | RecordsScreen | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `RecordsViewModelTest.recordsSortByLatestChoice`, `RecordDetailTest.emptyCollectionLeadsToLearning` | Passed |
| SC-07 | 사진·단어 패널·Memory level·Correct/Wrong·날짜·About this scene | DetailScreen | `RecordDetailTest.filterDetailAndBackWithoutWriting`, `RecordsViewModelTest.sourceExplainsFictionalScene` | Passed |
| SC-08 | Korean voice·Quiz grading·How swiping works·Reset·기기 저장 안내 | SettingsScreen | `VoiceSettingsTest.koreIsChosenSampledAndUsedInTheAnswer`, `QuizFlowTest.checkFirstSavesOnlyOnCheck`, `SettingsResetTest.resetKeepsOnboardingAndVoice` | Passed |
| SC-09 | Photo·배율·Zoom out/Reset view/Zoom in·닫기, 아래 화면 비활성 | PhotoViewer | `PhotoViewerTest.expandZoomsByFiftyPointsAndResets`, `HtmlParityTest.photoViewerHidesTheScreenUnderneath`, `RepeatedUsageTest.zoomedPhotoSurvivesRecreationWithoutBitmapState` | Passed |
| DG-01 | 정답 카드·Got it/See my results·Undo this swipe | AnswerSheet | `LearningScreenDesignTest.answerCoversTheLearningScreenWithTheWordCard`, `RecreationTest.pendingBackDoesNotAcknowledge` | Passed |
| DG-02 | Continue session / Start new session / Cancel | ReplaceSessionDialog | `StartSessionTest.replaceCancelPreservesSession`, `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes` | Passed |
| DG-03 | Reset progress / Cancel | 초기화 확인 | `SettingsViewModelTest.resetCancelChangesNothing`, `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes` | Passed |
| DG-04 | 읽기 오류: Try again / Reset progress / Cancel | 읽기 오류 안내 | `ReadRecoveryTest.damagedLearningIsKeptUntilAConfirmedReset`, `AppCoordinatorTest.readFailureLandsOnRestrictedHomeAndRetryClearsIt` | Passed |

## 3. 오류·빈 상태 (ER-01~10, EM-01~05)

| ID | HTML 기준 | Android 화면·경로 | 증거 | 결과 |
| --- | --- | --- | --- | --- |
| ER-01 | Couldn’t save your choice. Retry/Cancel | 학습 화면 오류 | `LearningFailureUiTest.failedChoiceKeepsTheQuestionAndHidesTheAnswer`, `LearningViewModelTest.classifyFailureKeepsTheAnswerHidden` | Passed |
| ER-02 | 답 확인 실패·팝업 유지 | 정답 화면 오류 | `LearningFailureUiTest.failedConfirmationKeepsTheAnswerOpen`, `LearningViewModelTest.cancelErrorDoesNotConfirmAnswer` | Passed |
| ER-03 | Undo 실패·기존 상태 | Undo 오류 | `LearningViewModelTest.undoFailureKeepsTheChoice` | Passed |
| ER-04 | 새 세션 저장 실패 | 홈·세트 오류 | `HomeViewModelTest.startFailureKeepsHomeAndRetriesTheSameCommand` | Passed |
| ER-05 | 읽기 실패·손상 보호 | 제한 홈·DG-04 | `ReadRecoveryTest.damagedLearningIsKeptUntilAConfirmedReset`, `CorruptDatabaseTest.corruptOpenPreservesOriginalFile` | Passed |
| ER-06 | Image unavailable·Try again/Skip this sign | 사진 오류 카드 | `LearningViewModelTest.photoErrorBlocksChoiceAndZoomThenRetries`, `LearningViewModelTest.skipFailureKeepsTheCard` | Passed |
| ER-07 | Couldn’t play. Tap to retry. | ListenControl 오류 | `ListenViewModelTest.listenAgainAndRetryStartNewRequests`, `AudioManifestTest.damagedClipIsInvalid` | Passed |
| ER-08 | Audio unavailable·비활성 | 누락 음원 | `PlayKoreanTest.missingVoiceClipDoesNotBorrowOtherVoice`, `VoiceSelectionTest.partialVoiceShowsCoverageAndFirstAvailableSample` | Passed |
| ER-09 | 초기화 실패·기존 기록 유지 | 설정 오류 | `SettingsViewModelTest.resetFailureKeepsRecordsAndRetries` | Passed |
| ER-10 | 음성 선호 저장 실패·선택 유지 | 설정 오류 | `VoiceSelectionTest.failedSaveKeepsChoiceWithRetry`, `ChangeVoiceTest.failedSaveKeepsTheChoiceAndRetrySaves` | Passed |
| EM-01 | No signs are ready … Browse this category | 홈 안내 | `HomeViewModelTest.categoryWithoutReadySignsShowsNoticeAndNoSession`, `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes` | Passed |
| EM-02 | 복습 0·Review 타일 비활성 | 홈 Review | `HomeViewModelTest.homeReviewStartsEveryReviewCard`, `StartSessionTest.homeShowsCountsTenSevenThree` | Passed |
| EM-03 | Your collection starts here.·Start learning | My words 빈 화면 | `RecordDetailTest.emptyCollectionLeadsToLearning`, `RecordsViewModelTest.emptyListsSayWhy` | Passed |
| EM-04 | Nothing in this filter.·Show all | 필터 빈 화면 | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `RecordsViewModelTest.emptyListsSayWhy` | Passed |
| EM-05 | 모든 사진 제외·홈 | 빈 세션 | `LearningViewModelTest.skipAllDoesNotCountAsLearning` | Passed |

## 4. 프로토타입 동작

정상 경로의 동작은 `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes` 한 번의 여정에서 모두 실제 APK·Room으로 실행하고, 실행한 동작 집합이 목록과 같아야 통과한다. 오류가 있어야만 나타나는 5개(`read-retry`, `retry`, `cancel-error`, `image-retry`, `skip`)는 해당 오류를 주입하는 테스트가 증거다. `meaning`은 현재 프로토타입에 처리기만 남아 있고 이 동작을 가진 버튼이 없어 제외한다(JVM 테스트가 버튼이 없음을 확인).

| 동작 | HTML 기준 | Android | 증거 | 결과 |
| --- | --- | --- | --- | --- |
| `onboarding-done` | 첫 안내 Start / 다시 보기 Done | OnboardingViewModel.done | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `OnboardingViewModelTest.firstLaunchRequiresOnboardingSave` | Passed |
| `tutorial` | How swiping works | Route.Onboarding(replay) | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `SettingsViewModelTest.howSwipingWorksReplaysTheGuide` | Passed |
| `home` | Learn 탭·Back to home·Start learning | Route.Home | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes` | Passed |
| `records` | My words 탭 | Route.Records | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes` | Passed |
| `settings` | Settings 탭 | Route.Settings | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes` | Passed |
| `back` | 닫기·뒤로 버튼(학습·사진·상세·전체 보기·퀴즈·연속) | BackPolicy·각 화면 | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `BackPolicyTest.eachScreenGoesWhereThePrdSays` | Passed |
| `home-cat` | Start learning 칩 선택 | 홈 칩 | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes` | Passed |
| `category` | Start <카테고리> | StartSession(NEW) | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `HomeViewModelTest.startOpensTheSavedSession` | Passed |
| `continue` | Continue learning | Route.Learning | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `StartSessionTest.continueKeepsFixedOrder` | Passed |
| `review` | Review 타일 | StartSession(REVIEW 전체) | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `ReviewScopeTest.homeReviewDiffersFromSessionReview` | Passed |
| `session-review` | Review N again | StartSession(REVIEW 세션) | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `ReviewScopeTest.homeReviewDiffersFromSessionReview` | Passed |
| `browse` | All signs 타일 | Route.Browse | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes` | Passed |
| `browse-filter` | All signs 카테고리 칩 | BrowseViewModel.select | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes` | Passed |
| `browse-category` | Browse this category | Route.Browse(카테고리) | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `HomeViewModelTest.browseOpensAllSignsForTheCategory` | Passed |
| `set` | Start this set | StartSession(BROWSE) | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `ReviewScopeTest.allSignsStartsAKnownSetAgain` | Passed |
| `modal` | 대화상자 버튼(세션 교체·초기화·퀴즈 떠나기) | DG-02/03, 퀴즈 확인 | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `QuizFlowTest.instantAnswerIsSavedOnceAndCountsTheDay` | Passed |
| `streak` | 연속 카드 | Route.Streak | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `StreakFlowTest.calendarAndResetAndTabsBack` | Passed |
| `month-prev` | 이전 달 | StreakViewModel | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `StreakViewModelTest.monthsGoBackToTheFirstStudiedMonthAndNotPastToday` | Passed |
| `month-next` | 다음 달 | StreakViewModel | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `StreakViewModelTest.monthsGoBackToTheFirstStudiedMonthAndNotPastToday` | Passed |
| `photo` | Expand photo(학습·상세) | PhotoViewer | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `PhotoViewerTest.closePhotoKeepsCard` | Passed |
| `photo-tap` | 학습 사진 탭(onTap) | 사진 탭 → PhotoViewer | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `SwipePolicyTest.dragDoesNotOpenPhoto` | Passed |
| `zoom-in` | Zoom in | ZoomState +50% | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `ZoomStateTest.buttonsStepFiftyPointsWithinOneToFour` | Passed |
| `zoom-out` | Zoom out | ZoomState −50% | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `ZoomStateTest.buttonsStepFiftyPointsWithinOneToFour` | Passed |
| `zoom-reset` | Reset view | ZoomState 100% | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `ZoomStateTest.resetReturnsToTheWholePhoto` | Passed |
| `audio` | Listen / Cancel / Stop audio / Retry audio | ListenViewModel | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `ListenFlowTest.listenPlaysToTheEndAndAgain` | Passed |
| `voice` | 음성 칩 | ChangeVoice | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `VoiceSettingsTest.koreIsChosenSampledAndUsedInTheAnswer` | Passed |
| `grading` | Instant / Check first | 채점 선호 | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `QuizFlowTest.checkFirstSavesOnlyOnCheck` | Passed |
| `mark-review` | Don’t know | Classify(REVIEW) | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `RecallFlowTest.leftRevealsOnlyAfterSave` | Passed |
| `mark-known` | I know it(4초 확인) | Classify(KNOWN) + 확인 토스트 | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `KnownCorrectionTest.buttonKnownShowsCheckForFourSeconds` | Passed |
| `not-known` | I didn’t know | 원자적 정정 | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `KnownCorrectionTest.didntKnowOpensTheAnswerThenNext` | Passed |
| `swipe-known` | 오른쪽 스와이프(onCommit KNOWN) | SwipeGestureAdapter | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `SwipeTest.swipeRightSavesKnownLikeTheButton` | Passed |
| `swipe-review` | 왼쪽 스와이프(onCommit REVIEW) | SwipeGestureAdapter | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `SwipeTest.swipeLeftOpensTheAnswer` | Passed |
| `hold-peek` | 오른쪽 누르고 있기(onPeek) | 뜻 미리보기 | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `SwipeTest.dragBackFromPeekSavesNothing` | Passed |
| `undo` | Undo / Undo this swipe / Undo last swipe | Undo 명령 | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `UndoFlowTest.undoFromPendingAndSummary` | Passed |
| `answer-continue` | Got it, next sign / See my results | AcknowledgeAnswer | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `RecallFlowTest.lastLeftWaitsBeforeSummary` | Passed |
| `quiz` | Quiz 타일 | Route.Quiz | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes` | Passed |
| `quiz-mode` | Random / Mistakes / Category | QuizViewModel | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `QuizViewModelTest.startShowsCountsPerModeAndCategory` | Passed |
| `quiz-cat` | 퀴즈 카테고리 칩 | QuizViewModel | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `QuizFlowTest.finishingShowsTheResult` | Passed |
| `quiz-start` | Start quiz | QuizViewModel | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes` | Passed |
| `quiz-option` | 보기 선택 | AnswerQuiz(즉시) / 선택(확인 후) | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `QuizViewModelTest.answerCommitsOnceEvenOnDoubleTap` | Passed |
| `quiz-check` | Check answer | AnswerQuiz | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `QuizViewModelTest.checkModeSubmitsOnlyOnConfirm` | Passed |
| `quiz-next` | Next question / See results | QuizViewModel | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes` | Passed |
| `quiz-again` | Play again | 같은 모드로 시작 화면 | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `QuizFlowTest.finishingShowsTheResult` | Passed |
| `quiz-review-wrong` | Review wrong words | StartSession(REVIEW 틀린 단어) | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `QuizViewModelTest.resultShowsAccuracyAndReviewsWrongWords` | Passed |
| `record-filter` | All / To review / Known | RecordsViewModel.setFilter | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `RecordsViewModelTest.filtersDoNotMutateRecords` | Passed |
| `show-all` | Show all | RecordsViewModel.showAll | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `RecordsViewModelTest.emptyListsSayWhy` | Passed |
| `detail` | 단어 카드 | Route.Detail | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `RecordDetailTest.filterDetailAndBackWithoutWriting` | Passed |
| `reset` | Reset learning progress | DG-03 → ResetLearning | `HtmlParityTest.allPrototypeActionsHaveWorkingRoutes`, `SettingsResetTest.resetKeepsOnboardingAndVoice` | Passed |
| `read-retry` | 읽기 오류 Try again | AppCoordinator 재조회 | `ReadRecoveryTest.damagedLearningIsKeptUntilAConfirmedReset`, `ReadRecoveryTest.readRetryRestoresPendingThenNext` | Passed |
| `retry` | 저장 오류 Retry | 같은 봉투 재시도 | `LearningFailureUiTest.failedConfirmationKeepsTheAnswerOpen`, `LearningCoordinatorTest.failedCommandIsRetriedAsTheSameEnvelopeOrCancelled` | Passed |
| `cancel-error` | 저장 오류 Cancel | 오류 닫기 | `LearningViewModelTest.cancelErrorDoesNotConfirmAnswer`, `OnboardingViewModelTest.cancelHidesTheErrorWithoutSaving` | Passed |
| `image-retry` | Image unavailable › Try again | 다시 디코딩 | `LearningViewModelTest.photoErrorBlocksChoiceAndZoomThenRetries` | Passed |
| `skip` | Skip this sign | SkipImage | `LearningViewModelTest.skipAllDoesNotCountAsLearning`, `LearningViewModelTest.skipFailureKeepsTheCard` | Passed |

## 5. 의도한 차이(동등성 예외)

다음은 HTML과 다르지만 사용자 결정이나 SRS의 Android 대응으로 유지한다. 위 표의 기능 범위에는 영향이 없다.

| 항목 | HTML | Android | 근거 |
| --- | --- | --- | --- |
| 색 계열 | 검정 버튼·초록 강조 | 파란 버튼·진행·탭, 세이지/로즈 의미색 | 사용자 결정 `77847f5` (style: Android 앱을 파란 계열 디자인으로 변경) |
| 가짜 상태 표시줄·휴대폰 테두리 | 9:41 표시·테두리 | 실제 시스템 바·inset | 계획 1.1-2 |
| 정답 화면 형식 | `<dialog>` | 같은 화면의 상태(Back은 답을 지킴) | Phase 6 결정 4, PRD 8.2 |
| 탭 판정 | 끝 위치 8px 이내면 탭 | 한 번이라도 10dp를 넘으면 탭 아님 | Phase 6 결정 3, PRD 6.2 |
| 학습 사진 대체 텍스트 | 한국어 단어 포함 | "Korean storefront sign"(답 비노출) | Phase 7 결정 3, NFR-05 |
| 웹 Esc·브라우저 뒤로 | popstate | Android Back 정책 | Phase 13, FR-23 |
| 사진 확대 중 재생성 | 해당 없음 | 같은 배율로 다시 열림 | GST-12 |
