# Phase 10 — 설정·초기화·오류·빈 상태

기준일: 2026-10-25. 범위는 [구현 계획](../../../docs/superpowers/plans/2026-10-20-android-implementation-plan.md)의 **Phase 10만**이다.

- 기준은 SRS ER-01~06/09·EM-01~05, 설계서 UND-10·DB-11/12·GST-11·UI-07과 HTML 프로토타입 `src/app.js`(`settings`, `resetDialog`, `progressError`, `readAgain`, `imageView`의 photo-error, `skip`)다.
- 음성 선택(P12)·퀴즈 채점(P10C)·앱 언어(P16)는 Settings에 아직 없다.

## 구현 결과

| 영역 | 내용 |
| --- | --- |
| `D/port/LearningStore.kt` `replaceUnreadable()` | 학습자가 확인한 초기화만을 위한 경로다. 읽을 수 없는 학습(손상 payload·지원하지 않는 payload 버전·모순·이력 손상)을 빈 상태로 바꾸고 revision을 올린다. 읽을 수 있는 학습이면 Conflict로 거절한다. 그 밖의 명령은 여전히 손상을 덮어쓰지 않는다 |
| `R/storage/RoomLearningStore.kt` | 위 경로를 한 트랜잭션으로 구현(state 행 교체 + 이력 삭제). Room이 파일 자체를 열 수 없으면 실패하고 파일은 그대로 둔다 |
| `D/application/ExecuteLearningCommand.kt` `reset()` | 읽을 수 있으면 ResetLearning 명령(receipt·Retry envelope), 읽을 수 없으면 `replaceUnreadable()`. 둘 다 Undo 토큰을 끝낸다 |
| `A/ui/settings/{SettingsViewModel,SettingsScreen}.kt` | SC-08: How swiping works(→ 안내 → Done → 설정), Reset learning progress(기록·세션이 있거나 읽기 실패일 때만 활성), "No learning progress to reset.", 기기 저장 안내, 완료 알림, Couldn’t reset your progress. + Retry/Cancel, 하단 탭 |
| `A/ui/navigation/ConfirmationDialogs.kt` | DG-03 Reset learning progress?(Reset progress / Cancel). 바깥 탭·Cancel은 아무것도 바꾸지 않는다 |
| `A/ui/home` | DG-04 읽기 오류: We couldn’t open your progress. + Try again / Reset progress와 안내 문구. 초기화 성공 시 다시 라우트를 정한다. 실패 시 오류 표시 |
| `A/ui/learning` | ER-06 사진 오류: 사진을 디코딩하지 못하면 앞 카드가 Image unavailable · Try again · Skip this sign으로 바뀌고 분류·스와이프·확대가 막힌다. Try again은 다시 디코딩한다. Skip은 SkipImage 명령(기록·학습 이력 없음), 실패하면 카드 유지 + Couldn’t skip this sign. Retry/Cancel. 전부 건너뛰면 EM-05 빈 세션 |
| `A/ui/components/Controls.kt` `SceneImage` | 디코딩 실패 콜백과 재시도 키(`attempt`) |

빈 상태 EM-01(카테고리 후보 0 → Browse this category)·EM-03/04(My words)·EM-05(전부 건너뜀)는 P4·P8·P9에서 만든 경로를 이번 Phase 테스트로 확인했다. EM-02(복습 0)는 홈 Review가 0이면 비활성이다.

## 요구 ID와 테스트

| 요구 | 테스트 | 실행 위치 |
| --- | --- | --- |
| ER-05·DB-11 | ReadRecoveryTest(JVM) › `readRetryRestoresPendingThenNext`(손상 중 Try again은 오류 유지·쓰기 없음, 복구 뒤 미확인 답 → 확인 → 다음 사진), `homeResetLeavesTheReadError` | JVM |
| ER-05·DB-12 | ExecuteLearningCommandTest › `explicitResetReplacesOnlyUnreadableLearning`(손상 중 다른 명령은 Unavailable); AtomicCommitTest › `explicitResetReplacesOnlyUndecodableLearning`(실제 Room: 읽을 수 있으면 Conflict, 손상 payload는 revision 9→10 빈 상태, 다시 열어도 유지); ReadRecoveryTest(기기) › `damagedLearningIsKeptUntilAConfirmedReset` | JVM, API 26/37 |
| ER-09 | `failedUnreadableResetKeepsTheDamage`; SettingsViewModelTest › `resetFailureKeepsRecordsAndRetries` | JVM |
| UND-10·UI-12 | `resetCancelChangesNothing`, `resetKeepsOnboardingAndVoice`; SettingsResetTest › `resetKeepsOnboardingAndVoice`(실제 저장소에서 안내·음성 그대로, How swiping works → Done → 설정 복귀) | JVM, API 26/37 |
| UI-07 | `resetNeedsSomethingToReset`; 기존 RecordsViewModelTest › `emptyListsSayWhy`, HomeViewModelTest › `categoryWithoutReadySignsShowsNoticeAndNoSession` | JVM |
| ER-06·GST-11 | LearningViewModelTest › `photoErrorBlocksChoiceAndZoomThenRetries`, `skipAllDoesNotCountAsLearning`(기록·이력 없음, 제외 3개, Empty), `skipFailureKeepsTheCard` | JVM |
| ER-02 | `cancelErrorDoesNotConfirmAnswer`(Cancel은 commit 없음, 답 유지) | JVM |

## TDD 증거

로그는 git에서 제외되는 저장소 루트 `artifacts/phase-10/`에 있다.

| 단계 | 명령 | 결과 |
| --- | --- | --- |
| RED JVM | `.\gradlew.bat :domain:test :app:testDebugUnitTest --continue` | `reset()`은 항상 Unavailable(IO), SettingsViewModel·홈 초기화·사진 오류 함수는 빈 함수. domain 76개 중 1개, app 81개 중 10개 실패. 예: `expected Applied, got Unavailable(reason=IO)`, `expected:<SKIP> but was:<null>`, `expected:<Empty> but was:<Question(…)>` — `red-jvm-messages.txt`. `readRetryRestoresPendingThenNext`와 `cancelErrorDoesNotConfirmAnswer`는 기존 동작이라 처음부터 통과했다(회귀 테스트로 둔다) |
| RED 기기 | — | 화면을 연결한 뒤 계측 테스트를 작성했기 때문에 기기 RED는 따로 남기지 않았다 |
| GREEN | 위 구현 | 아래 최종 결과 |

**최종 GREEN.** `android/`에서 실행했다. 에뮬레이터는 한 번에 하나씩 띄웠다.

```text
.\gradlew.bat :domain:check :data:check :app:check :app:assembleDebug → BUILD SUCCESSFUL (green-check.log)
ANDROID_SERIAL=emulator-5554 … :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest → data 19/19, app 45/45 (green-api26.log, green-api26-data.log)
ANDROID_SERIAL=emulator-5556 … 같은 명령 → data 19/19, app 45/45, exit 0 (green-api37.log)
```

| 결과 | 테스트 수 · 실패 |
| --- | --- |
| JVM 합계 | 178 · 0 (domain 76 / data 21 / app 81) |
| data instrumented | API 26 19 · 0, API 37 19 · 0 |
| app instrumented | API 26 45 · 0, API 37 45 · 0 (ReadRecovery 1, SettingsReset 1 추가) |

## 기기·버전

`SignSwipe_API26`(Android 8.0.0, emulator-5554), `SignSwipe_API37`(Android 17, emulator-5556), 헤드리스. 새 의존은 없다.

## 결정·계획과의 차이

1. **손상 상태의 초기화 경로 추가**: P3 저장소는 손상을 절대 덮어쓰지 않아서, DG-04의 "Reset progress"가 실제로 동작할 길이 없었다. 설계 5.3의 "경로가 없으면 보호 오류·재시도·명시적 초기화"에 맞춰 `replaceUnreadable()`을 포트에 추가했다. 확인 대화상자를 거친 초기화만 이 경로를 쓰고, 파일 자체가 열리지 않는 손상(SQLite 파일 손상·더 새 schema)은 여전히 지우지 않고 초기화 실패로 보고한다.
2. **계측 테스트 이름**: 계획의 `FailurePreservationTest` 대신 `SettingsResetTest`를 만들었다. 저장 실패 주입(분류·확인·Undo·skip·reset 실패)은 실제 UI에 고장 난 Room을 넣기 어려워 JVM ViewModel 테스트로 검증했고, 실제 Room에서는 읽기 손상과 초기화를 검증했다.
3. **사진 오류 감지**: 번들 사진은 정상이라 기기에서 사진 실패를 재현하는 테스트는 없다. 디코딩 실패 콜백 → ViewModel → 화면 상태 경로는 JVM 테스트로 확인했다.

## 잔여 이슈·다음 Phase 인계

| 항목 | 소유·조건 |
| --- | --- |
| Reset이 학습일(studyDays)도 지움(STK-06) | P10B |
| 퀴즈 채점 방식 설정과 Reset 후 유지(MCQ-12) | P10C |
| 음성 선택·미리듣기 | P12 |
| 파일 단위 손상의 복구 안내 | P14 |
