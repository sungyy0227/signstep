# SRS 인수 매트릭스 (Phase 18)

기준일 2026-10-28. 기준은 [PRD·SRS](../../PRD_SRS.md) 14절 AC-01~32와 15절 AC-33~40, [구현 계획](../../docs/superpowers/plans/2026-10-20-android-implementation-plan.md) 5절이다. 각 행은 실제로 실행한 증거만 적는다.

- **Passed**: 자동 테스트나 기기 실행 증거가 요구 전체를 덮고, 이번 P18 실행에서 실패가 없었다.
- **Blocked**: 자동 부분은 통과했지만 요구에 사람이 필요한 항목(독립 감수, 시험자 관찰, 실제 휴대폰, TalkBack 음성)이 있어 끝나지 않았다. 무엇이 막혔는지 함께 적는다.
- **Failed**: 재현된 결함이 남아 있다. 이번 실행에는 없다.

실행 위치 약어: JVM(`:domain/:data/:app:check`), A26(AVD `SignSwipe_API26`), A33(관리 기기 `pixelApi33`), A37(AVD `SignSwipe_API37`), S(서버 Vitest), 외부(스크립트·평가 runner). 각 실행 횟수·결과는 [Phase 18 보고서](phase-reports/phase-18.md)에 있다.

## AC-01~32 (기존 HTML 기능과 SRS 추가 요구)

| AC | 요약 | 증거 (클래스 › 테스트) | 위치 | 결과 |
| --- | --- | --- | --- | --- |
| AC-01 | 최초 안내→홈, 기본 부끄, 10/7/3 | LaunchTest › `firstLaunchRequiresOnboardingSave`; StartSessionTest › `homeShowsCountsTenSevenThree`; VoiceSettingsTest(부끄 기본); FullAcceptanceTest › `fullPrototypeJourneyInEnglishAndJapanese` | A26·A33 | Passed |
| AC-02 | 10개 세션, 답 미노출, 실제 뒷카드 2→1→0 | RecallFlowTest › `leftRevealsOnlyAfterSave`, `deckUsesNextRealCards`; AccessibilityTest › `questionTalkBackDoesNotLeakAnswers` | A26·A33 | Passed |
| AC-03 | 오른쪽 해제·버튼 KNOWN, 짧은·세로·다른 pointer 무시 | SwipeTest › `swipeRightSavesKnownLikeTheButton`, `shortOrVerticalDragDoesNothing`, `secondPointerCannotFinishFirst`, `frameExitCommitsOnce`; SwipePolicyTest | JVM·A26 | Passed |
| AC-04 | 왼쪽→답·확인→다음, 24시간 | RecallFlowTest › `leftRevealsOnlyAfterSave`; LearningReducerTest(24시간 날짜) | JVM·A26 | Passed |
| AC-05 | 마지막 왼쪽은 결과보다 답 우선 | RecallFlowTest › `lastLeftWaitsBeforeSummary` | A26 | Passed |
| AC-06 | 세 위치 Undo, 음성 선택 불변 | UndoFlowTest › `undoRestoresPreviousDates`, `undoFromPendingAndSummary`, `secondUndoRejected`; LearningViewModelTest › `undoDoesNotResetLocaleOrVoice` | JVM·A26 | Passed |
| AC-07 | 정답 대기 중 프로세스 종료→같은 답 | 외부 `tools/verify-process-death.ps1`(실제 프로세스 kill·재실행, P13); ResumePolicyTest | 외부 A26·JVM | Passed |
| AC-08 | 읽기 실패→재시도→미확인 답 복원 | ReadRecoveryTest(app 계측·JVM); CorruptDatabaseTest | JVM·A26 | Passed |
| AC-09 | 전체 복습과 세션 복습 구별 | ReviewScopeTest; SelectionPolicyTest | JVM·A26 | Passed |
| AC-10 | 기록 필터·상세·확대 왕복에 기록 불변 | RecordDetailTest; PhotoViewerTest; RecreationTest › `recreateKeepsUndoAndFilter` | A26 | Passed |
| AC-11 | 설정 Listen·Kore 교체·자동 재생 없음 | VoiceSettingsTest; VoiceSelectionTest; ChangeVoiceTest | JVM·A26 | Passed |
| AC-12 | Kore 일관·재실행 유지 | VoiceSettingsTest; PreferencesStoreTest; LocaleRecreationTest › `languageChangeKeepsTheVoiceAndTheKoreanClip` | A26·A33 | Passed |
| AC-13 | 음원 누락·파손→비활성/Retry, 다른 목소리로 대체 없음 | AudioManifestTest › `missingVoiceClipDoesNotBorrowOtherVoice`; ListenViewModelTest; PlaybackGenerationTest | JVM | Passed |
| AC-14 | 초기화 범위·선호/자산 보존 | SettingsResetTest; StudyHistoryStoreTest; SettingsViewModelTest › `resetKeepsTheLanguage` | JVM·A26 | Passed |
| AC-15 | 사진·저장·초기화 실패 보존 | LearningFailureUiTest; LearningViewModelTest › `photoErrorBlocksChoiceAndZoomThenRetries`, `skipFailureKeepsTheCard`; AtomicCommitTest | JVM·A26 | Passed |
| AC-16 | 모든 시스템 Back | RecreationTest › `pendingBackDoesNotAcknowledge`, `photoDetailSettingsAndReplayBack`; BackPolicyTest | JVM·A26 | Passed |
| AC-17 | 홈키·잠금·focus 중지, 자동 재개 없음 | InterruptionTest › `backgroundStopsWithoutResume`, `focusLossNeverAutoResumes`; RecreationTest | A26 | Passed |
| AC-18 | 비행기 모드에서 두 목소리 40개·전 기능 | OfflineLanguageTest › `offlineInstallNeedsNoLanguageDownload`(네트워크 끈 상태); AudioDecodeTest › `allFortyClipsDecodeOffline`; LocalizationAssetsTest | A26(호스트에서 차단)·A33(비행기 모드) | Passed |
| AC-19 | TalkBack·200%·320/390/430dp·짧은 화면 | AccessibilityTest › `largeTextKeepsConfirmationReachable`(320dp·200%·짧은 높이 569dp, en·ja), `pseudoLocalesKeepTheAnswerReachable`(같은 조건에서 en-XA·ar-XB, RTL에서 닫기 버튼 좌우 반전), `widerPhoneWidthsKeepTheAnswerReachable`(200%에서 390dp·430dp, 2026-10-28 추가), `questionTalkBackDoesNotLeakAnswers`; LearningScreenDesignTest › `questionSemanticsNeverContainMeaning`; MissionLayoutTest | A26·A33 | **Blocked**: 실제 TalkBack 음성 탐색은 사람 확인 필요 |
| AC-20 | 기기·앱·OS 앱 언어 en/ja, 미지원은 영어 | LanguageSelectionPolicyTest; LocaleRecreationTest › `osLanguageSettingIsFollowed`, `settingsChoiceSurvivesAndRecordsFilterStays` | JVM·A26·A33 | Passed |
| AC-21 | 언어 변경·재생성·늦은 해설에도 상태 보존 | LocaleRecreationTest 5개; LearningViewModelTest › `slowJapaneseResponseCannotReplaceEnglish`, `languageChangeWhileSavingKeepsOneWrite` | JVM·A26·A33 | Passed |
| AC-22 | en/ja UI·20해설·서식·감수·승인 | JapaneseResourcesTest; ExplanationResolverTest; EditorialValidatorTest; EditorialReleaseTest › `draftCannotShip` | JVM | **Blocked**: 일본어 UI·해설·퀴즈는 draft. 독립 감수 기록 없음(P17 gate) |
| AC-23 | 오프라인 첫 일본어 전환·초기화, 새 언어 fixture | OfflineLanguageTest; LocalizationAssetsTest › `installedAssetsProvideBothLanguagesWithoutDownloading`; ExplanationResolverTest › `newLanguageDoesNotChangeLearningSchema`; SettingsResetTest | JVM·A26·A33 | Passed |
| AC-24 | 의존 경계·DI·TDD·원자성·경쟁·실기기 인수 | DependencyRuleTest; AtomicCommitTest; ConcurrentWriteTest; CommitCancellationTest; GeneratedCommandSequenceTest; 각 Phase 보고서 TDD 증거 | JVM·A26 | **Blocked**: 실제 휴대폰 인수 미수행 |
| AC-25 | 누름 유지 미리보기·해제/되돌림/왼쪽 끝 | SwipeTest › `holdRightPeeksThenReleaseSavesKnown`, `dragBackFromPeekSavesNothing`, `farLeftFromPeekSavesReview`; StartSessionTest › `heldPreviewIsShownButNotInTheAccessibilityTree` | A26 | Passed |
| AC-26 | 버튼 뒤 4초 확인·정정·Undo | KnownCorrectionTest 4개 | A26 | Passed |
| AC-27 | 학습일·연속·Undo/정정/Reset·자정 | StreakPolicyTest; StreakFlowTest; SystemLocalDateAdapterTest | JVM·A26 | Passed |
| AC-28 | 홈·결과·연속 화면 표시 일치 | StreakFlowTest; StreakViewModelTest; HomeViewModelTest | JVM·A26 | Passed |
| AC-29 | 단계 규칙·간격·Undo 복구 | MemoryPolicyTest; LearningReducerTest | JVM | Passed |
| AC-30 | 버전 1 기록 마이그레이션 | LearningStateMigrationTest; SchemaRetentionTest › `versionOneRowIsReadAsLevelsAndRewrittenOnTheNextCommit` | JVM·A26 | Passed |
| AC-31 | 퀴즈 3모드·2유형·보기·제출 1회 | QuizPolicyTest; QuizViewModelTest; QuizBankValidatorTest; QuizFlowTest | JVM·A26 | Passed |
| AC-32 | 채점 방식·학습일·Undo 만료 | QuizFlowTest › `checkFirstSavesOnlyOnCheck`; QuizViewModelTest | JVM·A26 | Passed |

## AC-33~40 (현장 미션)

| AC | 요약 | 증거 | 위치 | 결과 |
| --- | --- | --- | --- | --- |
| AC-33 | 상황 선택→촬영 안내→명시적 전송, 언어/회전/뒤로/큰 글자/TalkBack | MissionEntryTest; MissionLayoutTest(200%·일본어·live region); MissionViewModelTest(취소·촬영 앱 없음) | JVM·A26 | **Blocked**: 실제 카메라 촬영과 TalkBack 음성은 실기기 필요 |
| AC-34 | 실제 점포 정답·비슷한 업종 오답·단서 부족 보류 | 서버 policy/judge 테스트; 17D holdout 37장(오답 승인 0, 정상 12/15, 보류 11/11) | S·외부 | Passed (인터넷 사진·AI 라벨 한계는 [검증 기록](field-mission-validation.md)) |
| AC-35 | 키 누출 없음·접근 만료·한도·입력 위조 거절 | 서버 access/quota/contract 테스트; 17D 커밋 전 비밀 값 검사 0건; P19 패키지 검사 | S·외부 | Passed |
| AC-36 | 중복 제출·재시도·충돌·중단, 결과 1회 반영 | 서버 캐시·충돌 테스트; MissionStorageTest; MissionViewModelTest | S·JVM·A26 | Passed |
| AC-37 | MATCH/NO_MATCH만 하루 목표 +1, migration 보존 | MissionStorageTest; MissionMigrationTest; MissionViewModelTest | JVM·A26 | Passed |
| AC-38 | 비행기 모드에서 기존 기능 정상, 미션은 제출 안내, 오류별 회복 | OfflineLanguageTest; MissionViewModelTest(오프라인·timeout·429·402·저장 실패); WorkerHttpTransportTest | JVM·A26·A33 | Passed |
| AC-39 | 새 실제 사진 30장 이상 사전 라벨 검토·고정 정책 평가 | 17D 평가(77장, holdout 37장, 라벨은 사용자 요청에 따른 Codex 비전 검토) | 외부 | Passed (사람 승인 아님을 명시) |
| AC-40 | 실기기→배포 Worker→JEV, 임시사진 삭제·신규 문안 감수·사용자 관찰·운영 인계 | 배포 Worker b3f52fe7 health 확인만 | — | **Blocked**: 실제 휴대폰 영상·문안 감수·사용자 관찰 없음 |

## 사람 gate 요약

| gate | 상태 | 영향 |
| --- | --- | --- |
| P17 일본어 독립 감수(UI·20해설·퀴즈·미션 문안) | 미수행. `localization-review.csv` 전부 draft, release 빌드는 의도대로 차단 | AC-22, AC-40 |
| P18 시험자 5명 관찰(영어·일본어 각 2명 이상) | 미수행. 참여자 미확보([관찰 기록](user-observation.md)) | P18 완료 gate, SRS 사용자 목표 |
| 실제 휴대폰 통합(촬영→Worker→JEV)과 TalkBack 음성 탐색 | 미수행. 휴대폰이 adb에 연결된 적 없음 | AC-19, AC-24, AC-33, AC-40 |

AC 40개 중 Passed 35개, Blocked 5개(AC-19/22/24/33/40), Failed 0개다. Blocked 5개는 모두 위 세 가지 사람 gate 때문이며 자동 부분은 통과했다. 사람 gate가 열려 있으므로 **Phase 18은 완료가 아니다.**
