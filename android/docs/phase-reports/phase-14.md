# Phase 14 — 저장 장애·경쟁·복원 통합

기준일: 2026-10-25. 범위는 [구현 계획](../../../docs/superpowers/plans/2026-10-20-android-implementation-plan.md)의 **Phase 14만**이다.

- 기준은 설계서 UND-11/12, DB-13~16, QLT-05와 SRS 8.1(실제로 저장된 결과만 복구, 중복 반영 금지)이다.
- `LearningStore`와 `CommandEnvelope`의 인터페이스는 바꾸지 않았다.

## 결과 요약

장애·경쟁·취소·스키마·손상을 실제 Room 파일과 실제 스레드로 다시 검사했다. **저장 계층(Room 트랜잭션·receipt·revision·손상 보호)에서는 결함이 재현되지 않았다.** 재현된 결함은 하나, Undo/"I didn't know"의 오래된 snapshot이 그 뒤에 저장된 변경을 덮어쓰는 문제(UND-12)였고 고쳤다.

| 영역 | 내용 |
| --- | --- |
| **수정한 결함 (UND-12)** | Undo 토큰은 분류 직전 상태 전체를 들고 있고, 유효성은 세션 구조(같은 세션·마지막 분류 카드·커서)만 봤다. 토큰을 만든 뒤 다른 경로로 저장된 변경(예: 같은 저장소의 퀴즈 답)이 있으면 Undo가 그 변경을 지웠다. `UndoToken.savedRevision`을 추가하고, `LearningCoordinator`가 발급·확인(Keep) 때 저장 revision으로 맞추며, `ExecuteLearningCommand`가 Undo·정정 전에 현재 revision과 다르면 `INVALID_UNDO`로 거절한다(토큰 만료). 순수 reducer 테스트처럼 저장소 없이 만든 토큰(`null`)은 검사하지 않는다 |
| `RI/storage/FaultPoints.kt` (androidTest 전용) | `FaultPoint` BEFORE_WRITE / AFTER_STATE_WRITE / AFTER_COMMIT_BEFORE_RESPONSE. 실제 DAO·저장소를 감싸 그 지점에서 commit을 붙잡는다. 테스트 소스에만 있어 제품에서 바깥이 조작할 스위치가 없다 |
| `RI/storage/{CommitCancellationTest,ConcurrentWriteTest,SchemaRetentionTest,CorruptDatabaseTest}.kt` | 아래 표 |
| `DT/policy/GeneratedCommandSequenceTest.kt`, `android/test-fixtures/failing-seeds.json` | 시드 30개 × 1,500단계 무작위 명령열(시작·분류·확인·Undo(오래된 토큰 포함)·정정·건너뛰기·퀴즈·Reset, 저장 실패·응답 소실·Retry/Cancel, 며칠씩 뛰는 시계). 매 단계 불변식, revision = 실제 쓰기 수, 쓰기 없이 상태 변화 없음, Applied가 보고한 상태 = 저장 상태, 세션 id 재사용 없음, Undo는 토큰의 revision에서만 적용을 검사한다. 결과 종류별 횟수를 세어 Undo 적용/거절·Retry AlreadyApplied 등이 실제로 일어났는지도 강제한다. 깨졌던 seed는 JSON에 남겨 3,000단계로 다시 돌린다 |
| `A/bootstrap/LaunchTest` (테스트만) | Phase 12에서 남긴 API 26 콜드 부팅 직후 실패가 이번에도 재발해 고쳤다. 첫 실행에서 사진이 문구보다 조금 늦게 배치되는데 바로 단언하고 있었다 → 표시될 때까지(최대 10초) 기다린 뒤 단언 |

## 요구 ID와 테스트

| 요구 | 테스트 | 실행 위치 |
| --- | --- | --- |
| UND-11 | StaleCommandTest › `resetThenOldRetryNeverResurrects`(Reset이 대기 중 Retry를 버리고, 옛 봉투 자체도 Conflict), `resetThenLostResponseRetryNeverResurrects`(저장됐지만 응답을 못 받은 분류 → Reset → Retry는 AlreadyApplied로 현재(빈) 상태만 돌려줌, Undo 없음) | JVM |
| UND-12 | StaleCommandTest › `staleUndoCannotOverwriteNewState`, `staleCorrectionCannotOverwriteNewState`, `ownConfirmationKeepsUndoValid`(자기 확인 뒤 Undo는 그대로 가능); LearningCoordinatorTest › `classificationIssuesTokenAndConfirmationKeepsIt`(확인이 토큰 revision을 따라 올림); GeneratedCommandSequenceTest | JVM |
| DB-15 | CommitCancellationTest › `cancelBeforeWriteChangesNothing`, `cancelAfterStateWriteRollsBack`(상태 행이 써진 뒤 취소 → 롤백, history 0), `cancelAfterCommitReadsPersistedResult`(응답 전 취소 → DB에는 결과, 같은 명령 Retry는 AlreadyApplied, history 1) | API 26/37 |
| DB-16·DB-04·DB-07 | ConcurrentWriteTest › `sameRevisionRaceAppliesExactlyOne`(20회 × 8개 동시: Applied 1·Conflict 7), `sameCommandRaceCommitsOnce`(20회 × 같은 명령 8개: Applied 1·AlreadyApplied 7), `twoCommandPathsInterleaveWithoutBreakingInvariants`(두 명령 경로 × 120단계 동시, 매 단계 불변식, revision = 적용 수, history 행 = 저장 history) | API 26/37 |
| DB-13 | SchemaRetentionTest › `sameSchemaUpdateKeepsEverything`(학습·세션·미확인 답·선호 세 값이 재오픈 뒤 그대로) | API 26/37 |
| DB-14 | SchemaRetentionTest › `unverifiableSchemaIsReportedAndKept`(Room 무결성 해시 불일치 → 학습 UNSUPPORTED_SCHEMA, 선호 Unavailable, 파일의 행 유지); 기존 AtomicCommitTest › `newerSchemaFileIsReportedAndKept` | API 26/37 |
| DB-12 | CorruptDatabaseTest › `corruptOpenPreservesOriginalFile`(헤더 페이지는 두고 테이블 페이지만 손상 → 읽기 CORRUPTED, 쓰기·replaceUnreadable 모두 실패, 선호 Unavailable, 파일 존재·SHA-256 그대로) | API 26/37 |
| QLT-05 | GeneratedCommandSequenceTest › `generatedSeedsKeepInvariants`(45,000단계), `keptFailingSeedsStayFixed` | JVM |
| UI-05/06 회귀 | `tools/verify-process-death.ps1` | API 26/37 |

과거 schema가 아직 없으므로(v1이 첫 배포) migration 경로 테스트는 추가하지 않았고, 계획대로 가짜 v2를 만들지 않았다. v1 export는 기존 JVM `SchemaExportTest`가 검사한다.

## TDD 증거

로그는 git에서 제외되는 저장소 루트 `artifacts/phase-14/`에 있다.

| 단계 | 명령 | 결과 |
| --- | --- | --- |
| RED JVM | `:app:testDebugUnitTest --tests '*StaleCommandTest*'` | 5개 중 2개 실패(`red-stale.log`): 오래된 Undo·정정이 퀴즈 기록을 지웠다. Reset 뒤 Retry 2개와 자기 확인 뒤 Undo는 기존 코드에서도 통과 |
| RED 기기 | 새 저장 테스트 4종을 기존 코드로 API 37 실행 | **9개 모두 통과**(`red-storage-api37.log`). 저장 계층에서 재현된 결함은 없다. 이 테스트들은 회귀 방지로 남는다 |
| 생성 테스트 검증 | 수정(`isStale`)을 잠시 끄고 실행 | seed 1, 28단계에서 "revision 8의 snapshot이 revision 9를 덮어씀"으로 실패(`generated-without-fix.log`) → 수정을 되돌리고 seed 1을 `failing-seeds.json`에 기록 |
| GREEN | 아래 | |

**최종 GREEN.** `android/`에서 실행했다. 에뮬레이터는 한 번에 하나씩 띄웠다.

```text
./gradlew :domain:check :data:check :app:check :app:assembleDebug → BUILD SUCCESSFUL (green-check.log)
ANDROID_SERIAL=emulator-5556 … :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest → data 31/31, app 59/59 (green-api37.log)
ANDROID_SERIAL=emulator-5554 … 같은 명령 → data 31/31, app 58/59 (green-api26.log, LaunchTest) → 테스트 수정 뒤 app 59/59 (green-api26-app-rerun.log)
API 26 콜드 부팅(-no-snapshot-load) 직후 LaunchTest 단독 → 2/2 (launch-coldboot-api26.log)
.\tools\verify-process-death.ps1 → API 37 3/3, API 26 3/3
```

| 결과 | 테스트 수 · 실패 |
| --- | --- |
| JVM 합계 | 260 · 0 (domain 110 / data 31 / app 119) |
| data instrumented | API 26 31 · 0, API 37 31 · 0 (저장 테스트 9 추가) |
| app instrumented | API 26 59 · 0, API 37 59 · 0 |
| process death | API 26 3/3, API 37 3/3 |

LaunchTest 실패는 콜드 부팅 직후에만 가끔 나왔다. 수정 뒤 콜드 부팅 한 번에서 통과했지만, 간헐적인 문제라 한 번의 통과가 완전한 증명은 아니다.

## 기기·버전

`SignSwipe_API26`(Android 8.0.0, emulator-5554), `SignSwipe_API37`(Android 17, emulator-5556). 새 의존은 없다.

## 결정·계획과의 차이

1. **수정 범위**: 계획대로 "재현된 결함 파일만" 고쳤다. 저장 계층은 재현이 없어 손대지 않았고, 수정은 `UndoToken`·`UndoEffect.Issue.token`·`ExecuteLearningCommand`·`LearningCoordinator`에 한정했다.
2. **FaultPoint 위치**: 제품 코드에 훅을 넣지 않고 androidTest에서 DAO·저장소를 감쌌다. 같은 세 지점을 재현하면서 제품에는 조작 경로가 없다.
3. **생성 테스트의 모듈**: domain은 JSON 파서를 쓰지 않으므로 `failing-seeds.json`에서 `"seed"` 숫자만 정규식으로 읽는다. 파일이 바뀌면 다시 돌도록 domain test 입력에 등록했다.
4. **AlreadyApplied와 토큰**: Reset 뒤 옛 분류의 Retry가 AlreadyApplied면 Coordinator가 토큰을 다시 발급할 수 있다. 그 토큰은 현재 revision으로 발급되지만 세션 구조가 맞지 않아 reducer가 거절한다(`resetThenLostResponseRetryNeverResurrects`). 더 엄격한 처리(AlreadyApplied에서 토큰 미발급)는 동작 차이가 없어 하지 않았다.

## 잔여 이슈·다음 Phase 인계

| 항목 | 소유·조건 |
| --- | --- |
| 실제 과거 schema가 생기면 그 버전에서의 migration 경로 테스트 | 첫 배포 이후 |
| HTML 동등성·320/430dp·큰 글자·TalkBack 1차 | P15 |
| LaunchTest 콜드 부팅 재발 여부 관찰 | P15 안정성 점검 |
