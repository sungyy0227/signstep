# Phase 3 — 실제 저장과 원자적 명령

기준일: 2026-10-21. 범위는 [구현 계획](../../../docs/superpowers/plans/2026-10-20-android-implementation-plan.md)의 **Phase 3만**이다. 화면·시각 디자인은 바꾸지 않았다. 사용자가 Phase 4 전에 HTML에서 디자인·레이아웃을 정하기로 해서 Phase 4는 시작하지 않았다. 브랜치는 `codex/android-phase-1`을 이어서 사용했다.

## 구현 결과

| 영역 | 내용 |
| --- | --- |
| Room schema v1 `data/storage` | `learning_state`(singletonId=1, revision, schemaVersion, payloadJson), `app_preferences`(onboardingComplete, selectedVoiceId, preferencesRevision), `command_receipts`(commandId PK, requestDigest, committedRevision). `data/schemas/.../1.json`으로 export해 git에 보관. 언어별 열 없음 |
| `RoomLearningStore` | 한 Room 트랜잭션에서 현재 상태 읽기 → receipt 조회 → revision 확인 → 불변식 검사 → 상태와 revision+1 → receipt → 최근 200개 정리. 같은 ID·같은 digest는 AlreadyApplied(**최신 상태**), 다른 digest는 Failed(COMMAND_ID_REUSED), 오래된 revision은 Conflict. 행이 없을 때만 최초 설치(revision 0)로 읽고, 해독할 수 없는 행은 Unavailable로 보고하며 그 위에 쓰지 않음. `observe()`는 Room이 커밋된 트랜잭션 뒤에만 다시 조회하므로 저장에 성공한 상태만 발행 |
| `LearningStateCodec` | payload JSON v1. 키를 정렬하는 canonical 인코딩, SHA-256 digest(명령·기대 revision·session/card·고정 시각·다음 payload 전체). 파싱 불가/필수 필드 누락/모순은 CORRUPTED, 다른 payload 버전은 UNSUPPORTED_SCHEMA. JSON은 data에만 있음 |
| `NonDestructiveCorruptionGuard` | Room에 넘기는 open-helper factory. SQLite 기본 손상 callback의 파일 삭제를 막고 data-loss recovery를 끔. 손상 파일은 그대로 두고 store가 CORRUPTED를 반환 |
| 마이그레이션 | `fallbackToDestructiveMigration`을 쓰지 않음. 더 높은 버전 파일·경로 없는 버전은 UNSUPPORTED_SCHEMA를 반환하고 파일·행을 보존 |
| `RoomPreferencesStore` | 기본값(안내 미완료·typecast), 각 쓰기는 자기 열만 갱신, 알 수 없는 저장 voice는 typecast로 읽음. 학습 초기화와 무관 |
| `ExecuteLearningCommand` (domain) | `execute(command)`, `startSession(request, replaceActive)`, `retry(envelope)`. 명령을 Mutex로 직렬화. 유효한 명령마다 commandId·기대 revision·처리 시각·새 sessionId를 한 번 고정해 `CommandEnvelope`로 만들고, Retry는 같은 envelope를 그대로 commit. Conflict를 자동으로 다시 적용하지 않음 |
| `LearningCoordinator` (app/ui/navigation) | 프로세스 메모리의 UndoToken과 실패 envelope 소유. 분류는 token 교체, 답 확인은 유지, Undo/새 세션/skip/초기화/Conflict/INVALID_UNDO는 만료. `retryFailed()`는 같은 envelope 재전송, `cancelFailure()`는 실패 명령을 완료로 바꾸지 않고 버림. DB/SavedState에 저장하지 않음 |
| `UuidGenerator`, `AndroidAssetSource` | 실제 UUID v4 ID, APK assets 접근(없는 경로는 null) |
| Hilt `LearningModule` | 실제 Room DB(파일 `sign-swipe.db`)·두 store·번들 카탈로그·UUID·명령 실행기·Coordinator를 Singleton으로 조립. 코어에는 어노테이션 없이 생성자로 주입 |

## 요구 ID와 테스트

| 요구 | 테스트 | 실행 위치 |
| --- | --- | --- |
| DB-01, DB-02 | AtomicCommitTest › `writeFailureRollsBackEveryField`: 상태 쓰기 **후** receipt 실패, 상태 쓰기 전 실패를 DAO에 주입. 기록·결과·커서·pending·revision·receipt 수 모두 불변, 이후 같은 변경이 정확히 한 번 적용 | Room, API 26/37 |
| DB-01, DB-03 | ExecuteLearningCommandTest › `commitFailureKeepsEveryFieldAndRetryUsesTheFrozenEnvelope` (시계를 1분 옮겨도 Retry는 처음 시각·ID 사용) | JVM |
| DB-04 | 계약 › `duplicateCommandCommitsOnce` (같은 변경 8개 동시 제출 → Applied 1, AlreadyApplied 7); ExecuteLearningCommandTest › `doubleTapClassifiesOnce` | 계약은 fake/Room 모두 |
| DB-05, DB-08 | 계약 › `lostResponseRetryReturnsLatestState` (응답을 잃은 명령의 Retry가 자기 snapshot이 아닌 최신 rev 2 반환); ExecuteLearningCommandTest › `lostResponseRetryReturnsLatestState` | fake/Room, JVM |
| DB-06 | 계약 › `sameIdDifferentDigestRejected` (시각만 다른 경우, payload만 다른 경우 모두 거절) | fake/Room |
| DB-07 | 계약 › `sameExpectedRevisionAppliesOnlyOne` (서로 다른 두 명령 동시 → 하나 Applied, 다른 하나 그 상태로 Conflict) | fake/Room(실제 스레드) |
| DB-09 | 계약 › `prunedReceiptRetryIsBlockedByRevision` (201회 commit, 가장 오래된 receipt 정리 후 Retry는 Conflict, 남은 경계 200개는 AlreadyApplied) | fake/Room |
| DB-10 | 계약 › `undoAndResetKeepIncreasingRevision` (1→2→Undo 3→Reset 4) | fake/Room |
| QLT-03 | `LearningStoreContract`(domain testFixtures) 9개 = `InMemoryLearningStoreContractTest`(JVM) + `LearningStoreContractTest`(Room). 기대 결과 동일 | 둘 다 |
| 손상 파일 보호 | AtomicCommitTest › `corruptOpenDoesNotDeleteFile` (SQLite가 아닌 내용으로 덮은 파일: read/commit 모두 CORRUPTED, 파일 존재·SHA-256 동일) | Room, API 26/37 |
| destructive migration 금지 | AtomicCommitTest › `newerSchemaFileIsReportedAndKept` (user_version 2 → UNSUPPORTED_SCHEMA, 행 보존) | Room, API 26/37 |
| 영속성 | AtomicCommitTest › `committedStateSurvivesReopen` | Room, API 26/37 |
| codec·digest | LearningStateCodecTest 4개 (모든 origin 왕복, map 순서 무관 canonical, 입력 13종마다 digest 변경, 손상/버전/모순은 읽기 오류) | JVM |
| schema v1 export | SchemaExportTest (`1.json`만 존재, 3개 테이블·열, locale/meaning 열 없음) | JVM |
| 선호 (P12 선행분) | PreferencesStoreTest 3개 (기본값, 열 분리, Reset과 무관, AUD-01 알 수 없는 ID→typecast) | Room, API 26/37 |
| Undo·실패 수명 | LearningCoordinatorTest 5개 (token 발급/유지/만료, 같은 envelope Retry, Cancel이 답 확인을 만들지 않음, UND-12 stale Undo → token 만료) | JVM |
| wiring smoke | StorageWiringTest › `productionGraphUsesRoomAndBundledAssets` (실제 RoomLearningStore/RoomPreferencesStore/BundledCatalogAdapter/UuidGenerator 주입, Coordinator 단일 인스턴스, **기기 APK assets에서 카드 20개 읽기**) | app, API 26/37 |

## TDD 증거

로그는 git에서 제외되는 저장소 루트 `artifacts/phase-3/`에 있다. 각 단계는 동작 없는 계약 stub(store는 항상 빈 Loaded/Failed(IO), codec은 빈 문자열, 실행기는 Unavailable(IO), UUID는 빈 문자열, guard는 기본 factory 그대로 전달)으로 실행했다.

| 단계 | 명령 | 결과 |
| --- | --- | --- |
| RED JVM | `.\gradlew.bat :domain:test :data:testDebugUnitTest :app:testDebugUnitTest --continue` | ExecuteLearningCommandTest 8/8 실패(`expected Applied, got Unavailable(reason=IO)`), LearningStateCodecTest 4/4 실패(`expected:<Failed(UNSUPPORTED_SCHEMA)> but was:<Failed(CORRUPTED)>`, `records are sorted by card id` 등), UuidGeneratorTest 1/1 실패(`expected:<1000> but was:<1>`) — `red-jvm.log`, `red-jvm-messages.txt` |
| 준비 실패(RED 아님) | 같은 실행 | app 컴파일 오류 `Cannot access 'RoomDatabase'`: bootstrap이 DB 타입을 보므로 data의 room-runtime을 `api`로 변경. 이어서 Windows 파일 잠금(`classes.jar` 사용 중)으로 `gradlew --stop` 후 재실행 |
| RED 기기 | `.\gradlew.bat :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest --continue` | API 26·37 각각 data 14/16 실패(예: `expected:<Failed(COMMAND_ID_REUSED)> but was:<Failed(IO)>`, `duplicateCommandCommitsOnce expected:<1> but was:<0>`), app 1/5 실패(StorageWiringTest: 기기 카탈로그 Unavailable) — `red-device.log`, `red-device-messages.txt` |
| RED Coordinator | 실행기 구현 후 `:app:testDebugUnitTest --tests "...LearningCoordinatorTest"` | 4/5 실패(token null, retryFailed null, `failedEnvelope` 미보관) — `red-coordinator-messages.txt` |
| RED guard | store 구현 후, guard만 stub인 상태로 기기 실행 | API 26·37 모두 `corruptOpenDoesNotDeleteFile` 실패: `expected:<Unavailable(CORRUPTED)> but was:<Loaded(revision=0, 빈 상태)>`. SQLite가 손상 파일을 지우고 Room이 빈 DB를 새로 만들어 **최초 설치처럼 보인 것**. 나머지 15/16·app 5/5는 통과 — `red-guard-device-messages.txt` |
| GREEN guard | `:data:connectedDebugAndroidTest` | API 26·37 각 16/16 |

stub 상태에서도 통과한 테스트: fake 계약 9개(fake는 Phase 2에 이미 계약대로 구현), `SchemaExportTest`(Room 선언만으로 export됨), `firstInstallReadsEmptyAtRevisionZero`·`unknownStoredVoiceStartsWithTheDefault`(stub의 기본값이 우연히 일치). `newerSchemaFileIsReportedAndKept`의 첫 실패는 stub이 파일을 만들지 않아 생긴 준비 오류(`SQLiteCantOpenDatabaseException`)라 의미 있는 RED로 세지 않았다. 이 보호는 Room 기본 동작(destructive fallback 미설정)에 기대며, 테스트는 그 설정이 바뀌지 않게 막는 회귀 장치다.

**GREEN (최종).** `android/`에서:

```text
.\gradlew.bat :domain:check :data:check :app:check :app:assembleDebug   → BUILD SUCCESSFUL, exit 0 (green-check.log)
.\gradlew.bat :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest → BUILD SUCCESSFUL, exit 0 (green-device.log)
node --test tests/*.test.cjs                → 43/43 (저장소 루트)
node --test android/tools/learning-golden.test.cjs → 19/19
```

| 결과 | 테스트 수 · 실패 |
| --- | --- |
| domain JVM | 44 · 0 (ExecuteLearningCommand 8, 계약 9, Reducer 13, Selection 9, Resume 3, fake 2) |
| data JVM | 17 · 0 (Catalog 7, golden 3, Codec 4, Schema 1, UUID 1, Clock 1) |
| app JVM | 11 · 0 (DependencyRule 6, Coordinator 5) |
| data instrumented | API 26 16 · 0, API 37 16 · 0 (계약 9, Atomic 4, Preferences 3) |
| app instrumented | API 26 5 · 0, API 37 5 · 0 (Phase 1의 4개 + StorageWiringTest) |

- domain runtime 의존은 그대로 `kotlin-stdlib`, `kotlinx-coroutines-core-jvm`, `annotations`뿐(Room/JSON 없음, `domainDoesNotDependOnAndroid` 통과). UI 경계 검사도 통과(Coordinator는 domain 타입만 사용).
- Lint 오류 0. data 경고 0. app 경고 19 = Phase 2의 18 + Room 플러그인 새 버전(2.8.5) 알림 1. 숨기지 않음.
- `index.html` SHA-256 `1535c506…bec3` 변경 없음. 화면 코드·리소스는 수정하지 않았다.

## 기기·버전

| 항목 | 값 |
| --- | --- |
| 기기 | Windows WHPX 에뮬레이터, Phase 1과 같은 AVD: `SignSwipe_API26`(Android 8.0.0, emulator-5554), `SignSwipe_API37`(Android 17, emulator-5556). 헤드리스로 부팅해 실행 |
| locale | en-US |
| 추가 의존 | Room 2.8.4(runtime·compiler via KSP 2.3.9·`androidx.room` Gradle plugin으로 schema export), androidx.sqlite 2.6.2(전이). androidTest: AndroidX Test runner 1.7.0, ext.junit 1.3.0 |
| 그 외 | Phase 1/2 표와 동일(Gradle 9.5.0, AGP 9.3.2, Kotlin 2.2.10, JDK 17.0.12) |

API 32/33 장치는 이번에도 실행하지 않았다(계획의 Phase 3 GREEN은 U+I이며 Phase 1에서 API 26/현재 target을 기준 기기로 정했다).

## 결정·계획과의 차이

1. **추가 파일**: `D/application` 외에 테스트 대역 `F/{LearningStoreContract,FixtureCatalog}.kt`, `RI/storage/{PreferencesStoreTest,TestDatabases}.kt`, `AI/bootstrap/StorageWiringTest.kt`, `RT/storage/SchemaExportTest.kt`, `RT/time/UuidGeneratorTest.kt`, `DT/application/ExecuteLearningCommandTest.kt`, `AT/navigation/LearningCoordinatorTest.kt`, `R/catalog/AndroidAssetSource.kt`. 계획의 파일 목록만으로는 같은 계약을 fake/실제 양쪽에 돌리고 wiring을 검증할 수 없어서다.
2. **`ExecuteLearningCommand.startSession(request, replaceActive)`** 추가와 `CommandResult.CatalogUnavailable`. 설계서대로 Catalog를 주입받아 한 시각에 선정하고 그 ID를 envelope에 고정한다. Phase 4의 `HomeViewModel.start`가 이를 쓴다.
3. **카탈로그 Hilt 조립을 Phase 3에서 완료.** 실행기가 Catalog를 필요로 해서 Phase 2 잔여 이슈(기기 AssetManager 미검증)를 여기서 닫았다. 기기에서 20카드를 읽는다.
4. **fault injection은 테스트의 DAO 래퍼**로 한다. production 코드에 장애 주입 hook이 없다. Phase 14의 FaultPoint(AfterCommitBeforeResponse 등)는 그때 추가한다. 응답 소실은 "commit 결과를 버리는" 방식으로 계약에서 재현한다.
5. **data가 room-runtime을 `api`로 노출**한다. bootstrap이 `SignSwipeDatabase`를 조립하기 때문이다. UI의 Room import 금지는 기존 아키텍처 검사가 계속 막는다.
6. **Room 예외 분류**: 손상(`SQLiteDatabaseCorruptException`이 원인 사슬에 있음)→CORRUPTED, 기타 SQLite→IO, Room의 migration/무결성 거부(`IllegalStateException` 메시지)→UNSUPPORTED_SCHEMA. 그 밖의 예외와 취소는 삼키지 않는다. 메시지 문자열 의존은 라이브러리 갱신 시 `newerSchemaFileIsReportedAndKept`가 감지한다.

## 잔여 이슈·다음 Phase 인계

| 항목 | 소유·조건 |
| --- | --- |
| commit 도중/직후 취소 시 결과 재조회(DB-15), commit 후 응답 전 장애 지점, 실제 DB 장시간 경쟁·수천 단계 seed | P14. 현재 실행기는 취소를 삼키지 않고 전파만 함 |
| 손상 시 Try again/Reset 대화상자와 제한 홈(DG-04) | P10. store는 이미 CORRUPTED/UNSUPPORTED_SCHEMA를 반환 |
| 선호 쓰기 직렬화·old Retry 방지(PreferencesCoordinator) | P12. 현재는 열 분리 쓰기만 |
| 화면에서 Coordinator 사용(홈 시작·Continue·교체 확인) | P4. 사용자의 HTML 디자인 결정 이후 착수 |
| Room 2.8.5 등 새 버전 | 고정 버전 유지. 업그레이드는 별도 결정 |
