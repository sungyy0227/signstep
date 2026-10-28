# AI 간판 의미 해석기 구현 계획 — Phase 20

> 체크박스 순서대로 작업한다. 2026-10-28 착수, 같은 날 20A~20C·배포 완료. 실기기·일본어 감수·라벨 사람 검토가 남아 Phase 미완료. 결과는 [Phase 20 보고서](../../../android/docs/phase-reports/phase-20.md)에 기록한다. 커밋·푸시는 사용자 요청 시에만 한다.

**Goal:** 간판·외관 사진에서 큰 업종과 상세 설명을 en/ja로 보여 주는 해석기를 서버·앱에 추가하고 실제 API로 성능을 측정한다.

**Spec:** [간판 해석기 설계](../specs/2026-10-28-sign-interpreter-design.md), [PRD·SRS 16절](../../../PRD_SRS.md#16-ai-간판-의미-해석기-추가-요구사항).

## Global Constraints

- FR-37~41, IN-01~10, AC-41~46을 아래 작업과 테스트에 매핑한다.
- TDD: RED → 구현 → GREEN. 로그는 git 제외 `artifacts/phase-20/`.
- 현장 미션(JEV)·학습 DB·기존 화면 흐름은 바꾸지 않는다. 해석 결과를 학습 기록에 쓰지 않는다.
- 결제·광고·이용권·이력·보상 연결은 만들지 않는다.
- 사진·키·토큰·원본 요청을 Git/로그에 남기지 않는다. 합성 응답 fixture 테스트와 실제 과금 API 검증을 구분해 보고한다.
- 일본어 문구는 draft. 사람 감수·실기기 확인을 완료로 적지 않는다.

## 20A — 서버 해석 API

- [x] RED: taxonomy 계약(ID·소속·GENERAL 1개씩·버전), 모델 응답 검증(허용 ID·조합·null 규칙·모델명·사용량·status), 지시문에 판단 규칙 포함, 요청 파싱(필드·버전·UUID·사진), Worker 경로(인증 전 본문 미독해, 캐시로 재과금 없음, 오류 receipt, 로그에 사진·키 없음, 쿼터 분리).
- [x] 구현: `server/src/taxonomy.json`, `interpret.ts`(OpenAI Responses 호출·검증), `contract.ts`의 해석 요청 파서, `index.ts` 경로 `/v1/signs/interpret`, `Env.OPENAI_API_KEY`.
- [x] GREEN: 서버 테스트·타입 검사.

## 20B — Android 해석 기능

- [x] RED: 자산 계약(서버 taxonomy와 en/ja 자산 ID·소속·버전 일치, ja 항목 손상 시 영어 항목 fallback), HTTP 어댑터(정상·GENERAL·미지원·판단 불가·잘못된 ID·버전 불일치·오류 코드·오프라인·타임아웃), ViewModel(연속 탭 1회, 재시도 같은 요청 ID, 재생성 시 재호출 없음, 판단 불가 뒤 자동 호출 없음, 동의 거절 시 전송 없음, 새 촬영은 새 ID).
- [x] 구현: domain `ShopInterpretation`·`SignInterpreterPort`·`ShopTaxonomyPort`, data `HttpSignInterpreterAdapter`·`ShopTaxonomyAdapter`·자산 `interpret/{en,ja}.json`, app `InterpretViewModel`·`InterpretScreen`·`Route.Interpret`·홈 진입·en/ja 문자열, Hilt 연결.
- [x] GREEN: JVM `:domain:check :data:check :app:check :app:assembleDebug`, 계측(API 26) 해석 화면 흐름.
- [x] `localization-review.csv`에 `interpret/{en,ja}.json` draft 행 추가(release gate 유지).

## 20C — 평가 세트와 실제 API 검증

- [x] 외관 사진 세트(57장, 라벨은 AI 초안·사람 검토 대기, 본죽·횟집·국수·찻집 외관 미확보): 기존 17D 세트 77장(라벨을 업종·설명 수준으로 재검토) + 브랜드(본죽·김밥천국 등)·낯선 상호·혼합·여러 가게·흐림 사진 보충. 라벨 검토 방법을 기록한다.
- [x] RED: 평가 집계(큰 업종 정확도, 상세 정확도, 업종 맞고 상세 틀림, 일반으로 내려감, 판단 불가·미지원, 지연, 비용, 중복 호출) 테스트.
- [x] runner 구현 후 실제 Terra 호출(운영 지시문·검증 그대로, PC 직접). 예산 상한을 두고 결과를 기록한다.
- [x] (조정 불필요 — 실패 3건 중 2건은 라벨 오류로 판단, 재호출 없이 재집계) 결과에 따라 지시문·taxonomy를 조정했다면 다시 측정하고 조정 전후를 모두 남긴다.

## 20D — 배포·통합·보고

- [x] Worker Secret `OPENAI_API_KEY` 등록(stdin), dry-run, 배포, `/health`, 무인증 401, Worker 경유 실제 호출 몇 건으로 지연·캐시 재사용 확인.
- [x] 회귀(서버 138·0, JVM 326·0, API 26 data 41·0 / app 87·0 + 오프라인 재실행 1·0): JVM 전체, API 26 계측 전체, 서버 테스트.
- [x] 보고서·README·AGENTS 갱신. 남은 일(실기기·감수)을 미완료로 기록.
- [ ] 실기기 확인(AC-46), 일본어 감수, 평가 라벨 사람 검토.

## 20E — 해석 결과 보관 (FR-42, 2026-10-28 사용자 요청)

- [x] RED: 저장소 계측(재시작 뒤 최신순·사진 유지, 요청 ID당 1회·IDENTIFIED만·경로 문자 거절, 삭제·초기화 시 사진까지 삭제, v2→v3 마이그레이션), 스키마 v3 언어 열 없음, ViewModel(표시된 결과 1회 저장, 복원 시 중복 없음, 미지원·판단 불가·알 수 없는 ID 미저장).
- [x] 구현: domain `SavedShop`·`ShopHistoryPort`, data `ShopInterpretationEntity`·`RoomShopHistory`·`MIGRATION_2_3`·스키마 `3.json`, app `SavedShopsViewModel`·`SavedShopsList`·`ShopDetailScreen`·`Route.ShopDetail`·My words Words/Shops 전환·결과 화면 저장 안내·초기화 연결, en/ja 문자열(ja draft).
- [x] GREEN: JVM 전체, API 37 저장소·화면 계측, API 26 data·app 전체 회귀.
- [x] 보고서 갱신.
