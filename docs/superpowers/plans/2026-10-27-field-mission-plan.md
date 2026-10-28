# 현장 미션 구현 계획 — Phase 17B·17C·17D

> 구현자는 `superpowers:executing-plans`를 사용하여 체크박스 순서대로 작업한다. 2026-10-27 Phase 17B(T1/T2) 구현·배포·서버 실호출 검증 완료. 17C는 Android 구현과 자동 검증을 진행했으며 수동 TalkBack 확인이 남았다. 17D는 2026-10-28 평가 runner와 인터넷 사진 세트 초안(77장, Codex AI 의견 반영, 사용자 라벨 검토 대기)을 준비했고 과금 평가·실기기 통합은 미수행이다([17D 보고서](../../../android/docs/phase-reports/phase-17d.md)). 17C 증거는 [보고서](../../../android/docs/phase-reports/phase-17c.md)에 기록한다. 증거는 [Phase 17B 보고서](../../../android/docs/phase-reports/phase-17b.md)에 기록했다. 커밋·푸시는 사용자 요청 시에만 한다.

**Goal:** 상황형 미션·촬영·Worker/JEV 의미 판정·보류·학습일 기록을 구현하고 Phase 18의 인수 범위에 넣는다.

**Architecture:** 기존 app/domain/data 경계에 현장 미션 포트를 추가한다. 별도 TypeScript Worker는 JEV 키·판정 정책·quota·idempotency를 소유한다. 기존 스와이프 세션과 기억 단계는 유지한다.

**Tech Stack:** Kotlin/Compose/Hilt/Room, Activity Result/FileProvider, TypeScript/Workers fetch/Wrangler, Durable Object, Vitest + Workers 테스트 도구. 구체 패키지 버전은 착수 시 공식 호환성을 확인하여 lockfile에 고정한다.

**Spec:** [현장 미션 설계](../specs/2026-10-27-field-mission-design.md), [PRD·SRS 15절](../../../PRD_SRS.md#15-현장-미션-추가-요구사항), [기존 전체 계획](2026-10-20-android-implementation-plan.md).

## Global Constraints

- Phase 17 독립 감수 대기는 유지한다. 외부 감수 대기 중 17B~17D 기술 작업만 진행할 수 있다. Phase 18은 P17 감수와 P17B~D 완료 뒤 진입한다.
- 한 블록 최대 3 man-day, 총 추가 예산 최대 9 man-day. 이는 1인 작업량 계획이며 벽시계 실행시간 약속이 아니다.
- FR-31~36, FM-01~12, AC-33~40을 아래 테스트에 매핑한다. 기존 150개 설계 테스트에 추가하는 것으로 대체하지 않는다.
- TDD: 각 작업 RED 로그 → 최소 구현 → GREEN 로그. 증거는 `artifacts/phase-17b/`, `phase-17c/`, `phase-17d/`에 저장한다.
- 촬영본·API 키·발급 토큰·원본 요청은 Git/로그에 남기지 않는다. 합성 모델 응답 fixture와 실제 과금 API 검증을 구분한다.
- 서버 배포 직전 `korean-sign-study`와 계정을 확인한다. 기존 게임 Worker/사이트는 변경하지 않는다. 자동 배포·Play 업로드 없음.

## Review Focus

- 클라이언트가 판정 기준/missionVersion을 조작하면 거절되는가: T1.
- 재시도·동시 제출·서버 중단이 중복 과금/이력으로 이어지는가: T2/T5.
- 화면 이탈·Reset 뒤 응답이 상태를 되살리는가: T4/T5.
- 신뢰도는 높지만 틀린 결과와 부족한 사진을 구별하는가: T6.
- 오프라인·접근 만료·저장 실패가 X나 학습일로 기록되는가: T3/T4/T5.

## 경로 약칭

`D=android/domain/src/main/kotlin/com/koreansignswipe/domain`, `R=android/data/src/main/kotlin/com/koreansignswipe/data`, `A=android/app/src/main/kotlin/com/koreansignswipe`. 테스트는 해당 모듈의 같은 패키지 `src/test` 또는 `src/androidTest`에 둔다. 아래 파일은 새 생성 경로이며 기존 수정 위치는 검색으로 확인한다.

## Phase 17B — Worker·API 계약 (~3 man-day)

### T1. 입력 계약과 판정 정책

**Files:** Create `server/package.json`, `server/tsconfig.json`, `server/wrangler.jsonc`, `server/src/{index,contract,missions,judge,policy}.ts`, `server/test/{contract,policy,judge}.test.ts`, `server/README.md`. Worker 이름은 `korean-sign-study`.

**Interfaces:** `parseSubmission(Request): Submission`; `evaluatePolicy(JevChoice, Policy): Verdict`; `JevJudge.evaluate(photo, mission): Promise<JevChoice>`; GET /health 및 POST /v1/missions/evaluate는 설계 v1 계약을 따른다.

- [x] RED: unknown mission, missionVersion mismatch, 위조 threshold, 손상/과대/회전 미정규화 JPEG, JEV 응답 값 누락, confidence 0.899/0.9/NaN, INSUFFICIENT+높은 confidence, JEV 402/429/timeout 테스트.
- [x] `npm --prefix server test -- --run`으로 의미 있는 실패 확인; 실행환경/의존성 오류는 RED로 세지 않는다.
- [x] 입력 allowlist·실제 이미지 규격 검증·고정 모델·선택형 프롬프트·오류 변환 구현. 모델에서 자유 텍스트 정답 설명을 요구하지 않는다.
- [x] 동일 명령과 `npm --prefix server run typecheck` GREEN. 키 없는 fixture 테스트로 기본 회귀가 실행되어야 한다.

### T2. 접근·quota·중복·실제 배포

**Files:** Create `server/src/{access,quota}.ts`, `server/test/{access,quota}.test.ts`, `server/tools/issue-demo-token.ts`; Modify T1 config/entrypoint/README.

**Interfaces:** `verifyDemoToken(token, now): Principal`; Durable Object `reserve(sub, attemptId, payloadHash)` → reserved/cached/conflict/inProgress/limited, `complete(receipt)`. receipt 보관 24시간, 일 quota UTC, upstream 동시성 3.

- [x] RED: 잘못된 서명/만료/폐기, 위조 sub, sub별·전역 한도 경계, 동시 reserve, 같은 ID 다른 사진, 같은 ID 완료 재시도, 완료 저장 전 중단, 사진/키 로그 금지 테스트.
- [x] 테스트 실패 확인 후 서명 토큰·DO 원자적 선점/한도/receipt·정리 구현. 일반 메모리 Map을 배포용 전역 quota로 사용하지 않는다.
- [x] GREEN 후 `wrangler deploy --dry-run`으로 묶음과 Secret 누출 검사. 사용 플랜의 DO 지원·비용 확인. npm scripts에 test/typecheck/dev/deploy:dry/deploy를 정의한다.
- [x] 운영자의 Wrangler 인증 확인 → 기존 .env 값을 출력 없이 Secret으로 전달 → 대상 Worker 배포. 제공자 보관 정책 확인·README에 기록. 토큰은 민감 출력 로그에 남기지 않고 운영자에게 로컬 파일로 전달한다.
- [x] 배포 /health, 무인증 거절, 실제 사진 3종, 중복 재시도 시 JEV 호출 증가 없음 확인. 로컬 fixture 성공을 실배포 성공으로 대신하지 않는다.
- [x] `android/docs/phase-reports/phase-17b.md`에 요구·증거·비용·남은 일 기록. 커밋 후보: `feat: 현장 미션 JEV 중계 Worker 구현`.

## Phase 17C — Android 촬영·결과·기록 (~3 man-day)

### T3. 코어와 HTTP 어댑터

**Files:** Create `D/model/FieldMission.kt`, `D/port/{MissionJudgePort,MissionAttemptStore,StudyActivityPort}.kt`, `R/mission/{HttpMissionJudgeAdapter,MissionCatalogAdapter}.kt`, `android/data/src/main/assets/missions/{catalog,en,ja}.json`, `android/data/src/test/kotlin/com/koreansignswipe/data/mission/HttpMissionJudgeAdapterTest.kt`. Modify `android/data/build.gradle.kts`, 앱 Hilt bootstrap, resources. 실제 시험 파일은 src/test에 둔다.

**Interfaces:** 설계 5절의 evaluate/commitOnce 계약; `StudyActivityPort.observeDays()`는 기존 studyDays와 확정 미션을 합산한다. UI locale은 렌더링 입력이며 DB 언어 필드 없음.

- [x] RED: API 성공/보류/오류/timeout DTO, 알려지지 않은 enum, old attempt 응답, 미션 팩 누락·버전 불일치 테스트.
- [x] domain/data 테스트 실패 확인 → 포트·어댑터·5미션 en/ja 초안 구현 → `:domain:check :data:check` GREEN. 상황은 정답 업종을 직접 번역해 노출하지 않으며 카페/빵 판매/대여의 허용·제외 기준을 서버와 대조한다.
- [x] 미션 문안과 신규 UI를 localization-review에 추가하고 기존 승인 기록을 보존한다. 미감수 ja는 draft이며 release gate 대상이다.

### T4. 카메라·전처리·SC-14~17

**Files:** Create `A/ui/mission/{MissionListScreen,MissionCaptureScreen,MissionResultScreen,MissionViewModel}.kt`, `R/mission/PhotoNormalizer.kt`, `android/app/src/main/res/xml/mission_file_paths.xml`, ViewModel 단위/화면 계측 테스트. Modify `A/ui/home/HomeScreen.kt`, 실제 root navigation, `android/app/src/main/AndroidManifest.xml`, en/ja strings, Hilt 조립.

**Interfaces:** missionId/attemptId/generation을 가진 MissionUiState; 정규화된 PhotoPayload. 운영자용 데모 접근 설정에는 만료 토큰 입력·삭제만 제공한다.

- [x] RED: 촬영 취소/앱 부재/URI 오류, EXIF 1~8·세로/가로·최소 크기·2MiB, 첫 전송 동의 취소, 중복 클릭, 회전·언어 변경·process death, 이탈 뒤 응답 무시, 오프라인·접근 만료·Retry-After 테스트.
- [x] 실패 확인 → 화면·카메라·전처리·임시 파일 정리·접근 토큰 보관 구현 → JVM/관련 계측 GREEN. 임시 파일을 서버 파일 저장으로 대체하지 않는다.
- [ ] SC-14~17 수동 접근성 최종 확인: 영어/일본어 200% 글자·결과 텍스트/live region·제출 disabled는 자동 검사 통과. 실제 TalkBack 음성 탐색은 미수행이며 17D 기기 확인 때 함께 수행한다.

### T5. 기록·달력·마이그레이션

**Files:** Create `R/storage/{MissionAttemptEntity,MissionAttemptDao}.kt`, `R/mission/{RoomMissionAttemptStore,StudyActivityAdapter}.kt`, 마이그레이션/중복/Reset 계측 테스트. Modify `R/storage/SignSwipeDatabase.kt`, 기존 Reset transaction, 홈·달력 집계 consumer, schema export.

- [x] RED: 같은 attempt 2번 수신 1회만 반영, MATCH/NO_MATCH만 학습일 +1, 보류/오류 0, 저장 실패 재저장 시 외부 재호출 0, 자정·시간대·기억 단계 불변·기존 Undo·Reset 경쟁 테스트.
- [x] 최신 DB 버전 확인 → 데이터 보존 migration·commitOnce·합산 집계 구현 → 기존 저장 golden/마이그레이션/달력 회귀 GREEN.
- [x] API 26 및 API 33에서 관련 계측 실행(에뮬레이터 한 번에 하나). 앱 전체 check/assembleDebug. 기존 테스트 수에 맞추기 위해 skip하거나 결과를 미리 기입하지 않는다.
- [x] `android/docs/phase-reports/phase-17c.md` 작성. 커밋 후보: `feat: 사진 촬영 현장 미션과 학습일 기록 구현`.

## Phase 17D — 판정·실기기 통합 검증 (~3 man-day)

### T6. 실제 사진 평가와 배포 앱 확인

**Files:** Create `android/docs/field-mission-validation.md`, `android/docs/phase-reports/phase-17d.md`, `server/tools/evaluate.ts`, 비민감 fixture/평가 스키마. 사진·개별 API 결과는 git 제외 artifacts에 둔다.

- [x] RED: 정책 경계·fixture 평가 집계·오류/보류를 정답으로 세지 않음·토큰 비용 환산 검사를 먼저 실패시킨다.
- [x] 평가 runner 구현 및 GREEN. 실험용 API 호출 상한을 설정하고 재실행 시 새 과금임을 명시한다.
- [x] 별도 한국 현장 사진 30장 이상·점포 단위 분리·사전 라벨 검토(사람 또는 사용자 요청 AI 비전 검토, 2026-10-28 변경) → 임계값 고정 → 새 홀드아웃 평가. 2026-10-28 인터넷 사진 77장 세트를 Codex 비전 검토로 확정(사람 승인 아님). dev로 임계값 0.70 결정 후 holdout 합격(오답 승인 0, 정상 12/15, 보류 11/11). 설계 6절의 합격선/보류율/오답 승인/지연/비용을 기록. 합격선 미달은 Phase 미완료다.
- [ ] Android 실제 기기→배포 Worker→JEV 정상 3결과·오프라인·시간초과·접근 만료·저장 실패·재시도·Reset을 검증한다. 동영상에는 키·토큰·개인정보를 노출하지 않는다.
- [x] 기존 오프라인 스와이프/퀴즈/달력 회귀(2026-10-28 JVM 309·0, API 26 data 41·0/app 79·0 skip 2). 전체 Gradle check/debug 빌드와 관련 계측 로그를 저장한다. 실제 사용자가 찍은 사진 검증과 다운로드 사진 검증을 구분한다.
- [x] 비용 한도/토큰 발급·폐기/Secret 교체/장애 시 기능 비활성/롤백 절차를 server/README에 인계한다(2026-10-28 JEV 요금·평가 비용 추가).
- [ ] 계획·Android README·AGENTS 진행 상태 갱신. P17 감수 gate와 P17B~D 완료를 모두 확인한 뒤 P18로 이동. 커밋 후보: `test: 현장 미션 판정과 실기기 통합 검증`.

## Phase 18·19 연결

P18은 기존 AC-01~32 및 신규 AC-33~40/SC-14~17/FM-01~12를 모두 인수한다. 오프라인 기준은 기존 기능 완전 동작 + 현장 미션 제출의 명시적 온라인 제한이다. 영어/일본어 시험자 각 2명 이상·전체 5명 관찰 및 신규 문안 감수 gate를 유지한다. 현장 미션은 촬영 안내 이해·재촬영 경로·판정 문구 이해를 추가 관찰한다. P19는 확인된 결함 보정과 최종 설치본·Worker 운영 인계만 수행한다.
