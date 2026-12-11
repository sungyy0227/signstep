# Korean Sign Swipe 현장 미션 서버

Android → Cloudflare Worker(fetch/TypeScript) → JEV의 중계 서버다. 서버만 구현한 Phase 17B이며 Android 촬영·달력 연결은 17C, 독립 사진/실기기 검증은 17D다.

## 계약

- `GET /health`: 상태와 서비스 버전만 반환.
- `POST /v1/missions/evaluate`: 서명된 Bearer 토큰 + multipart `missionId`, `missionVersion`, `attemptId`, `photo`. 미지/중복 필드 거절.
- 미션 ID: `cafe`, `bakery`, `bbq`, `pharmacy`, `hanbok-rental`. 버전 `missions-v1`. 미션 문장은 `src/missions.ts`가 기준이다.
- JPEG 최대 2 MiB, 요청 전체 3 MiB. 각 변 280~1280px, baseline JPEG, EXIF/ICC/주석 등 APP1~15 메타데이터 제거. APP0/JFIF는 허용. 서버는 세그먼트·프레임·스캔 종료 구조를 검증하며 픽셀 전체 디코딩은 하지 않는다. 압축 데이터 자체의 손상은 제공자 오류로 처리되며 학습 오답으로 바꾸지 않는다.
- `jev-1.14.0`, `field-v1-draft`, confidence 임계값 0.70(2026-10-28 17D dev 세트로 결정, holdout 합격). 사진+서버 미션을 한 요청에 전달. 부족한 근거/낮은 confidence는 `INSUFFICIENT`. confidence는 실제 정확도 보증이 아니다.
- JEV 호출 상한 15초. 자동 재시도 없음. 오류 본문은 `error.code/retryable`만 있으며 원문/키를 노출하지 않는다.

## 실행

Node 24 환경에서 `server/`를 작업 폴더로 사용한다.

```powershell
npm.cmd ci
npm.cmd test
npm.cmd run typecheck
npm.cmd run deploy:dry
npx.cmd wrangler whoami
npx.cmd wrangler deployments list
```

테스트는 fixture 키와 가짜 JEV 응답을 쓰고, 실제 Workers 런타임/SQLite Durable Object를 로컬에서 실행한다. 인터넷 API 비용은 발생하지 않는다. 테스트 결과와 실제 배포 검증은 구분한다.

루트 `.env`의 `JEV_API_KEY`를 설정한 뒤 아래 명령으로 무작위 서명 키를 생성하고 두 Secret을 stdin으로 등록한다. `.dev.vars`는 재실행 시 같은 서명 키를 사용하며 Git 제외다. CLI/파일을 통해서도 키를 공개하지 않는다.

```powershell
npx.cmd tsx tools/configure-secrets.ts
npm.cmd run deploy
npx.cmd tsx tools/set-operation.ts SERVICE_ENABLED true
npm.cmd run token -- tester-01 demo-token.secret 24
```

토큰은 `demo-token.secret` 파일에만 저장한다. 출력에는 파일 경로·만료·폐기용 jti만 표시한다. 발급마다 jti가 달라지며 파일을 덮어쓰지 않는다. 같은 사용자의 재발급에는 같은 sub를 사용해야 일 한도가 유지된다. 장치별 sub는 운영자가 정하고 사용자가 임의로 변경할 수 없다.

## 접근·비용·중복 처리

토큰 최대 72시간(2026-11-09 발표용 APK 내장 토큰 때문에 24→72), HMAC-SHA256 서명. `REVOKED_JTIS` Secret에 쉼표 구분 jti를 넣으면 즉시 폐기된다. `SERVICE_ENABLED`도 Secret이며 미설정 시 비활성이다. 일반 코드 배포가 이 두 운영 설정을 덮어쓰지 않는다. 서명 키 교체는 기존 토큰 전체를 무효화한다. APK에는 JEV/서명 키를 넣지 않는다.

SQLite Durable Object `global-v1` 하나가 선점과 quota를 원자적으로 관리한다. sub별 이동 60초 6회, KST 일 100회, 전체 KST 일 500회, 동시 실행 3회. 외부 호출 전 한도를 차감하고 오류도 반환하지 않는다. 사용자 수가 적은 발표용이며 비용 상한은 호출 수 기준이다. 요청별 JPEG 크기 제한으로 입력을 제한하지만 달러 단위의 확정 결제 상한은 아니다. 2026-10-28 확인한 JEV 요금은 입력 100만 토큰당 $0.042, 출력 무료다. 17D 평가 77회(사진 1장당 약 3,700 입력 토큰)는 합계 약 $0.012였으므로, 전체 일 한도 500회를 모두 써도 약 $0.08이다. 요금은 바뀔 수 있으니 과금 평가 전에 제공자 요금표를 다시 확인한다.

같은 sub+attemptId+payload는 24시간 receipt 재사용(`X-Result-Source: cache`), 다른 사진/미션은 409. 진행 중 409 `IN_PROGRESS`는 2초 뒤 같은 요청으로 확인한다. 응답 저장 전 프로세스 중단 시 30초 이후 `RESULT_UNRECOVERABLE`이며 같은 ID를 자동 재호출하지 않는다. 성공뿐 아니라 제공자 오류도 최종 receipt(retryable=false, Retry-After 없음)로 저장하므로 실패 뒤 실제 새 평가를 원하면 새 attemptId가 필요하고 새 과금 가능성이 있다. 24시간 이후 동일 ID의 복구/중복 억제는 보장하지 않는다.

사진은 요청 메모리에서만 사용하고 DO/R2에 저장하지 않는다. DO에는 sub·attemptId·payload 해시·카운터·응답만 보관하며 만료 시 조회에서 제외하고 시간별 alarm으로 정리한다. 로그에는 임의 requestId·정책/모델·HTTP 상태·소요시간·토큰 합계만 기록한다. Cloudflare 요청 기본 로그는 비활성화했다.

## 판정 평가 runner (17D)

`tools/evaluate.ts`는 운영 `judge()`/정책을 그대로 써서 PC에서 JEV를 직접 호출하는 평가 도구다. `--cap`으로 과금 호출 상한을 두고, `--confirm-paid` 없이는 계획 수만 표시한다. 결과 파일에 기록된 사례는 재실행 시 건너뛰며 결과 파일을 지우거나 새 폴더에서 돌리면 새 과금이다. holdout은 운영 임계값으로만 평가한다. 사용법과 판정 규칙은 [현장 미션 판정 검증](../android/docs/field-mission-validation.md)에 있다. 사진·결과는 Git 제외 `artifacts/phase-17d/`에만 둔다. 세트 정규화·중복 검사·라벨 검토표는 `tools/prepare_eval_set.py`(Python, `pip install -r tools/requirements-eval.txt`)로 만든다. holdout에는 라벨 검토 기록(`labelReview.method`: 사람 `human` 또는 사용자 요청 AI 비전 검토 `ai-vision-by-user-request`)이 필요하며 AI 검토는 사람 승인으로 보고하지 않는다.

## 간판 의미 해석 API (Phase 23, `sign-meaning-v1`)

`POST /v1/signs/interpret`(multipart `interpretVersion=sign-meaning-v1`·`language`(en/ja/zh-CN/zh-TW)·`requestId`·`photo`). 인증·사진 규칙·receipt 캐시는 현장 미션과 같고, 쿼터는 별도 Durable Object 인스턴스 `interpret-v1`이다. 해시에 언어가 들어가므로 같은 ID를 다른 언어로 보내면 `409 IDEMPOTENCY_CONFLICT`다. 모델은 OpenAI `gpt-6.1-terra` 한 번 호출(출력 상한 900토큰), strict JSON schema(`status`·`korean_text`·`meaning`·`terms`·`context`)이고 서버가 상태별 형식·길이·한글 포함을 검증한다. 상태는 `READ`·`UNREADABLE`·`NO_KOREAN`이며 `READ`만 차감한다. Phase 20의 업종 분류(`taxonomy.json`)와 평가 도구는 삭제했다. 이전 APK의 `taxonomyVersion` 요청은 400이다.

- 키 등록: 루트 `.env`의 `OPENAI_API_KEY`를 `npm.cmd run deploy:dry` 뒤 `npx.cmd tsx tools/set-openai-secret.ts`로 stdin 등록한다. 다른 Secret은 건드리지 않는다. 키가 없으면 이 경로만 503이다.
- 비용: Phase 23 스모크 결과는 `android/docs/phase-reports/phase-23.md`에 적는다(입력 $1·출력 $5 / 백만 토큰 기준, 출력이 길어 Phase 20의 약 $0.003보다 늘었다).
- 스모크: `server/`에서 `npx.cmd tsx tools/sign-smoke.ts <Phase 20 manifest> --out <dir> --ids 사진ID:언어,... --cap N [--confirm-paid]`. `--confirm-paid` 없이는 계획만 출력하고, 이미 기록된 사진·언어는 다시 호출하지 않는다.

## 배포·장애 대응

대상은 `wrangler.jsonc`의 계정과 **korean-sign-study**로 고정했다. 기존 Flappy Bird 프로젝트를 사용하지 않는다. Worker 주소는 https://korean-sign-study.vanilla-flappy-bird.workers.dev 이다.

- 전체 중지: `npx.cmd tsx tools/set-operation.ts SERVICE_ENABLED false` 실행. 기존 오프라인 학습에는 영향 없음.
- 토큰 폐기: `npx.cmd tsx tools/set-operation.ts REVOKED_JTIS jti1,jti2` 실행. 기존 목록을 포함한 전체 목록을 입력한다. 대시보드에서도 동일 이름 Secret으로 변경할 수 있다. 일반 배포 후에도 폐기 토큰 403과 비활성 503 유지 여부를 확인한다. 폐기 목록을 비울 때만 값 `-`를 쓴다.
- 키 교체: `.env`/`.dev.vars` 변경 → configure-secrets 도구 → 필요 시 새 토큰 발급. 키를 바꿔도 sub quota는 유지.
- 정상 서버로 롤백: `wrangler deployments list`로 버전 확인 → `wrangler rollback <version-id>`. DO 마이그레이션 이전 Hello World로의 롤백은 DO 바인딩/마이그레이션 제약이 있으므로 보장하지 않는다. 최초 서버 배포에 문제가 생기면 우선 SERVICE_ENABLED Secret을 false로 변경해 비활성화한다. 저장소 namespace 삭제로 되돌리지 않는다.
- JEV 402 → 503 BUDGET_EXHAUSTED. 사용자에게 충전을 요구하지 않는다. 운영자가 제공자 콘솔에서 확인한다.

2026-10-27 확인: [Cloudflare 공식 요금](https://developers.cloudflare.com/durable-objects/platform/pricing/)상 SQLite DO는 Workers Free에도 제공된다. 무료 한도 초과 시 오류가 나며, 유료 계정은 초과 사용 요금이 발생할 수 있다. 실제 계정의 청구 플랜/금액은 청구 대시보드가 기준이다.

[TypeSafe 데이터 처리 안내](https://help.typesafe.ai/articles/5974925716-how-is-submitted-data-used-or-retained)는 요청/응답으로 Jev를 학습하지 않는다고 밝히지만 서비스 제공·과금·남용 방지·telemetry 처리는 가능하며 보관 기간은 계약/ZDR 조건에 따른다. [개인정보 정책](https://typesafe.ai/legal/privacy-policy)도 적용된다. 우리 서버의 사진 미보관을 외부 제공자 무보관으로 표현하지 않는다. Android 첫 전송 동의에 외부 전송을 명시해야 한다.

## Phase 21: 공유 AI 스캔 장부 (2026-10-28 배포)

- 모든 AI·잔액·광고 요청에 Bearer 토큰과 `X-Installation-Id`(UUID v4)가 필요하다. 없거나 잘못되면 400 `INSTALLATION_REQUIRED`다. 토큰 발급의 sub는 시험자마다 명시하며 기본값이 없다. 재발급은 같은 시험자의 sub를 유지한다.
- 크레딧 주체는 SHA-256(sub+":"+소문자 설치 ID)의 앞 32자, 비용 안전 한도는 sub다. 설치 ID는 클라이언트 값이라 위조할 수 있으며, 실제 비용은 sub별 기존 한도로 제한한다. 계정/무결성 검증은 아직 없다.
- `credits-v1` DO 장부는 해석·미션 공유: 무료 하루 3회(KST 자정), ad·demo 보상은 이월. 무료→ad→demo 순서이며 demo는 `ADS_MODE=demo`에서만 사용한다. 공개 운영 잔액에는 demo가 포함되지 않는다.
- `GET /v1/credits`: `dailyFreeRemaining`, `dailyFreeLimit`, `rewardCredits`, `resetsAt`(다음 KST 자정 ISO), `adsMode`.
- 저장된 요청 결과를 먼저 조회한다. 신규 요청은 크레딧 예약→안전 한도→API→확정/복구→결과 저장이다. 잔액 부족은 402 `CREDITS_EXHAUSTED`와 balance를 반환하며 attempt를 만들지 않아 보상 뒤 같은 ID로 재시도할 수 있다.
- 해석 READ와 미션 MATCH/NO_MATCH만 차감한다. 해석의 UNREADABLE·NO_KOREAN, 미션의 근거 부족·신뢰도 미달, 오류는 복구한다. 실패 receipt는 기존대로 terminal이다.
- `POST /v1/credits/ads/start`는 grantId·minWatchSeconds=5·demo=true를 반환한다. `/ads/complete`는 JSON `{ "grantId": "..." }`를 받고 5초 뒤 완료 시 demo +1을 한 번 지급한다. 이 경로는 demo 모드 외에는 404다. 5초 대기는 실제 광고 시청 증명이 아니며 발표용이다. 최근 미완료 grant 5개만 보관하고 보상을 이미 지급한 멱등 기록은 유지한다.
- 정산 RPC 실패 때도 이미 받은 모델 결과 receipt를 보존한다. 첫 응답은 503일 수 있으나 같은 ID로 모델 재호출 없이 결과를 회수한다. 정산 응답 유실은 적용 여부를 단정할 수 없어 로그 `creditSettlementFailed`만 남기며, 미확정 예약은 2분 뒤 복구된다.
- ADS_MODE=demo로 배포했다(버전50e578c0-f672-4cbb-bb1a-522c9b1c58ec). Phase21 APK는 설치 ID·잔액/소진/데모 광고 UI를 연결했다. 실제 HTTP24요청(AI6호출)으로 정상차감·미차감·소진·보상·동일ID재시도·캐시반환을 검증했다. 실제 광고SDK·결제와 실기기 확인은 별도다.
