# AI 스캔 횟수·데모 광고 보상·현장 미션 출제·중국어 지원 설계 — Phase 21

> 상태: **확정 설계(2026-10-28)**. 사용자 정책(1~11항)과 결정 D-1~D-7, 추가 요구 4항을 반영했다. 구현은 [Phase 21 계획서](../plans/2026-10-28-ai-scan-credits-plan.md) 순서로 진행하고, 요구 ID는 [PRD·SRS 17절](../../../PRD_SRS.md#17-ai-스캔-이용-정책과-현장-미션-출제-phase-21)을 따른다.
> 사용자가 확정하지 않은 수익 모델 세부(가격, 멤버십 제공량, 광고 상한 등)는 추가하지 않는다. 계획에 없는 정책 변경과 대규모 리팩터링은 하지 않는다.

## 0. 요약

| 영역 | 지금 | 바꿀 것 |
| --- | --- | --- |
| 사용자 식별 | 데모 토큰 `sub` 하나. 발급 도구 기본값 `demo-device`를 모든 시험자가 공유 | 크레딧은 **토큰 `sub` + 설치 ID**별, 비용 안전 한도는 토큰 `sub`별. 발급 도구는 시험자마다 다른 `sub`를 강제 |
| 호출 제한 | `MissionQuota` DO가 기능별 인스턴스(`global-v1` 미션, `interpret-v1` 해석)로 요청 시도를 셈. 분당 6·하루 100(사용자), 하루 500(전체), 동시 3. 날짜는 UTC | 같은 한도를 유지하고 날짜만 **KST**로 통일. 실제 AI 호출 시도에만 적용하고, 저장된 결과 재반환은 세지 않음(지금도 그러함) |
| 크레딧 | 없음 | 두 기능이 공유하는 장부(일일 무료 3 + 광고 보상). **기존 요청 조회 → 신규일 때만 예약 → 정상 결과면 확정 / 아니면 복구** |
| 광고 | 없음 | **데모 환경에서만** 5초 데모 광고 → 서버가 데모 보상 +1을 실제로 적립. 데모 보상은 운영 보상과 다른 종류로 저장 |
| 미션 출제 | 목록에서 직접 선택, 화면 상태(SavedState)만 유지 | 셔플 덱 랜덤 출제 + 무료 다시 뽑기 + 직접 고르기. 현재 미션과 덱을 기기 DB에 저장해 앱 재시작 후 복원 |
| 언어 | en, ja | zh-CN(간체), zh-TW(번체) 추가. 언어 판정이 `zh-CN`/`zh-TW`를 구분하지 못하는 문제 수정 |

## 1. 확정된 결정

| ID | 결정 |
| --- | --- |
| D-1 | 토큰 `sub`를 사용자 식별의 기준으로 쓴다. 모든 시험자가 `demo-device`를 공유하는 문제를 없앤다: ① 발급 도구는 `sub`를 반드시 받고 `demo-device` 기본값을 없앤다(시험자별 토큰). ② 앱은 설치별 고유 ID를 만들어 보내고, 크레딧은 `sub`+설치 ID별로 관리한다(2절). |
| D-2 | 가게 해석의 UNSUPPORTED(지원하지 않는 업종)는 차감하지 않는다. |
| D-3 | 현장 미션은 기존 판정 모델(`jev-1.14.0`, 신뢰도 임계값 0.70)을 그대로 쓴다. MATCH·NO_MATCH는 차감, INSUFFICIENT(LOW_CONFIDENCE 포함)는 미차감. Phase 17D 평가 세트·결과를 재사용한다. 미션 데이터에 `targetCategoryId`를 표시·연결용으로만 추가한다. |
| D-4 | 비용 안전 한도(토큰 `sub`당 분당 6·하루 100, 전체 하루 500, 동시 3)는 유지하고 일 기준을 KST로 통일한다. 실제 AI 요청 시도에 적용하고, 같은 요청의 저장된 결과 재반환은 새 호출로 세지 않는다. |
| D-5 | 학습 초기화는 서버의 무료·광고 보상 횟수를 지우지 않는다. 기기의 현재 미션과 덱만 초기화한다. 설치 ID도 지우지 않는다(지우면 서버 횟수와 연결이 끊김). |
| D-6 | 멤버십 버튼·가격 UI는 만들지 않는다. 수익화 계획 문서·발표 자료로만 설명한다. |
| D-7 | 데모 광고는 5초. 5초 경과는 보안 검증이 아니므로 데모 광고는 **데모 환경에서만** 켠다(5절). 완료 요청의 중복 지급은 막는다. |

유지되는 정책: 일일 무료 3회, KST 00:00 초기화·이월 없음, 광고 1회 완료 = +1회·일일 제한 없음·자정 이월, 무료 우선 소모, 두 AI 기능 공유, 정상 결과일 때만 차감.

## 2. 사용자 식별 (D-1)

- **시험자별 토큰:** `server/tools/issue-demo-token.ts`는 `sub`를 필수 인자로 받는다(예: `tester-01`). 기본값 `demo-device`를 없앤다. 비용 안전 한도(D-4)는 이 `sub`별이다.
- **설치 ID:** 앱은 첫 실행 때 UUID v4를 만들어 앱 전용 저장소에 둔다. 학습 초기화로 지우지 않고(D-5), 앱 삭제나 데이터 지우기에만 사라진다. 모든 AI·크레딧 요청에 `X-Installation-Id` 헤더로 보낸다.
- **크레딧 주체** = `sha256(sub + ":" + installationId)`의 앞 32자. 서버는 헤더 형식(UUID v4)만 검사한다.
- **한계(문서에 명시):** 설치 ID는 앱이 보내는 값이라 위조할 수 있다. 새 ID로 하루 무료 3회를 더 받는 것은 가능하지만, 실제 AI 비용은 토큰 `sub`별 안전 한도가 묶는다. 실제 서비스에서는 계정이나 기기 무결성 확인이 필요하다(구현하지 않음).
- 헤더가 없거나 형식이 틀리면 `400 INSTALLATION_REQUIRED`. 구버전 앱은 이 오류로 업데이트를 안내한다.

## 3. 서버 저장 구조

### 3.1 기존 요청 기록(그대로) — 기능별 `MissionQuota` 인스턴스
- `attempts(subject, attempt, hash, created, expires, receipt)`: 요청 ID별 결과 저장(멱등). 실패도 terminal receipt.
- `daily(day, subject, count)`: 실제 AI 호출 시도 수. **`day`를 KST 날짜로 바꾼다.** `kstDay(now) = floor((now + 9h) / 24h)`.

### 3.2 신규 크레딧 장부 — 공유 DO 인스턴스 `credits-v1` (같은 `MissionQuota` 클래스에 메서드 추가, 새 바인딩 없음)

```
credit_daily  (owner TEXT, day INTEGER, used INTEGER, PRIMARY KEY(owner, day))      -- 날짜별 무료 사용(예약 포함)
credit_reward (owner TEXT, kind TEXT('ad'|'demo'), balance INTEGER, PRIMARY KEY(owner, kind))
credit_holds  (owner TEXT, route TEXT, request TEXT, source TEXT('daily'|'reward-ad'|'reward-demo'),
               day INTEGER, holder TEXT, created INTEGER,
               state TEXT('held'|'committed'|'released'|'expired'), PRIMARY KEY(owner, route, request))
ad_grants     (owner TEXT, grant TEXT, kind TEXT('demo'|'ad'), started INTEGER, completed INTEGER NULL,
               PRIMARY KEY(owner, grant))
```

- **무료 남은 수(오늘)** = 3 − `credit_daily.used`(owner, kstDay(now)). 다른 날의 행은 오늘에 영향이 없다. 이월이 없다.
- **광고 보상** = `credit_reward.balance`. 자정에 초기화하지 않고, 상한·유효기간도 없다.
- **사용 가능 총합** = 무료 남은 수 + 사용 가능한 보상 − 보상에서 예약 중인 수.
  - 무료 예약은 예약 순간 `used`에 들어가므로 두 번 빼지 않는다.
  - 사용 가능한 보상: 운영 환경은 `ad`만, 데모 환경은 `ad`+`demo`.
- 날짜별 `credit_daily` 행은 8일보다 오래되면 알람으로 정리한다.

## 4. 처리 순서와 상태 전이 (추가 요구 1·2·3)

### 4.1 요청 흐름 (해석·미션 공통)

```
1. 토큰 확인(sub), 설치 ID 확인 → owner
2. lookup  : 기능 DO에서 요청 ID 조회(읽기만)
     cached → 저장된 결과 그대로 반환. 잔액 확인 없음, 안전 한도 증가 없음, 크레딧 변화 없음
     inProgress / conflict / unrecoverable → 기존 오류 그대로
     none → 3으로
3. hold    : credits-v1에 예약 요청(holder = 이 실행의 무작위 nonce)
     exhausted → 402 CREDITS_EXHAUSTED(잔액 포함). 기능 DO에 attempt 행을 만들지 않으므로
                  광고 보상을 받은 뒤 같은 요청 ID로 다시 보내면 정상 진행된다
     heldByOther → 같은 요청이 처리 중 → 409 IN_PROGRESS(기존 코드)
     alreadyCommitted → 2를 다시 수행(결과가 저장되어 있으므로 cached)
     released / expired 행이 이미 있음 → 2에서 attempt 행이 없음을 확인했으므로(예: 4에서 RATE_LIMITED로 복구된 요청)
                  같은 행을 새 holder·새 날짜로 다시 held 처리
     held(mine) → 4로
4. reserve : 기능 DO 기존 reserve(안전 한도·attempt 행 생성)
     reserved → 5로
     그 밖(cached/inProgress/limited/conflict) → credits.release(holder) → 해당 응답(limited=429 RATE_LIMITED)
5. AI 호출(타임아웃: 해석 20초, 미션 15초)
6. billable(route, 결과) ? credits.commit(holder) : credits.release(holder)
7. complete: 기능 DO에 receipt 저장 → 응답
8. 앱은 결과 표시 뒤 GET /v1/credits로 잔액 갱신. 미차감이면 "이번 분석은 횟수가 차감되지 않았어요"
```

- 2(lookup)를 3(hold)보다 먼저 한다. 그래서 잔액이 0이어도 이미 성공한 요청의 재시도는 저장된 결과를 받는다(추가 요구 1).
- 3을 4보다 먼저 한다. 그래서 잔액 부족으로 거절된 요청은 attempt 행이 없어 광고 후 같은 요청 ID로 다시 시도할 수 있다(추가 요구 1).
- 2와 4 사이의 경쟁(같은 요청 ID 동시 전송)은 `holder` 소유권과 4의 기존 멱등 처리로 막는다. 소유자가 아닌 실행은 예약을 확정·복구할 수 없다.

### 4.2 billable 규칙
- 해석: `IDENTIFIED`만 차감. `UNSUPPORTED`·`INSUFFICIENT`·모든 오류는 복구.
- 미션: `MATCH`·`NO_MATCH`(신뢰도 ≥ 0.70) 차감. `INSUFFICIENT`(NOT_ENOUGH_EVIDENCE·LOW_CONFIDENCE)·모든 오류는 복구.

### 4.3 크레딧 상태 전이 (추가 요구 2·3)

```
(없음) --hold--> held --commit(holder)--> committed      [종료]
                  |----release(holder)--> released       [종료]
                  '----2분 경과(lazy/알람)--> expired    [종료]
```

- **예약 날짜 기록:** 무료 예약은 `day = kstDay(예약 시각)`을 저장하고, 그날의 `credit_daily.used`를 +1 한다.
- **복구·만료 시 되돌림:** 예약 행에 기록된 `day`의 `used`만 −1 한다. 전날 예약이 다음 날 실패해도 오늘 무료 횟수는 바뀌지 않는다. 보상 예약의 복구·만료는 잔액을 건드리지 않는다(확정 때만 −1).
- **commit·release는 `state='held' AND holder=?`일 때만** 한 번 일어난다. 그 밖의 상태에서는 아무것도 바꾸지 않고 현재 상태만 돌려준다.
- **만료(2분):** AI 타임아웃(최대 20초)보다 충분히 길다. 다음 접근 때 또는 알람에서 `held → expired`로 바꾸고 위 규칙대로 되돌린다.
- **뒤늦은 응답:** 만료 뒤 AI 결과가 도착하면 commit은 상태가 `expired`라 거절되어 차감되지 않는다. 기능 DO의 receipt는 기존 규칙대로 저장한다. 사용자는 결과를 받지만 이미 복구한 횟수를 다시 빼지 않는다. 로그에 `lateAfterExpiry: true`를 남긴다. 중복 성공이나 중복 차감은 생기지 않는다.
- **동시성:** 크레딧은 한 DO 인스턴스의 `transactionSync` 안에서 읽고 쓴다. 예약 시점에 사용 가능 총합 ≥ 1을 확인하므로 음수가 되지 않는다.

### 4.4 자정 경계 예
- 23:59:50 KST 예약(무료, day=D) → 00:00:05 확정 → D의 `used` 유지, D+1은 0에서 시작.
- 23:59:50 예약(day=D) → 00:00:05 실패 → D의 `used −1`. D+1은 영향 없음.

## 5. 데모 광고와 운영 분리 (D-7, 추가 요구 4)

- **환경 변수:** `ADS_MODE` = `demo` | `off`(기본) | `sdk`(향후). 데모 경로는 `ADS_MODE=demo`일 때만 열린다. 아니면 `404 NOT_FOUND`.
- **현재 배포 Worker(`korean-sign-study`)는 발표용 데모 환경**으로 `ADS_MODE=demo`를 쓴다. 실제 서비스를 만들 때는 별도 Worker 또는 Wrangler 환경을 쓰고 `ADS_MODE=off|sdk`로 둔다.
- **경로**
  - `GET /v1/credits` → `{ dailyFreeRemaining, dailyFreeLimit: 3, rewardCredits, resetsAt(KST 다음 자정, ISO), adsMode }`
  - `POST /v1/credits/ads/start` → `{ grantId, minWatchSeconds: 5, demo: true }`. 미완료 grant는 owner당 최근 몇 개만 유지하는 구현 상수로 정리한다(정책 아님).
  - `POST /v1/credits/ads/complete { grantId }` → 같은 owner·미완료·시작 후 5초 이상이면 `demo` 보상 +1. 같은 grant 재요청은 첫 결과를 그대로 돌려준다(중복 지급 없음).
- **보상 종류 분리:** 데모 보상은 `credit_reward(kind='demo')`, 향후 실제 광고 보상은 `kind='ad'`. 차감 순서는 무료 → `ad` → `demo`(데모 환경에서만). 운영 환경은 `demo`를 잔액·차감에 넣지 않는다. 그래서 같은 장부를 써도 섞이지 않는다.
- **교체 지점**
  - 서버: `grantReward(owner, grantId, kind)`(지급)와 완료 판정(현재 `ads/complete`의 5초 확인)을 분리한다. SDK 전환 때는 완료 판정만 광고 네트워크의 서버 측 보상 콜백(서명 검증)으로 바꾼다.
  - 앱: `AdRewardPort` 인터페이스에 `DemoAdRewardAdapter`를 둔다. 데모 광고 버튼은 서버가 `adsMode=demo`를 알려 줄 때만 보인다.
- 데모 광고 화면에는 항상 "데모 — 실제 광고나 결제가 아닙니다"를 표시한다. 중도에 닫거나 실패하면 보상은 없다.

## 6. 현장 미션 출제

### 6.1 데이터 (미션 추가 시 로직 수정 없음)
- **서버 `MISSIONS`:** `{ id: { criterion, targetCategoryId, group? } }`. `criterion`은 기존 영어 판정 기준문 그대로, `targetCategoryId`는 `taxonomy.json`의 업종 ID다.
  - 기존 5개 매핑: cafe→`CAFE`, bakery→`BAKERY`, bbq→`RESTAURANT`(설명 `KOREAN_BBQ`), pharmacy→`PHARMACY`, hanbok-rental→`HANBOK_RENTAL`.
- **앱 `missions/catalog.json`:** `{ id, korean, targetCategoryId, group? }`. `missions/{lang}.json`에는 prompt·meaning(+ 추가 안내 문구는 선택).
- **평가:** 미션별 정답·오답 테스트 사진은 기존 17D 세트(`artifacts/phase-17d/set/`) 구조를 그대로 쓴다. 새 미션은 같은 manifest 형식으로 사진을 추가한다.
- **계약 테스트(신규):** 서버·앱 미션 ID와 `missions-v1` 버전 일치, `targetCategoryId`가 분류 체계에 존재, 모든 언어 팩에 모든 미션 ID 존재.

### 6.2 셔플 덱 (`MissionDeckPolicy`, 순수 함수)
- 덱은 카탈로그 미션 ID를 섞은 순서다. "다른 미션 뽑기"는 다음 칸으로 간다. 무료이고 서버를 부르지 않는다.
- 덱을 다 쓰면 다시 섞는다. 새 덱의 첫 미션이 직전 미션과 같으면 뒤로 보낸다.
- **직접 고르기**는 현재 미션만 바꾸고 덱 순서는 그대로 둔다. 다음 뽑기에서 현재 미션과 같은 것은 건너뛴다.
- **카탈로그 변경:** 사라진 ID는 덱에서 뺀다. 새 ID는 남은 덱에 섞어 넣는다. 현재 미션이 사라졌으면 다음 미션을 뽑는다.
- 성공(MATCH) 뒤에도 현재 미션은 유지하고, 결과 화면의 "다른 미션"으로 바꾼다.
- 셔플은 주입한 `Random`으로 한다(테스트 결정성).

### 6.3 기기 저장
- Room v4 `mission_deck`(한 행): `catalogVersion`, `orderJson`, `cursor`, `currentMissionId`, `source('draw'|'pick')`, `updatedAt`.
- 비파괴 `MIGRATION_3_4`와 스키마 `4.json`을 추가한다. 언어는 저장하지 않는다.
- 학습 초기화는 이 행만 지운다(D-5).

## 7. 앱 UI (기존 디자인 체계: 기능 색·아이콘·`PillButton`·`IconBadge`)

- **AI 스캔 칩:** 해석기·미션 화면 상단 바에 기능 색 아이콘과 총합을 표시한다(예: "AI 스캔 4"). 누르면 상세 시트에 무료 남은 수/3, 광고 보상 수, 다음 초기화 시각(한국 시간 자정)을 보여 준다.
- **전송 전 확인:** 총합이 0이면 서버로 보내지 않고 소진 안내 시트를 띄운다. 데모 환경에서만 "광고 보고 +1" 버튼과 데모 표시가 나온다. 멤버십·가격은 없다.
- **데모 광고 화면:** 전체 화면, "데모" 표시, 5초 카운트다운. 끝나면 complete를 호출하고 "+1 스캔 받음"을 표시한 뒤 원래 화면으로 돌아가 바로 보낼 수 있다. 중도에 닫으면 보상이 없다.
- **미차감 안내:** 판정 불가·미지원·오류 결과에 "이번 분석은 횟수가 차감되지 않았어요"를 표시한다.
- **현장 미션 화면:** 현재 미션 카드 + "다른 미션 뽑기"(아이콘 버튼) + "직접 고르기" 링크(목록, 미션이 늘면 `group`별 묶음).
- **오프라인:** 마지막으로 받은 잔액과 확인 시각을 표시한다.
- 학습·퀴즈·단어장·보관한 가게는 횟수와 무관하게 항상 동작한다.

## 8. 중국어 (zh-CN·zh-TW)

| 콘텐츠 | en | ja | zh-CN | zh-TW |
| --- | --- | --- | --- | --- |
| UI 문구 `strings.xml` (약 340개) | 있음 | draft | 신규 draft | 신규 draft |
| 표현 해설 20개 | 있음 | draft | 신규 draft | 신규 draft |
| 퀴즈 문장 40개 | 있음 | draft | 신규 draft | 신규 draft |
| 현장 미션 문구 | 있음 | draft | 신규 draft | 신규 draft |
| 가게 해석 업종·설명 24개 | 있음 | draft | 신규 draft | 신규 draft |

- **언어 판정:** `LanguageSelectionPolicy`가 태그를 언어만 남기는 방식이라 `zh-CN`·`zh-TW`를 구분하지 못한다. 다음처럼 매핑한다.
  - zh-CN: `zh`, `zh-CN`, `zh-SG`, `zh-Hans*`
  - zh-TW: `zh-TW`, `zh-HK`, `zh-MO`, `zh-Hant*`
  - 그 밖의 언어는 en.
- **리소스·자산 위치**
  - 리소스: `values-b+zh+Hans`, `values-b+zh+Hant`
  - 자산: `*/zh-CN.json`, `*/zh-TW.json`
  - `locales_config`에 `zh-CN`·`zh-TW`를 추가한다.
- **함께 고칠 곳**
  - 하드코딩된 `startsWith("ja")` 3곳(해석 분류·미션 카탈로그 어댑터)을 "요청 언어 팩 → 항목별 영어 fallback" 공통 규칙으로 바꾼다.
  - 날짜 형식, 설정 언어 칩(5개), `LocaleRecreationTest`, `tools/verify-package.ps1`(현재 en+ja만 확인), `EditorialReleaseTest`의 감수 목록·`localization-review.csv` 행을 갱신한다.
- **번역 원칙**
  - 번체는 간체를 기계 변환하지 않고 대만 표현으로 쓴다(예: 便利店/便利商店).
  - 김밥·국수·소품샵·한복대여 등을 단어별로 직역하지 않는다.
  - 모든 중국어는 AI 초안 = draft다. 사람 감수 전에는 완료로 적지 않는다. release 빌드는 기존 감수 gate에 막힌다.
- 서버는 바꾸지 않는다. 판정·분류는 영어 기준문과 ID로 동작한다.

## 9. 주요 예외

| 상황 | 처리 |
| --- | --- |
| 이미 성공한 요청을 응답 유실로 재전송(잔액 0) | 2단계 lookup이 cached → 결과 반환, 크레딧·안전 한도 변화 없음 |
| 잔액 0으로 거절 → 광고 → 같은 요청 ID 재전송 | attempt 행이 없으므로 정상 진행 |
| 같은 요청 ID 동시 2건 | 한 실행만 `holder`. 다른 실행은 409 IN_PROGRESS, 예약에 손대지 않음 |
| 두 기기에서 마지막 1회 동시 사용 | DO 직렬 처리로 하나만 예약, 다른 하나는 402. 앞 요청이 실패하면 복구 |
| 자정 경계 | 4.4절 |
| 예약 후 Worker 중단 | 2분 뒤 expired → 예약 날짜 기준 되돌림 |
| 만료 뒤 AI 응답 도착 | commit 거절(차감 없음), receipt 저장·결과 전달, `lateAfterExpiry` 로그 |
| 판정 불가 반복 | 차감 없음, 토큰별 안전 한도(분당 6·하루 100)에 걸림 |
| 광고 complete 중복·다른 owner·5초 전 | 첫 지급만 인정 / 거절 / 거절 |
| 운영 환경에서 데모 경로 호출 | 404, 데모 보상은 잔액에 포함 안 됨 |
| 기기 시간 변경 | 영향 없음(서버 시간·KST) |
| 서버 비활성 | 크레딧 변화 없음, 기존 503 |
| 학습 초기화 | 서버 크레딧·설치 ID 유지, 현재 미션·덱 삭제 |
| 미션 추가 | 카탈로그·서버 기준문·번역·평가 사진만 추가. 덱 정책이 자동 반영 |

## 10. 실제·데모·미구현 경계

| 실제로 동작 | 데모(데모 환경 전용) | 구현하지 않음 |
| --- | --- | --- |
| 일일 무료 3·KST 초기화·이월 없음, 광고 보상 누적·이월, 무료 우선, 두 기능 공유 | 5초 데모 광고 → `demo` 보상 실제 적립(그 환경의 실제 이용 가능 여부에 반영) | 광고 SDK, 광고 서버 측 검증 |
| lookup → hold → reserve → commit/release, 만료, 소유권, 날짜별 되돌림 | | 인앱 결제, 멤버십·가격 UI |
| 토큰별 안전 한도(KST), 설치별 크레딧 | | 계정·기기 무결성 기반 식별 |
| 셔플 덱·다시 뽑기·직접 고르기·재시작 복원 | | 중국어 사람 감수(외부 감수자 필요) |
| zh-CN·zh-TW 화면·콘텐츠(draft) | | |
