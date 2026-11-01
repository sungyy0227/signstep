# Codex 인계 — Phase 21(AI 스캔 횟수·데모 광고·미션 셔플 덱·중국어)부터

> 작성: 2026-10-28, Claude. 사용자와의 대화·보고는 **한국어로만** 한다. 먼저 [AGENTS.md](AGENTS.md)를 읽고 이 문서를 읽는다.

## 최신 재개 상태 — Codex 2026-10-28

사용자 요청으로 21A~H 기술 구현·배포·자동 검증을 진행했다. 완료 범위/실행 로그/QA APK는 [Phase21 보고서](android/docs/phase-reports/phase-21.md)와 AGENTS 현재 상태를 먼저 확인한다. 아래는 구현 전 작성한 인계의 역사적 기준이며 A부터 다시 구현하지 않는다. 미커밋 변경을 보존한다. 사람 일본어·중국어 감수, 실기기/TalkBack, 시험자 관찰, P20 라벨 검토는 계속 남아 있다.

## 바로 시작할 때

1. 브랜치 `codex/android-phase-1`. 앱 코드의 마지막 커밋은 `e691291`(Phase 20 보고서)이고, 이 인계 문서 묶음은 그다음 `docs:` 커밋으로 올라가 있다. git remote는 없다. 푸시·main 병합은 하지 않는다.
2. 인계 문서 묶음:
   - [설계](docs/superpowers/specs/2026-10-28-ai-scan-credits-and-missions-design.md) — 확정 설계, D-1~D-7 결정과 추가 요구 4항 반영
   - [계획](docs/superpowers/plans/2026-10-28-ai-scan-credits-plan.md) — 21A~21H, 단계별 Files·Interfaces·RED·GREEN·커밋 문구
   - [PRD·SRS 17절](PRD_SRS.md) — FR-43~51, CR-01~10, AC-48~54
   - 이 문서와 `AGENTS.md` 현재 상태 갱신
3. **21A부터 계획서 체크박스 순서대로** 진행한다. 단계마다 RED → 구현 → GREEN, 그리고 기존 기능 회귀를 돈다.
4. 커밋은 사용자가 요청할 때만 한다(한국어 Conventional Commits, 계획서의 커밋 문구 사용). `.claude/`, `CLAUDE_RESUME.md`, 비밀 파일은 커밋하지 않는다.

## 사용자가 확정한 것 (바꾸지 말 것)

- **현장 미션:** 셔플 덱(한 바퀴 동안 중복 없음, 경계에서도 연속 중복 없음), 무료 다시 뽑기, 직접 고르기(무료), 현재 미션 유지(앱 재시작 포함, 명시적 변경·초기화 때만 바뀜). 미션 수는 앞으로 늘어난다.
- **AI 스캔 횟수:** 가게 해석과 미션이 공유. 일일 무료 3회, KST 00:00 서버 기준 초기화, 이월 없음.
- **광고 보상:** 1편 완료당 +1, 일일 제한 없음, 자정 초기화 없음, 유효기간·상한 없음, 중도 종료는 보상 없음. 무료를 먼저 쓴다.
- **D-1:** 크레딧은 토큰 `sub` + 설치 ID별이고, 비용 안전 한도는 `sub`별이다. 발급 도구의 `demo-device` 기본값을 없애고 시험자별 토큰을 쓴다.
- **D-2:** 해석 UNSUPPORTED는 미차감.
- **D-3:** 미션 판정 모델(`jev-1.14.0`, 임계값 0.70)·기준문·17D 평가를 그대로 쓴다. MATCH·NO_MATCH 차감, INSUFFICIENT 미차감.
- **D-4:** 안전 한도(`sub`당 분당 6·하루 100, 전체 하루 500, 동시 3)는 유지하고 KST로 통일. 저장된 결과 재반환은 세지 않는다.
- **D-5:** 학습 초기화는 서버 크레딧·설치 ID를 지우지 않고, 기기 현재 미션·덱만 지운다.
- **D-6:** 멤버십 버튼·가격 UI는 만들지 않는다.
- **D-7:** 데모 광고 5초. `ADS_MODE=demo` 환경에서만 열고, 데모 보상(`demo`)을 운영 보상(`ad`)과 분리한다. 중복 지급을 막는다.
- **추가 요구:**
  - 기존 요청 ID 조회를 먼저 해서 잔액 0이어도 저장된 결과를 재반환한다.
  - 잔액 부족 거절은 기록을 남기지 않아 보상 뒤 재시도할 수 있다.
  - 무료 예약에 KST 날짜를 기록하고, 그 날짜만 되돌린다.
  - 2분 만료 뒤 늦은 응답은 차감하지 않는다(holder 소유권과 한 방향 상태 전이).
- 확정하지 않은 수익 모델 세부(가격, 멤버십 제공량, 광고 상한, 새 한도 숫자)는 **만들지 않는다.** 대규모 리팩터링 금지.

## 코드에서 확인해 둔 사실 (설계 근거)

- **호출 기록·한도:** `server/src/quota.ts`의 `MissionQuota`(DO+SQLite). 기능별 인스턴스는 `index.ts`의 `ROUTES[path].quota`이고, 미션은 `global-v1`, 해석은 `interpret-v1`이다. 크레딧은 공유 인스턴스 `credits-v1`로 같은 클래스에 추가한다(새 바인딩 불필요, `wrangler.jsonc`의 `QUOTA`).
- **일일 버킷:** `Math.floor(now / 86400000)`로 UTC 기준이다. KST로 바꿔야 한다.
- **receipt:** 실패도 `retryable:false`인 terminal receipt로 저장한다. 같은 요청 ID는 다시 과금 호출하지 않는다.
- **판정 결과:** 미션은 `policy.ts`(MATCH/NO_MATCH/INSUFFICIENT, 신뢰도 < 0.70 → INSUFFICIENT LOW_CONFIDENCE), 해석은 `interpret.ts`(IDENTIFIED/UNSUPPORTED/INSUFFICIENT). 업스트림 타임아웃은 해석 20초, 미션 15초다.
- **토큰:** `access.ts` HMAC, `sub`는 `[a-zA-Z0-9_-]{1,64}`, 수명 ≤ 24시간. 발급은 `server/tools/issue-demo-token.ts`(지금 기본 `sub`가 `demo-device`).
- **언어:** `LanguageSelectionPolicy.SUPPORTED = ["en","ja"]`이고 태그를 언어만 남긴다(`zh-CN`→`zh`). `startsWith("ja")` 하드코딩이 `ShopTaxonomyAdapter`(2곳)와 `MissionCatalogAdapter`(1곳)에 있다. 리소스는 `values`, `values-ja`뿐이다.
- **DB:** `SignSwipeDatabase` v3(v3에서 `shop_interpretations` 추가), 스키마는 `data/schemas/.../{1,2,3}.json`. `SchemaExportTest`가 스키마 목록을 확인한다. `AtomicCommitTest.newerSchemaFileIsReportedAndKept`는 "현재 버전+1"로 바뀌어 있다.
- **초기화 연결:** `bootstrap/MissionModule.kt`의 `MissionPrivacyPort`가 토큰·임시 사진·보관한 가게를 지운다. D-5에 따라 덱 삭제를 추가하고, 설치 ID는 지우지 않는다.

## 실행·검증 명령

```powershell
# 서버 (server/)
npm test
npm run typecheck
npm run deploy:dry          # 배포 전 확인. 실제 deploy는 사용자 확인 후
# 앱 (android/)
.\gradlew.bat :domain:check :data:check :app:check :app:assembleDebug
.\gradlew.bat :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=<FQCN>"
.\tools\verify-package.ps1 -Apk app\build\outputs\apk\debug\app-debug.apk
```

- **마지막 기준선(2026-10-28):** JVM 334·0, API 26 app 계측 92·0(건너뜀 2), data 계측 46·0. 서버 테스트는 Phase 20 기준 138·0.
- **에뮬레이터:** 한 번에 하나만 띄운다(AVD `SignSwipe_API26`, `SignSwipe_API37`). 계측이 도중에 `device offline`으로 끊기면 에뮬레이터를 다시 켜고 재실행한다.
- **계측 실행은 앱을 지운다.** 실제 앱 확인 전에는 다시 설치하고 첫 안내·토큰 입력을 다시 해야 한다.
- 화면 확인용 임시 캡처 테스트는 쓰고 나서 지운다. 출력 경로는 `getExternalFilesDir`, `-Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true`, `adb pull`.

## 알려진 함정

- **API 37 Espresso 멈춤:** `LocaleRecreationTest.photoViewerAndSummaryUndoSurviveTheChange`. 앱 결함이 아니다. API 33/26에서 확인한다([known-issues](android/docs/known-issues.md)).
- **PowerShell 5.1:** 네이티브 명령의 stderr를 `2>&1`로 받지 않는다. Git Bash에서 adb `/sdcard` 경로를 쓸 때는 `MSYS_NO_PATHCONV=1`을 붙인다.
- **줄 끝:** 기존 파일 대부분이 CRLF다. 바꿀 때 기존 줄 끝을 유지한다.
- **Compose 투명도 버그:** Android 8에서 `clip→background→alpha(enabled)` 순서는 enabled가 바뀌면 배경이 사라진다. 새 버튼은 `PillButton`(색으로 흐리게)을 쓰거나 alpha를 맨 바깥에 둔다(`ButtonPaintTest`).
- **비밀값:** 루트 `.env`, `server/.dev.vars`, `server/*.secret`의 내용을 출력·문서화·커밋하지 않는다. `configure-secrets`를 다시 실행하지 않는다. node 프로세스를 일괄 종료하지 않는다.
- **번역 상태:** 일본어·중국어 문구는 draft다. `localization-review.csv`를 approved로 바꾸거나 감수자를 만들어내지 않는다. 문자열을 바꾸면 그 파일의 해시만 갱신한다.

## 사람만 할 수 있는 남은 일 (완료로 적지 말 것)

- P17 일본어 감수, 신규 중국어 감수
- 실기기 통합·TalkBack
- P18 시험자 5명 관찰
- Phase 20 평가 라벨 사람 검토
