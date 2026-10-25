# Phase 13 — Android 뒤로·복원·재생 중단

기준일: 2026-10-25. 범위는 [구현 계획](../../../docs/superpowers/plans/2026-10-20-android-implementation-plan.md)의 **Phase 13만**이다.

- 기준은 SRS 8.1~8.3(시작·재생성·상태 보존, 뒤로가기, 시스템·음성), 설계서 6.4와 UND-06/07·AUD-10/11·UI-02~06/10이다.
- 웹의 Esc(정답 확인)는 Android Back으로 옮기지 않는다. Android Back은 미확인 답을 그대로 둔다.

## 구현 결과

| 영역 | 내용 |
| --- | --- |
| `A/ui/navigation/BackPolicy.kt` | `BackPolicy.resolve(AppNavigationState): BackDecision`. 우선순위: 사진 확대 닫기 → 저장 중이면 대기 → 확인창 취소 → 미확인 답 유지 → 화면별 이동(학습→홈·세션 유지, 결과→홈·Undo 만료, 상세→My words, 설정·전체 보기·기록·연속 학습→홈, 퀴즈→Leave this quiz? 판단, 안내 다시 보기→설정, 최초 안내·홈→OS 기본). `PolicyBackHandler`가 Exit일 때는 Back을 가로채지 않는다 |
| 화면 연결 | 학습(질문·정답·결과 한 곳), 상세(사진 확대 우선), 설정, 기록, 전체 보기, 연속 학습, 퀴즈, 첫 안내의 BackHandler를 모두 이 정책으로 바꿨다. 정답 시트의 빈 BackHandler는 정책으로 대체. 세션 교체 확인창은 처리 중이면 Back으로 닫히지 않게 고쳤다 |
| **수정한 결함** | 학습 화면(SC-04)·결과(SC-05)에 Back 처리가 없어 시스템 Back이 **앱을 종료**했다. 이제 홈으로 가고 세션은 Continue로 남는다(결과에서는 Undo 만료) |
| `A/platform/lifecycle/AppInterruptionAdapter.kt` | Activity `onStop`(홈키·최근 앱·화면 잠금)에서 `stop(BACKGROUND)`. 돌아와도 자동 재생하지 않는다. `MainActivity`가 관찰자로 등록 |
| `R/audio/Media3SpeechAdapter.kt` | **수정한 결함**: 일시적 포커스 상실은 Media3가 재생을 "억제"만 하고 포커스를 돌려받으면 다시 재생했다. `onPlaybackSuppressionReasonChanged`에서 정지로 바꿨다. 영구 상실·이어폰 분리는 Phase 11대로 정지 |
| 상세 사진 확대 | 확대를 열면 Listen 재생을 멈춘다(AUD-10 확대) |
| `android/tools/verify-process-death.ps1`, `android/test-fixtures/process-death-scenarios.json` | 실제 프로세스 종료 검증. 설치본을 adb로 조작해 상태를 만들고, 홈 → 앱 프로세스 SIGKILL(저메모리 종료와 같은 방식) 또는 force-stop 뒤 재실행해 화면을 검사한다 |

## 요구 ID와 테스트

| 요구 | 테스트 | 실행 위치 |
| --- | --- | --- |
| UI-02 | BackPolicyTest › `eachScreenGoesWhereThePrdSays`, `firstGuideAndHomeUseTheSystemDefault`, `photoClosesFirst`, `savingWaitsAndDialogsCancel`; RecreationTest › `photoDetailSettingsAndReplayBack`(사진만 닫힘, 학습→홈, 상세→같은 필터, 안내 다시 보기→설정→홈) | JVM, API 26/37 |
| UI-03 | BackPolicyTest › `pendingBackDoesNotAcknowledge`; RecreationTest › `pendingBackDoesNotAcknowledge`(Back 두 번에도 팝업·DB pending 그대로) | JVM, API 26/37 |
| UI-04·UND-06 | RecreationTest › `recreateKeepsUndoAndFilter`(재생성 뒤 2/3·Undo 동작, My words Known 필터 유지), `pendingBackDoesNotAcknowledge`(재생성 뒤 팝업 유지) | API 26/37 |
| UI-05·UND-07 | verify-process-death › `pending-answer`(정답 팝업 복구, Undo this swipe 없음), `active-session`(홈 Continue · word 2 of 10 · Today 1 / 10) | API 26/37 외부 스크립트 |
| UI-06 | verify-process-death › `killed-right-after-tap`(분류 탭 직후 force-stop, 다음 단어 = 오늘 수 + 1로 한 번만 또는 전혀 반영) | API 26/37 외부 스크립트 |
| AUD-10·UI-10 | InterruptionTest › `backgroundStopsWithoutResume`(Activity CREATED에서 1초 안에 정지, RESUMED 뒤 1.5초 무음) | API 26/37 |
| AUD-11 | InterruptionTest › `focusLossNeverAutoResumes`(일시·영구 포커스 상실 모두 1초 안에 정지, 포커스 반환 뒤 무음) | API 26/37 |

## TDD 증거

로그는 git에서 제외되는 저장소 루트 `artifacts/phase-13/`에 있다.

| 단계 | 명령 | 결과 |
| --- | --- | --- |
| RED JVM | `:app:testDebugUnitTest --tests '*BackPolicyTest*'` | 항상 Exit인 스텁. 5개 중 4개 실패(`red-backpolicy.log`). `firstGuideAndHomeUseTheSystemDefault`는 기대값이 Exit라 스텁에서도 통과 |
| RED 기기 | 화면 코드 변경을 `git stash`로 빼고 새 기기 테스트만 API 37에서 실행 | `red-device-api37.log`: 5개 중 3개 실패. 학습 Back에서 Activity가 끝나 `No compose hierarchies found`(2개), 일시적 포커스 상실 뒤 재생 계속(1개). `pendingBackDoesNotAcknowledge`는 이전 정답 시트의 빈 BackHandler로 이미 통과 |
| RED 강화 | 백그라운드 테스트가 4초 클립이 저절로 끝나도 통과할 만큼 느슨했다(대기 5초) → 1초로 줄여 다시 stash 실행 | `red-interruption-api37.log`: 2개 모두 실패 |
| 첫 외부 스크립트 | `am kill`은 아직 cached가 아닌 백그라운드 앱을 죽이지 않아 2개 시나리오가 "process still alive"로 실패 → 디버그 앱 uid의 `run-as … kill -9`로 변경 | 이후 통과 |
| GREEN | 아래 | |

**최종 GREEN.** `android/`에서 실행했다. 에뮬레이터는 한 번에 하나씩, 오디오를 켠 헤드리스로 띄웠다.

```text
./gradlew :domain:check :data:check :app:check :app:assembleDebug → BUILD SUCCESSFUL (green-check.log)
ANDROID_SERIAL=emulator-5556 … :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest → data 22/22, app 59/59 (green-api37.log)
ANDROID_SERIAL=emulator-5554 … 같은 명령 → data 22/22, app 59/59 (green-api26.log)
.\tools\verify-process-death.ps1 -Serial emulator-5556 → 3 of 3 (process-death-api37.log)
.\tools\verify-process-death.ps1 -Serial emulator-5554 → 3 of 3 (process-death-api26.log)
```

| 결과 | 테스트 수 · 실패 |
| --- | --- |
| JVM 합계 | 253 · 0 (domain 108 / data 31 / app 114) |
| data instrumented | API 26 22 · 0, API 37 22 · 0 |
| app instrumented | API 26 59 · 0, API 37 59 · 0 (RecreationTest 3, InterruptionTest 2 추가) |
| process death | API 26 3/3, API 37 3/3 |

`killed-right-after-tap`은 타이밍에 따라 결과가 달라지는 시나리오다. API 37 첫 실행은 저장 전에 죽어 "word 1, today 0", 이후 실행들은 저장 뒤에 죽어 "word 2, today 1"이었다. 두 경우 모두 일관되며 중복 반영은 없었다.

## 기기·버전

`SignSwipe_API26`(Android 8.0.0, emulator-5554), `SignSwipe_API37`(Android 17, emulator-5556). 새 의존은 없다. 외부 스크립트는 Windows PowerShell 5.1에서 실행했다.

## 결정·계획과의 차이

1. **정책 적용 방식**: Back을 한 곳에서 가로채지 않고, 각 화면이 자기 상태로 `AppNavigationState`를 만들어 같은 `BackPolicy`를 묻는다. 확인창은 Compose `Dialog`가 Back을 먼저 받으므로, 각 확인창의 `onDismissRequest`가 같은 규칙(처리 중이면 무시)을 따른다.
2. **포커스 상실 검증 방법**: 다른 앱 대신 테스트가 직접 오디오 포커스를 요청해 상실을 만든다. 이어폰 분리(BECOMING_NOISY)는 에뮬레이터에서 신호를 만들 수 없어 Phase 11의 `setHandleAudioBecomingNoisy` + 정지 처리 코드 검토로만 남는다.
3. **화면 잠금**: 잠금은 Activity `onStop`과 같은 경로라 `backgroundStopsWithoutResume`으로 대신했다. 실제 전원 버튼 잠금은 자동화하지 않았다.
4. **process death 방식**: 계획의 "앱 종료/force-stop"을 홈 → 앱 프로세스 SIGKILL(백그라운드 회수와 같음)과 force-stop 두 가지로 나눴다.

## 잔여 이슈·다음 Phase 인계

| 항목 | 소유·조건 |
| --- | --- |
| 실제 이어폰 분리·전원 버튼 잠금의 실기기 확인 | P18 인수(실기기) |
| 저장 중 프로세스 종료의 원자성·응답 소실 회귀 강화 | P14 |
| 정답 확인 중 설정 진입 차단(SRS 6.1-7): 정답 시트가 화면 전체를 덮어 하단 탭이 없으므로 진입 경로가 없다. 별도 테스트는 P15 동등성 점검에서 | P15 |
