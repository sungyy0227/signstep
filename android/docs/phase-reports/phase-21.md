# Phase 21 — AI 스캔 횟수·데모 광고·미션 덱·중국어

기준일: 2026-10-28. [계획서](../../../docs/superpowers/plans/2026-10-28-ai-scan-credits-plan.md)의 **21A~H 기술 구현·배포·자동 검증 완료**다. 사람 감수·실기기/TalkBack·사용자 관찰은 별도 미완료이며 프로젝트 전체 완료를 뜻하지 않는다. 커밋·푸시는 하지 않았다. 아래 A~D 기록 뒤 E~H 실행 결과를 이어 적었다.

## 완료한 것

- `server/src/kst.ts`: KST 날짜 버킷과 다음 자정(밀리초). 기존 호출 안전 한도의 날짜·재시도 시각을 KST로 변경.
- `MissionQuota`: 같은 DO 클래스에 `credit_daily`, `credit_reward`, `credit_holds`, `ad_grants` 추가. 기존 바인딩 그대로, 공유 `credits-v1` 인스턴스 선택은 21B에서 연결한다.
- 무료 3 → ad → demo(데모 환경 전용) 순서로 원자적 예약. 보상은 예약 동안 사용 가능 수에서 제외하고 확정 때 잔액을 감소시킨다.
- holder별 한 번의 확정·복구, 2분 만료와 지연 응답 차단, 예약 날짜 기준 복구. 종료된 예약의 재사용에는 새 holder가 필요하다.
- owner/grant별 보상 중복 지급 차단. 광고 완료 판정은 21C 범위다.
- 접근 시 만료 복구 및 알람 만료 복구, 8일보다 오래된 일별 크레딧 행 정리. 보상과 지급 멱등 기록은 만료시키지 않는다.

## 요구 ID ↔ 테스트

| 요구 | 검증 |
| --- | --- |
| FR-46·48, AC-49(장부 부분) | 무료 3회 소진, 자정 무료 초기화·보상 보존, 무료/ad/demo 순서, 운영 demo 사용 차단 |
| FR-47·CR-06(지급 부분) | 같은 owner/grant 재지급 없음, 다른 owner 독립 |
| CR-03·04·AC-52(장부 부분) | holder 소유권, 중복 확정/복구, 자정 실패·확정, 정확히 2분 만료 후 늦은 commit, 재예약, 동시 무료·보상 소진 |
| CR-05 | quota 기존 한도 회귀 및 KST 자정 경계·retryAfter 검사 |
| 정리 | 알람 만료·무료 복구, 8일 이전 행 삭제와 경계 행 보존 |

## TDD 및 실행 증거

로그: git 제외 `artifacts/phase-21/21A/`.

- 기준선: 기존 서버 138개 통과(`baseline.log`).
- RED: 최초 KST 모듈 없음으로 import 실패. 선언 stub 이후 크레딧 11개가 미구현 예외/RPC 없음으로 실패(`red-credits.log`). 안전 한도 자정 테스트는 retryAfter 10 대신 32410으로 실패(`red.log`).
- GREEN: 서버 전체 153개 통과(기존 138 + 신규 15), `tsc --noEmit` 통과. 추가한 소유자 재시도·자정 확정·보상 동시성 3개는 구현 후 보강하여 RED 없음, 회귀 방지다.
- 기존 500회 순차 RPC 테스트가 5초 제한에 간헐 실패하여 해당 테스트만 15초로 늘렸다. 호출 수·검증 조건 변경 없음.
- SQLite 실제 DO 테스트 환경에서 검증했고, 운영 데이터·키는 사용하지 않았다. Android 변경이 없어 Gradle/기기 검사는 실행하지 않았다.

## 차이·남은 일

- commit/release에도 내부 테스트용 `now?`를 허용했다. 운영에서는 생략해 서버 시간을 사용한다.
- balance의 reward는 진행 중 예약을 제외한 사용 가능 수다. 운영에서 demo를 응답에 제외하는 변환은 21B 범위다.
- 21E~H 미션 덱·앱 크레딧 UI·중국어·실통합은 남았다.
- 사람 감수·실기기·TalkBack·사용자 관찰은 미완료 상태를 유지한다.

## 이어서 완료한 21B~D

- 21B: UUID v4 설치 ID·owner 해시, 읽기 전용 lookup 우선, 공유 장부와 호출 경로 연결, 정상 결과만 차감, 402+balance·보상 후 같은 ID 재시도, GET 잔액. sub 없는 토큰 발급은 비밀 파일 접근 전에 실패한다.
- 21C: demo 환경 전용 start/complete, 서버 5초 완료 판정, owner·grant 멱등 지급, 미완료 grant 최대 5개 유지. 운영에서 demo 잔액 제외. ADS_MODE=demo는 로컬 Wrangler 설정만 변경했고 배포하지 않았다.
- 21D: missions에 criterion·targetCategoryId·선택 group 구조 추가, 앱 카탈로그/도메인/어댑터 반영. 고정 5개 목록 제한을 제거하여 추가 미션도 파싱 가능. 기존 판정문 5개를 기준 JSON과 byte 단위 비교한다. 모델·임계값·taxonomy 변경 없음.

| 요구 | 테스트 |
| --- | --- |
| CR-01·02, AC-49·51 | credits-worker: 설치 헤더 형식, 공유 잔액, 소진 후 캐시, 소진 요청 무기록·보상 후 동일 ID 성공 |
| FR-49, CR-03·05, AC-51·52 | IDENTIFIED/MATCH/NO_MATCH 차감, UNSUPPORTED/INSUFFICIENT/LOW_CONFIDENCE/오류·타임아웃 미차감, 동시 동일 ID, 안전 거절 복구, 늦은 성공 캐시 |
| FR-47·CR-06, AC-50 서버 부분 | ads: 5초 이전 거절/이후 +1, 중복 완료 동일 응답, 다른 owner 404, off/sdk 경로 404, 미완료 정리·무지급 |
| CR-07 | missions-contract: ID/버전/업종/언어 일치, 기존 판정문 동일. JVM MissionCatalogContractTest: 파싱 결과 업종이 서버 taxonomy에 존재 |

### 실행 증거와 차이

- 로그 `artifacts/phase-21/21B~D/`. 21B RED 8개 실패 → GREEN. 동시·지연·안전 제한·timeout 4개는 구현 후 회귀 보강(RED 없음).
- 21C RED 1개 실패(나머지 2개는 기존 404 경로로 우연히 통과해 RED 없음). start 정리 테스트는 성공 상태 검사를 추가했다. RPC 경계를 넘은 사용자 정의 예외가 503으로 바뀌는 것을 확인하여, DO는 tooEarly 결과를 반환하고 Worker가 409로 매핑하도록 수정했다.
- 21D RED 서버 2개 실패, JVM targetCategoryId 미존재로 컴파일 실패 → GREEN.
- 독립 정적 리뷰에서 정산 RPC 실패 시 정상 AI 결과까지 잃는 결함 발견. 실패 주입 테스트 RED(캐시 대신409) → finally receipt 보존 GREEN. 미정산 로그는 비밀값 없이 기록. 첫 요청은 503, 재요청은 저장된 결과 회수. 기존 한도/크레딧의 유실된 RPC 응답을 무조건 성공 처리하지 않는다.
- 최종 서버 171개 통과, tsc 통과. JVM XML 335개/실패0, domain/data/app check·lint 및 assembleDebug 통과. 이번 Android 변경은 카탈로그 메타데이터만이라 기기 계측·실제 API 재평가는 하지 않았다.
- 토큰 sub 필수 실제 CLI 실행(인자 없음)이 의도대로 실패함을 확인. 토큰·Secret 생성/출력 없음.
- **21A~D 당시 통합 제한(이후 21F에서 해소):** 당시 APK는 설치 ID를 보내지 않았다. 21F에서 연결했으며 21H에서 새 서버와 검증했다.

## 21E~H 이어서 작업(2026-10-28)

### 21E — 미션 셔플 덱·Room v4

- `MissionDeck`/`MissionDeckPolicy`와 `MissionDeckStore`: 주입 Random, 한 바퀴 중복 없음·경계 중복 방지·직접 고른 항목 건너뜀·카탈로그 추가/삭제 반영. 빈/단일 미션도 종료한다.
- Room v4 `mission_deck`, `MIGRATION_3_4`, 4.json. 설치 재시작 뒤 현재 미션/순서 복원, 학습 초기화 때 덱만 삭제하고 설치ID/서버장부 유지.
- 현재 미션 카드와 무료 뽑기·직접 고르기, 기존 카메라/결과 연결. 서버 호출 없이 미션 변경.
- `MissionDeckPolicyTest` 최초 미구현 컴파일 RED → 4테스트 GREEN. VM 복원/0회호출, DB재개방/초기화/마이그레이션 테스트는 구현 후 보강(RED 없음, 회귀 방지).

### 21F — 크레딧·설치 ID·데모 광고 화면

- domain `CreditBalance`, `CreditsPort`, `AdRewardPort`; data HTTP 어댑터/402+balance 파싱. 실제 서버 계약 사용.
- `InstallationIdStore`: filesDir UUID v4, IO/잠금/원자적 저장, 학습 초기화로 지우지 않음. 모든 AI·잔액·광고 요청 헤더 연결.
- 두 AI 화면 상단 잔여 칩·무료/광고/다음 KST자정 상세·소진 안내·5초 데모·+1 표시. 운영 모드 광고 버튼 없음. 오프라인에는 마지막 확인 잔액·시각 표시.
- 신규 요청은 0회에서 AI 전송하지 않는다. 이미 전송했던 동일 ID의 결과 회수는 잔액0이어도 허용(서버 lookup 우선). 새 요청 ID에 복구 권한을 이월하지 않는다.
- 판정불가·미지원과 확정 가능한 거절에는 미차감 안내. 응답 유실/timeout처럼 서버 성공 여부가 불확실한 통신 오류에는 차감을 단정하지 않는다.
- RED 통신계층 미구현 컴파일 실패 → 관련24테스트 GREEN. UI/VM/Controller 테스트는 구현 후 보강. 리뷰에서 cached0 고착·토큰교체 이전 늦은 응답을 재현한 2개 RED → 서버 재조회·generation/serial/token 검사 GREEN.
- 추가 점검: 잔액 refresh 대기 중 화면을 떠나는 경우는 기존 operation 취소로 이미 차단됨을 회귀 테스트로 확인(RED 없음). 같은 ID 응답 복구 및 광고 중도 종료 테스트 포함.

### 21G — 중국어 간체·대만 번체 초안

- zh-CN/zh-TW 각 UI350키, 표현20·퀴즈40·미션5·업종7/설명17. 대만 표현을 별도 작성했다. 전부 draft.
- 언어정책은 zh/SG/Hans→CN, TW/HK/MO/Hant→TW. 공통 콘텐츠 팩 판정, 영어 fallback, 설정5선택, 날짜/패키지/감수목록 갱신.
- 언어정책 및 팩 미존재 RED 확인 후 구현. `ChineseContentTest`·locale 정책·팩손상fallback 회귀, APK/AAB 4언어 검사. 상세 `artifacts/phase-21/21G/RESULTS.md`.
- 기존 locale 목록 테스트의 소문자 전용 정규식이 CN/TW를 누락해 대소문자 태그를 허용하도록 수정. 기존 오프라인 설치 검사도 4팩으로 확장했다.
- 일본어·중국어 감수 기록을 승인으로 바꾸지 않았다. 내용 변경 파일의 해시만 갱신.

### 21H — 배포·실제 API·기기 검증

- 사용자의 “h까지 끝내버려” 요청으로 배포 포함 승인. 서버171·0/타입 검사/dry-run 확인 뒤 `korean-sign-study`만 배포했다. 버전 `50e578c0-f672-4cbb-bb1a-522c9b1c58ec`, ADS_MODE=demo. Flappy Bird Worker 변경 없음.
- 실제 HTTP24요청, 이 중 AI6호출(JEV1/OpenAI5). `/health`, 무인증401, 설치ID누락400, 무료3→2→1→0, INSUFFICIENT/UNSUPPORTED 미차감, 소진402, 광고5초 전409/이후+1, 중복지급없음, 같은ID 재시도, 0회에서 캐시회수 통과. `21H/live-results.json`/`live.log`.
- 키/토큰 값은 출력하지 않았다. 테스트 전용 sub의 단기 토큰은 git 제외 `.secret`로만 발급했다. 사람 감수용 라벨 확정 작업은 하지 않았다.
- 1차 API26 전체 실행: 신규 migration 테스트가 Boolean 반환으로 JUnit초기화 실패, 기존 offline 언어목록이2팩을 기대해 실패. 수정. 2차는 에뮬레이터가 shell/console에도 응답하지 않아 중단(미완료); 확인된 API26 qemu PID만 종료하고 cold boot 후 재실행했다.
- JVM/기기/패키지 최종 집계는 아래 완료 기록에 추가한다. 설치·네트워크 복구·4언어 화면 캡처도 포함한다.

### 요구 ID ↔ 추가 검증

| 요구 | 검증 |
| --- | --- |
| FR-43~45, CR-08·10, AC-48 | MissionDeckPolicyTest, MissionViewModelTest 복원/서버0회, MissionDeckStoreTest 재개방·clear·v3→v4 |
| FR-46~49, AC-49~51 | CreditsAdapter/AdsAdapter/InstallationIdStore, 두 VM 잔액0/동일ID복구, ScanCreditsTest, ScanCreditFlowTest, 실제24요청 |
| CR-02~04, AC-52 | 서버171테스트, 소진뒤캐시회수, 만료지연응답·자정복구·동시성, 크레딧토큰전환/갱신순서 |
| FR-50, CR-09, AC-53 | 언어정책, ChineseContentTest, LocaleRecreationTest 중국어2개, verify-package 4언어 |
| FR-51, AC-54 | 기존 학습/퀴즈/단어장 전체 회귀, 미션변경0API, offline 언어팩 검사 |

### 남은 외부 확인과 구현하지 않은 것

사람 일본어·중국어 감수, 실기기·TalkBack, 시험자5명 관찰, P20 평가라벨 사람검토는 계속 미완료다. 광고 SDK/서버측 광고서명검증/결제·멤버십가격 UI는 확정 범위 밖이며 만들지 않았다. 에뮬레이터/AI 초안 결과를 사람 확인으로 기록하지 않는다.

## 최종 완료 기록

- 서버171·0, tsc 통과. 최신 JVM370·0, domain/data/app check·lint·assembleDebug·bundleDebug·makeApkFromBundleForDebug 통과.
- API26 data48·0. 제품 앱 전체95건: 실패0, API조건 skip2(osLanguageSettingIsFollowed/API33+, StrictMode/API28+). `21H/app-final.log`와 `app-production-full.xml`. 캡처용 임시1건은 별도로 통과 후 소스에서 삭제했다.
- 결과 표시 뒤 잔액을 갱신한다는 명세를 추가 점검해 두 VM의 느린GET 지연을 RED2건으로 재현했다. 결과와 별도 코루틴에서 잔액 갱신하도록 수정→JVM370개 GREEN. 이 표시 순서 변경 후 관련 미션·해석·광고·언어 기기 검사를 별도로 실행했다(`device-ui-final.log`). 이전의 전체 회귀와 마지막 관련 재검증을 구분한다.
- 4언어 홈/해석/미션 캡처12장, `screenshots.html`에서 확인 가능. 실제 휴대폰이 아닌 API26 에뮬레이터다.
- 최종 APK/AAB 패키지 검사3/3 PASS: en/ja/zh-CN/zh-TW 각350키, 사진20·음원40, 언어split없음, 비밀값/테스트대역미포함. 산출물·SHA-256은 `21H/packages.json`, `package-report.md`.
- 잔액 조회/결과 복구/토큰교체 관련 독립 리뷰 지적은 테스트로 검증·수정했다. 추가 새 기능·가격·회원제 UI는 만들지 않았다.
- QA 도구의 화면전이 가정(미션 목록이 아닌 촬영 단계로 열림, 뒤로1회는목록으로이동)을 수정해 캡처 성공. 제품 코드를 캡처에 맞춰 바꾸지 않았다.

마지막 관련 계측15건(실패0, 조건부skip1) 통과. 최종 QA APK를 에뮬레이터에 재설치·실행했고 wifi/data를 원래대로 켰다. 설치된 APK/AAB 검사도3/3 PASS(`installed-package-report.md`). 커밋·푸시 없음. 기존 `.claude/`, `CLAUDE_RESUME.md` 보존.
