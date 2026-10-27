# Claude 인계 — Phase 17D부터 이어서 작업

작성 기준: 2026-10-27 작업 종료 상태. 이 문서는 기존 요구사항과 보고서를 연결하는 재개 안내이며 PRD·SRS의 완료 기준을 변경하지 않는다. 이번 인계 작성에서는 테스트·API 호출·배포를 다시 실행하지 않았다.

## 바로 시작할 때

1. 저장소 루트 `AGENTS.md`를 먼저 읽고 한국어로 소통한다.
2. 현재 작업 폴더와 `git status --short`, `git diff`, 브랜치를 확인한다. **미커밋·미추적 파일이 정상적인 작업 산출물이다. 삭제하거나 HEAD로 되돌리지 않는다.**
3. 아래 문서를 읽고 **17D T6**부터 진행한다. P17/17C를 처음부터 재구현하지 않는다.
4. 토큰 만료·Worker 상태·실기기 연결 유무를 확인한다. 유효한 토큰과 필요한 사용자 입력을 준비하는 동안 평가 runner/fixture 테스트 등 독립 작업을 진행한다.
5. 실제 사진의 정답 라벨은 사용자에게 사전 검토받는다. 실제 휴대폰이 없으면 가능한 자동 작업을 진행하고 실기기 검증은 미수행으로 남긴다.

작업 폴더:

```text
C:\Users\sungy\Desktop\컴공\3-2\생성형AI와서비스개발\korea study
```

인계 시 확인한 브랜치는 `codex/android-phase-1`, HEAD는 `5596ee8` (`feat: 현장 미션 JEV 중계 Worker 구현`)이다. **P17 일본어/감수 검사 코드와 P17C 앱 코드는 작업 디렉터리에 있으며 아직 커밋되지 않았다.** 새 checkout에는 이 작업이 자동으로 포함되지 않는다. `.claude/` 등 기존 파일도 임의 정리하지 않는다. 사용자는 이 대화에서 필요한 중간 커밋을 허용했지만 push/merge는 요청하지 않았다. 커밋 시 변경 범위와 비밀 파일 제외를 확인하고 한국어 Conventional Commits를 사용한다.

## 먼저 읽을 문서

- [AGENTS.md](AGENTS.md): 공통 규칙·Android 함정.
- [PRD·SRS](PRD_SRS.md): 최종 요구사항, 특히 15절 FR-31~36/FM-01~12/AC-33~40.
- [기본 구현 설계](docs/superpowers/specs/2026-10-20-android-implementation-design.md), [전체 Phase 계획](docs/superpowers/plans/2026-10-20-android-implementation-plan.md).
- [현장 미션 설계](docs/superpowers/specs/2026-10-27-field-mission-design.md): 계약과 **6절 판정 검증·완료 경계**.
- [17B~D 구현 계획](docs/superpowers/plans/2026-10-27-field-mission-plan.md): **17D T6** 체크리스트.
- [17B 보고서](android/docs/phase-reports/phase-17b.md), [17C 보고서](android/docs/phase-reports/phase-17c.md): 검증한 범위와 미확인 경계.
- [Android README](android/README.md), [서버 운영법](server/README.md).

## 앱의 의도와 구현 상태

한글을 대략 읽는 한국 방문자를 위한 간판 학습 앱이다. 실제 개발 대상은 `android/`의 Kotlin 앱이며 루트 HTML 프로토타입은 이번 작업 대상이 아니다.

기본 간판 사진 스와이프 학습에 퀴즈·학습 달력이 있다. 신규 현장 미션은 상황형 질문을 보고 사용자가 실제 매장을 촬영하면 이미지 전체를 JEV에 보내 업종/상황의 일치를 판단한다. 간판에 목표 단어가 직접 없어도 화로·메뉴·매장 모습 등의 단서로 판단하려는 기능이다. OCR 문자열 일치 기능으로 축소하지 않는다. 근거가 부족한 사진은 X 대신 보류한다.

| 단계 | 상태 |
| --- | --- |
| 1~16 | 완료 |
| 17 | 일본어 초안·코드·기술 검증 완료, 독립 사람 감수 대기 |
| 17B | TypeScript Cloudflare Worker 구현·배포·서버 실호출 확인 |
| 17C | Android 촬영·전처리·HTTP·결과·달력 구현/자동 검증 완료, 수동 TalkBack 확인 대기 |
| 17D | 미착수. 이번에 시작할 범위 |
| 18/19 | 미착수. 선행 완료 gate 충족 후 진행 |

17C에서 구현한 것:

- 카페/빵집/고깃집/약국/한복대여 5미션, 영어·일본어 상황형 초안.
- 외부 카메라/FileProvider, EXIF 1~8 보정, 메타데이터 제거, JPEG 전처리·미리보기·전송 동의.
- MATCH/NO_MATCH/INSUFFICIENT와 통신·접근·quota 오류 분리. MATCH/NO_MATCH의 저장 성공만 학습일에 포함.
- Room v1→v2 보존 migration, attemptId 중복 방지, 기존 학습일과 합산, Reset epoch로 늦은 결과 차단.
- 재시도 시 attemptId/사진 바이트 유지, 저장 재시도는 외부 재호출 없음, 재생성 후 실패/대기 시간 복원.
- Demo access 토큰 입력/삭제 및 Keystore 암호화 저장. JEV 키는 앱에 없음.

주요 코드 위치: `android/app/src/main/kotlin/com/koreansignswipe/ui/mission/`, `platform/mission/`, `bootstrap/MissionModule.kt`; `android/data/src/main/kotlin/com/koreansignswipe/data/mission/`, `storage/MissionAttempt*`, `storage/SignSwipeDatabase.kt`; `android/domain/src/main/kotlin/com/koreansignswipe/domain/port/Mission*`, `StudyActivityPort.kt`; `android/data/src/main/assets/missions/`. 목록/촬영/결과 Composable은 계획의 개별 파일 대신 `MissionScreen.kt` 안에 별도 함수로 있다.

## 17D 실행 순서·산출물

### 1. 평가 runner를 TDD로 준비

- `server/tools/evaluate.ts`, 비민감 평가 스키마/fixture·테스트를 만든다.
- 정책 경계, 결과 집계, 오류/보류를 정답으로 세지 않기, 토큰 비용 환산을 RED→GREEN으로 검증한다.
- API 호출 상한을 먼저 설정한다. 새 attemptId 평가/재실행에는 새 과금 가능성이 있음을 기록한다. 실제 잔액은 현재 확인 전 단정하지 않는다.
- 사진·개별 API 결과는 Git 제외 `artifacts/phase-17d/`에 두고 비밀/원본 요청을 로그에 남기지 않는다.

### 2. 새 사진과 사전 라벨

- 기존 파일럿과 별개의 **한국 현장 사진 최소 30장**, 정답/오답/근거 부족 각 10장.
- 목표 단어 없이 주변 단서로 판단하는 사례 최소 5장, 정육점/고깃집 경계 사례 포함.
- 정상 촬영 안내를 따른 사진과 일부만 찍은 사진을 구분한다. 같은 점포의 변형을 개발/최종 평가 세트에 나누어 넣지 않는다.
- **모델 결과를 보기 전에 사용자에게 라벨을 검토받는다.** AI 자체 라벨을 사용자 승인으로 기록하지 않는다.
- 임계값/프롬프트는 개발 세트에서 정하고 고정한 후 새 홀드아웃으로 평가한다. 기존 탐색에서 0.9를 골랐던 표본을 독립 평가라고 재사용하지 않는다.

현재 설계의 제안 합격선: 명백한 오답의 MATCH 승인 **0건**, 정상 정답 10장 중 **8장 이상 승인**, 근거 부족 10장 중 **8장 이상 보류**. 보류율·오답 승인·지연·비용과 표본 한계를 함께 보고한다. 미달이면 정책/범위를 보정하고 새 홀드아웃으로 재평가한다. 수치를 임의로 완화해 완료 처리하지 않는다.

### 3. 실제 휴대폰 통합·남은 접근성 확인

- 홈 → Field missions → 미션 선택 → Demo access에 유효 토큰 입력 → 촬영 → 미리보기/외부 전송 동의 → 판정 → 달력 기록.
- **Android 실제 기기→배포 Worker→JEV**에서 정답/오답/보류를 확인한다. PC API 호출과 에뮬레이터 fixture 검사는 이 증거를 대체하지 않는다.
- 외부 카메라 앱/URI 반환, 취소·회전·언어 변경·이탈, 오프라인·timeout·접근 만료·저장 실패·재시도·Reset을 확인한다.
- 수동 TalkBack 음성 탐색 확인을 마무리한다. 200% 글자/semantics 자동 검사는 이미 있지만 실제 음성 탐색은 아직 없다.
- 정상/실패 경로 동영상에 키·토큰·개인정보를 노출하지 않는다. 사용자 촬영 사진과 인터넷 다운로드 사진의 결과를 구분한다.

### 4. 회귀·보고서·인계 갱신

- 기존 스와이프/퀴즈/달력 오프라인 동작, 전체 check/debug 빌드와 변경 관련 계측을 실행한다.
- `android/docs/field-mission-validation.md`, `android/docs/phase-reports/phase-17d.md`를 작성한다. 요구 ID↔테스트, RED/GREEN, 실제 과금 결과, 미수행/남은 일을 기록한다.
- `server/README.md`의 한도/토큰 발급·폐기/Secret 교체/비활성화/롤백 운영법을 확인·보완한다.
- 계획 두 개, Android README, AGENTS 진행 상태를 실제 증거대로 갱신한다.

## 서버·접근 정보 (비밀 값 없음)

- Worker: `https://korean-sign-study.vanilla-flappy-bird.workers.dev`
- 상태: `GET /health`; 평가: `POST /v1/missions/evaluate`.
- Bearer 데모 토큰 + multipart `missionId`, `missionVersion`, `attemptId`, `photo`.
- ID: `cafe`, `bakery`, `bbq`, `pharmacy`, `hanbok-rental`; `missions-v1`.
- 모델 `jev-1.14.0`, 정책 `field-v1-draft`, confidence 0.90은 **임시값**. 변경 시 앱의 정책/모델 응답 검사도 함께 대조한다.
- 사진 baseline JPEG ≤2MiB, 각 변 280~1280px, APP1~15 메타데이터 제거. 전체 요청 ≤3MiB.
- 동일 sub+attemptId+payload의 receipt는 24시간 재사용. terminal 오류 후 새 평가는 새 ID가 필요하다. 같은 ID에 다른 사진을 보내지 않는다.
- sub별 이동 60초 6회/UTC 일 100회, 전체 UTC 일 500회, 동시 3회. 평가 runner는 이 제한을 지킨다.
- 민감 파일 위치만 안내: 루트 `.env`, `server/.dev.vars`, `server/demo-token.secret` (Git 제외). 내용을 채팅/문서/로그로 출력하지 않는다.
- 토큰 유효기간 최대 24시간이므로 재개 시 만료 확인. 필요하면 **같은 sub**로 새 파일에 재발급한다. 기존 파일 덮어쓰기는 발급 도구가 거절한다.

`server/`에서:

```powershell
npm.cmd run token -- demo-device demo-token-next.secret 24
```

위 명령의 새 파일명은 예시이며 사용 전 비존재와 Git ignore 적용을 확인한다. 토큰 갱신 때문에 서명 키를 재생성하거나 `configure-secrets.ts`를 불필요하게 재실행하지 않는다. Wrangler 인증/대상 계정을 먼저 확인하고 기존 Flappy Bird Worker를 변경하지 않는다. 배포는 변경이 필요할 때만 해당 프로젝트 절차를 따른다.

## 직전 검증 증거와 재실행 명령

아래 수치는 **17C 당시 결과**이며 이번 문서 작성 중 재시험한 결과가 아니다. 상세 로그는 `artifacts/phase-17c/`, 이전 것은 `artifacts/phase-17b/`에 있다.

- JVM 309, 실패 0 (domain 110/data 50/app 149); check/Lint/assembleDebug 통과.
- API 26 data 전체 41, 실패 0. app 전체 79, 실패 0, 기존 조건부 skip 2. 최종 미션 화면 보정 후 관련 5, 실패 0.
- API 33 미션 data 8/app 5, 실패 0.
- APK secret scan에서 로컬 비밀 값 5개와 일치 0. 이는 당시 APK 검사다.
- 17B 서버 로컬 테스트 51 통과. 배포 서버 사진 3종 및 중복 캐시 확인. **17C에서는 실제 JEV 과금 호출을 하지 않았다.**

`server/`에서:

```powershell
npm.cmd test
npm.cmd run typecheck
npm.cmd run deploy:dry
```

`android/`에서 (Gradle은 **직렬로** 실행):

```powershell
.\gradlew.bat :domain:check :data:check :app:check :app:assembleDebug
.\gradlew.bat :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest
.\gradlew.bat :data:pixelApi33DebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.package=com.koreansignswipe.data.mission
.\gradlew.bat :app:pixelApi33DebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.package=com.koreansignswipe.mission
```

연결 기기 검사는 대상 기기를 먼저 확인한다. 에뮬레이터는 한 번에 하나만 사용하고 API 26 기기를 종료한 뒤 관리 기기 API 33을 실행한다. SDK는 `C:\Users\sungy\AppData\Local\Android\Sdk`, APK는 `android/app/build/outputs/apk/debug/app-debug.apk`다.

재발 방지 사항:

- Gradle 동시 실행은 Windows classes.jar 잠금을 일으켰다. 환경 오류를 기능 RED로 세지 않는다.
- API 33 관리 기기의 첫 APK 설치 전 연결 timeout은 코드 변경 없이 재실행하여 통과했다. 같은 증상은 설치/UTP 로그부터 확인한다.
- API 37 Espresso locale 멈춤과 AppCompat 언어 보존 관련 함정은 AGENTS 참고. 테스트 수를 맞추려고 skip하지 않는다.
- 취소/기한 만료된 큐 HTTP 요청의 후속 전송과 앱 시작 시 임시 사진 정리 누락을 17C에서 보정했다. 관련 회귀 테스트를 유지한다.
- 프로세스 복원 시 사진을 재압축하면 같은 attemptId의 payload가 바뀐다. 정규화 완료 바이트를 그대로 읽는 동작을 유지한다.

## 완료를 막는 실제 조건

P17 독립 사람 감수는 아직 없다. `android/docs/localization-review.csv`의 draft를 AI가 approved로 바꾸거나 reviewer/승인 날짜를 만들어내지 않는다. 신규 미션 en/ja도 감수 대상이다. P18은 P17 감수와 P17B~D 완료 후에 진행하며, 시험자 총 5명·영어/일본어 각 2명 이상 관찰이 필요하다. 사용자 확인이나 기기가 없으면 그 항목만 미완료로 적고 가능한 독립 작업을 계속한다.

이번 단계에서 HTML 수정, 50표현 이미지 확장, production 서명, Play 업로드는 하지 않는다. 사용자가 보고한 17C 소요시간은 39분 20초였고 17D에 제시한 40~70분 자동 작업/실기기 포함 1~2시간은 추정치일 뿐 완료 기준이나 시간 보장이 아니다.
