# AI 스캔 횟수·데모 광고·현장 미션 출제·중국어 구현 계획 — Phase 21

> 체크박스 순서대로 작업한다. 2026-10-28 21A~H 기술 구현·배포·자동 검증 완료. 사람 감수·실기기·관찰은 별도 미완료. 결과는 `android/docs/phase-reports/phase-21.md`(신규)에 Phase 16 보고서 형식으로 기록한다. 커밋·푸시·배포는 사용자 요청 시에만 한다.

**Goal:** 가게 해석과 현장 미션이 공유하는 AI 스캔 횟수(일일 무료 3 + 데모 광고 보상)를 서버 기준으로 실제 동작시키고, 현장 미션을 셔플 덱 출제로 바꾸고, 중국어 간체·번체를 추가한다.

**Spec:** [AI 스캔·미션 설계](../specs/2026-10-28-ai-scan-credits-and-missions-design.md), [PRD·SRS 17절](../../../PRD_SRS.md#17-ai-스캔-이용-정책과-현장-미션-출제-phase-21).

## Global Constraints

- FR-43~51, CR-01~10, AC-48~54를 아래 작업과 테스트에 매핑한다. 보고서에 요구 ID↔테스트 표를 둔다.
- **TDD:** RED(실패 확인) → 구현 → GREEN. 로그는 git 제외 `artifacts/phase-21/<단계>/`. 처음부터 통과한 테스트는 "RED 없음, 회귀 방지"로 적는다.
- **단계마다 회귀:** 서버 단계는 `npm test`·타입 검사 전체, 앱 단계는 JVM 전체 + 관련 계측. 21H에서 전체 계측을 돈다.
- 설계에 없는 정책(가격, 멤버십 제공량, 광고 상한, 새 한도 숫자)을 만들지 않는다. 대규모 리팩터링을 하지 않는다. 기존 경로·파일 구조 안에서 바꾼다.
- 현장 미션 판정 모델·기준문·임계값 0.70·평가 결과는 바꾸지 않는다(D-3). 가게 해석 지시문·스키마·검증·taxonomy도 바꾸지 않는다.
- 비밀값(루트 `.env`, `server/.dev.vars`, `server/*.secret`, 토큰)을 출력·커밋·로그에 남기지 않는다. `configure-secrets`를 불필요하게 다시 실행하지 않는다.
- 배포는 사용자 확인 뒤에만 한다. 기존 Flappy Bird Worker는 건드리지 않는다.
- 일본어·중국어 신규 문구는 draft다. 사람 감수·실기기 확인을 완료로 적지 않는다.
- 줄 끝은 기존 파일을 따른다(대부분 CRLF). 에뮬레이터는 한 번에 하나만 띄운다.

## 21A — 서버 크레딧 장부와 KST 날짜

**Files:** `server/src/quota.ts`(같은 `MissionQuota` 클래스에 크레딧 테이블·메서드 추가, `credits-v1` 인스턴스로 사용), 신규 `server/src/kst.ts`, `server/test/credits.test.ts`, `server/test/quota.test.ts`.

**Interfaces:**
```ts
kstDay(nowMs: number): number                    // floor((now + 9h) / 24h)
nextKstMidnight(nowMs: number): number
// MissionQuota (credits-v1 인스턴스)
balance(owner, now?): { dailyFreeRemaining, dailyFreeLimit: 3, reward: { ad, demo }, resetsAt }
hold({ owner, route, request, holder, now?, demoEnabled }):
  { kind: "held", source, day } | { kind: "heldByOther" } | { kind: "alreadyCommitted" } | { kind: "exhausted", balance }
commit({ owner, route, request, holder }): { state }   // held+holder일 때만 → committed
release({ owner, route, request, holder }): { state }  // held+holder일 때만 → released, 예약 날짜 기준 되돌림
grantReward(owner, kind: "ad" | "demo", grantId): { granted: boolean }
// 기존 reserve의 daily 집계 날짜를 kstDay로
```

- [x] RED (`credits.test.ts`)
  - 하루 3회 예약·확정 뒤 `exhausted`
  - 무료가 남았으면 보상보다 먼저 사용
  - 무료 0 → `ad` → `demo`(데모 환경일 때만) 순서
  - 운영 모드에서는 `demo` 보상을 무시
  - KST 자정에 무료만 3, 보상 유지
  - 무료 예약에 `day` 기록
  - 전날 예약을 다음 날 release하면 전날 `used`만 −1, 오늘은 영향 없음
  - commit/release는 `held`+같은 holder일 때 한 번만, 다른 holder는 변화 없음
  - 2분 지나면 `expired`, 예약 날짜 기준으로 되돌림
  - 만료 뒤 commit은 거절(차감 없음)
  - released/expired 행에 다시 hold하면 새 holder·새 날짜로 held
  - 동시 예약 연속 호출에서 음수 없음
  - 8일 지난 일별 행 정리
- [x] RED (`quota.test.ts` 보강): 일일 안전 한도 버킷이 UTC가 아니라 KST 날짜로 바뀜(KST 00:00 경계 테스트).
- [x] 구현: `kst.ts`, 크레딧 테이블(`credit_daily`, `credit_reward`, `credit_holds`, `ad_grants`), 위 메서드, 알람 정리 확장.
- [x] GREEN: `npm test`, `npx tsc --noEmit`(기존 서버 테스트 전체 포함).
- [ ] 커밋 문구: `feat: AI 스캔 크레딧 장부와 KST 일일 기준`

## 21B — 사용자 식별과 해석·미션 경로 연결

**Files:** `server/src/index.ts`, `server/src/contract.ts`(설치 ID 헤더 검사), `server/src/errors.ts`(`CREDITS_EXHAUSTED` 402, `INSTALLATION_REQUIRED` 400), `server/tools/issue-demo-token.ts`(`sub` 필수), `server/test/worker.test.ts`, `server/test/interpret-worker.test.ts`, `server/test/credits-worker.test.ts`(신규), `server/README.md`.

- [x] RED
  - 설치 ID 헤더 없음 400. owner = `sub`+설치 ID 해시, 다른 설치는 다른 잔액, 안전 한도는 `sub` 공유
  - **lookup이 먼저:** 성공한 요청 ID를 잔액 0에서 재전송해도 저장된 결과 반환, 크레딧·`daily` 집계 불변
  - 잔액 0 → 402(잔액 포함), attempt 행 없음 → 보상 적립 후 같은 요청 ID로 성공
  - 해석: IDENTIFIED 차감 / UNSUPPORTED·INSUFFICIENT·업스트림 오류·타임아웃 미차감
  - 미션: MATCH·NO_MATCH 차감 / INSUFFICIENT(NOT_ENOUGH_EVIDENCE·LOW_CONFIDENCE)·오류 미차감
  - 해석 2회 뒤 미션 남은 무료 1(공유)
  - 같은 요청 ID 동시 2건: 한쪽만 실행, 다른 쪽 409 IN_PROGRESS, 예약 유지
  - reserve가 `limited`면 예약 복구 후 429
  - 만료 뒤 늦은 성공은 차감 없이 receipt 저장
  - `GET /v1/credits` 응답 형식
  - 발급 도구가 `sub` 없이 실행되면 실패
- [x] 구현: 설계 4.1 흐름(lookup → hold → reserve → 호출 → billable → commit/release → complete), `billable(route, body)`, `GET /v1/credits`, 기존 `reserve`에 읽기 전용 `lookup` 추가.
- [x] GREEN: 서버 전체 테스트·타입 검사.
- [ ] 커밋 문구: `feat: 해석·미션 경로에 AI 스캔 차감과 설치별 식별 연결`

## 21C — 데모 광고 보상

**Files:** `server/src/index.ts`(경로), `server/src/ads.ts`(신규: 완료 판정 — 지급 함수와 분리), `server/wrangler.jsonc`(`ADS_MODE` 변수, 현재 Worker는 `demo`), `server/test/ads.test.ts`.

- [x] RED
  - `ADS_MODE`가 `demo`가 아니면 `ads/start`·`ads/complete` 404
  - start → 5초 전 complete 거절 → 5초 뒤 complete면 `demo` 보상 +1
  - 같은 grant 재완료는 첫 결과 반환·추가 지급 없음
  - 다른 owner의 grant 거절
  - start만 반복하면 보상 0, 미완료 grant 정리
  - 운영 모드 잔액에 `demo` 미포함
- [x] 구현: `ads/start`(grantId·`minWatchSeconds: 5`·`demo: true`), `ads/complete` → `grantReward(owner, "demo", grantId)`. 응답과 잔액에 `adsMode`.
- [x] GREEN: 서버 전체 테스트·타입 검사.
- [ ] 커밋 문구: `feat: 데모 환경 전용 광고 보상 경로`

## 21D — 미션 데이터 확장과 계약 테스트

**Files:** `server/src/missions.ts`(`{ criterion, targetCategoryId, group? }`, 판정 문장은 그대로), `server/src/judge.ts`(criterion 읽는 부분만), `android/data/src/main/assets/missions/catalog.json`(`targetCategoryId`, `group` 추가), `MissionCatalogAdapter`, 도메인 `FieldMission`, 계약 테스트(서버 `test/missions-contract.test.ts`, 앱 `MissionCatalogContractTest`).

- [x] RED
  - 서버·앱 미션 ID·`missions-v1` 일치
  - `targetCategoryId`가 `taxonomy.json` 업종에 존재
  - 모든 언어 팩에 모든 미션 ID 존재
  - 판정 프롬프트 문자열이 변경 전과 같음(D-3 회귀 방지)
- [x] 구현: 기존 5개 매핑(cafe→CAFE, bakery→BAKERY, bbq→RESTAURANT, pharmacy→PHARMACY, hanbok-rental→HANBOK_RENTAL).
- [x] GREEN: 서버 전체 + JVM 전체. 17D 평가 runner의 단위 테스트가 그대로 통과하는지 확인(실제 과금 재평가는 하지 않음).
- [ ] 커밋 문구: `feat: 미션 데이터에 정답 업종 ID와 앱·서버 계약 테스트 추가`

## 21E — Android 미션 셔플 덱

**Files:** domain `MissionDeck`, `MissionDeckPolicy`, `MissionDeckStore` 포트. data `MissionDeckEntity`/DAO, `SignSwipeDatabase` v4 + `MIGRATION_3_4` + `schemas/.../4.json`, `RoomMissionDeckStore`. app `MissionViewModel`·`MissionScreen`(현재 미션 카드 + 다른 미션 뽑기 + 직접 고르기), `MissionPrivacyPort`(초기화 때 덱 삭제), en/ja 문구.

- [x] RED
  - `MissionDeckPolicyTest`(JVM, 주입 Random): 한 바퀴 동안 중복 없음, 덱 경계 연속 중복 없음, 직접 고르기 후 뽑기에서 같은 미션 건너뜀, 카탈로그 추가·삭제·현재 미션 삭제
  - `MissionViewModelTest`: 뽑기·고르기는 서버 호출 0, 재생성·새 ViewModel에서 같은 미션
  - 계측: `MissionDeckStoreTest`(재시작 후 복원), v3→v4 마이그레이션(기존 학습·가게 기록 유지), `SchemaExportTest`에 4.json, 초기화 후 덱 삭제
- [x] 구현.
- [x] GREEN: JVM 전체, API 26 data 전체 + 미션 계측.
- [ ] 커밋 문구: `feat: 현장 미션 셔플 덱 출제와 다시 뽑기·직접 고르기`

## 21F — Android AI 스캔 횟수 UI와 데모 광고

**Files:** domain `CreditBalance`, `CreditsPort`, `AdRewardPort`, `MissionError.CREDITS_EXHAUSTED`. data `HttpCreditsAdapter`, `DemoAdRewardAdapter`, `InstallationIdStore`(앱 전용 저장, 초기화로 지우지 않음), 기존 HTTP 어댑터에 `X-Installation-Id`·402 매핑. app 잔액 칩·상세 시트(해석기·미션 상단 바), 소진 안내 시트, 데모 광고 화면(5초·데모 표시), "+1" 결과, 미차감 안내, en/ja 문구.

- [x] RED
  - 어댑터: 402 → `CREDITS_EXHAUSTED`+잔액, 헤더 포함
  - `InterpretViewModelTest`·`MissionViewModelTest`: 잔액 0이면 전송 0회·소진 안내 / 광고 완료 → 잔액 갱신 → 같은 요청 ID 재전송 / 중도 종료 보상 없음 / INSUFFICIENT·UNSUPPORTED·오류 뒤 "차감되지 않음" 표시 / `adsMode != demo`면 광고 버튼 없음
  - 홈·퀴즈·단어장은 잔액과 무관(AC-54)
  - 계측: 소진 → 데모 광고 → 분석 재개 흐름(가짜 서버 포트)
- [x] 구현.
- [x] GREEN: JVM 전체, API 26 해석·미션·홈 계측.
- [ ] 커밋 문구: `feat: AI 스캔 잔여 표시·소진 안내·데모 광고 화면`

## 21G — 중국어 간체·번체

**Files:** `LanguageSelectionPolicy`(zh 매핑), `locales_config.xml`, `res/values-b+zh+Hans/strings.xml`, `res/values-b+zh+Hant/strings.xml`, `assets/{explanations,quiz,missions,interpret}/zh-CN|zh-TW.json`, `catalog/languages.json`, 어댑터의 `startsWith("ja")` 3곳 공통화, `DateTimeFormatter`, 설정 언어 칩, `LocaleRecreationTest`, `tools/verify-package.ps1`, `EditorialReleaseTest`·`localization-review.csv`(draft 행).

- [x] RED
  - `LanguageSelectionPolicyTest`: zh/zh-CN/zh-SG/zh-Hans → zh-CN, zh-TW/zh-HK/zh-MO/zh-Hant → zh-TW, 미지원 → en
  - 자산 계약(모든 키·ID 존재)과 손상 항목 영어 fallback
  - 감수 목록에 zh 파일 포함(release gate 유지)
  - 설치본 검사가 4개 언어 확인
- [x] 구현: 번역은 AI 초안(draft). 번체는 대만 표현, 직역 금지 원칙(AGENTS.md "Phase 17 독립 감수" 절) 준수.
- [x] GREEN: JVM 전체, API 26 언어 전환 계측, 패키지 검사.
- [ ] 커밋 문구: `feat: 중국어 간체·번체 화면과 콘텐츠 초안`

## 21H — 배포·통합·보고

- [x] 사용자 확인 후 Worker 배포(`ADS_MODE=demo`). `/health`, 무인증 401, 설치 ID 없음 400.
- [x] 시험자별 토큰 발급 절차를 `server/README.md`에 정리한다(값은 문서에 남기지 않음).
- [x] 실제 API로 몇 건만 확인: 해석 정상 차감·판정 불가 미차감, 미션 차감, 소진 → 데모 광고 → 재전송, `GET /v1/credits`.
- [x] 회귀: 서버 전체, JVM 전체, API 26 data·app 전체, 패키지 검사, 실제 앱 캡처(en/ja/zh-CN/zh-TW).
- [x] `phase-21.md` 보고서, 이 계획서 체크박스, `android/README.md`, `AGENTS.md` 갱신. 남은 일(중국어·일본어 사람 감수, 실기기, 실제 광고 SDK·결제 미구현)을 미완료로 기록.
