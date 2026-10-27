# 현장 미션·JEV 중계 추가 설계

기준일: 2026-10-27. 상태: Phase 17B 서버 구현·배포·실호출 검증 완료, Android 17C/독립 평가 17D 미착수. 최종 제품 기준은 [PRD·SRS 15절](../../../PRD_SRS.md#15-현장-미션-추가-요구사항)이다. 기존 Android 설계의 모듈·DI·TDD·현지화 규칙을 유지한다.

## 1. 결정과 작성자 기본안

- 사용자 합의: 상황을 보고 실제 장소를 촬영한다. 정확한 단어 일치가 아니라 간판·메뉴·시설을 종합한 의미 적합성을 판정한다. JEV에 이미지와 텍스트를 함께 보낸다. 촬영 안내와 신뢰도 보류를 적용한다.
- 구조: Android → TypeScript Worker → JEV. 기존 `korean-sign-study` Worker를 Wrangler로 갱신한다. URL은 `https://korean-sign-study.vanilla-flappy-bird.workers.dev`다. 기본 fetch 핸들러를 사용하며 Express/Django/Spring은 추가하지 않는다.
- 작성자 기본안(사용자가 개별 확정한 값 아님): 초기 5미션은 카페·빵집·고깃집·약국·한복대여다. 기존 표현 ID와 연결 가능 여부를 착수 시 확인하고 없는 표현을 임의 생성하지 않는다. 미션은 별도 안정 ID를 갖는다.
- 작성자 기본안: 정답·오답으로 확정된 시도만 달력·하루 목표에 1회 반영하고 기억 단계·복습일·기존 정답률에는 반영하지 않는다. AI 판정 이력은 별도 저장한다. 근거 부족·통신 오류는 학습 오답이 아니다.
- 임시값: `confidenceThreshold=0.90`, `model=jev-1.14.0`. 새 사진 검증 후 policyVersion을 올려 확정한다. confidence를 정답 확률로 표시하지 않는다.
- 범위 제외: 갤러리 선택, GPS/방문 인증, 지도, 사용자 계정, 대화형 AI, 서버 사진 보관, 앱 내 결제, 신규 배지/랭킹. 카메라 촬영이 실제 방문을 증명한다고 주장하지 않는다.

## 2. 화면·상태 계약

기존 Learn 탭 홈에 `Field missions` / `街で探す` 진입 버튼을 추가한다. 기존 세션 Continue를 대체하지 않는다. 다음 en/ja 문구는 작성 초안이며 일본어 독립 감수 대상에 추가한다.

| 화면 | 내용·문구·조건 |
| --- | --- |
| SC-14 미션 목록 | 제목 `Field missions` / `街で探す`, `Internet required` / `インターネット接続が必要です`. 5개 상황을 선택. 목록은 로컬에서도 열리며 제출만 온라인이다. 비어 있으면 `No missions available` / `利用できるミッションがありません`. |
| SC-15 미션·촬영 | 영어/일본어 상황만 먼저 표시하며 정답 한국어 업종은 숨긴다. `Take photo` / `写真を撮る`. 안내: `Include the whole sign. If the shop type is unclear, include the entrance or menu too.` / `看板全体を写してください。店の種類が分かりにくい場合は、入口やメニューも入れてください。`. 첫 전송 전 사진이 외부 AI 서비스로 전송된다는 설명과 `Continue` / `続ける`, `Cancel` / `キャンセル`. 동의 전 자동 전송 금지. |
| SC-16 미리보기·판정 | 전체 사진을 자르지 않고 맞춤 표시. `Retake` / `撮り直す`, `Check answer` / `判定する`. 파일이 준비되고 전송 중이 아닐 때만 제출 가능. `Checking…` / `判定中…`에는 중복 제출 비활성. |
| SC-17 결과 | MATCH: `Correct` / `正解`, NO_MATCH: `Not a match` / `条件に合いません`, INSUFFICIENT: `Not enough evidence` / `判断材料が足りません`. 확정 판정 뒤 한국어 목표 표현과 의미를 표시. 보류 때는 정답 공개 대신 `Include the entrance or menu and try again.` / `入口やメニューも入れて、もう一度撮影してください。`. `Try another mission` / `別のミッションへ`, `Retake` / `撮り直す`, `Back to missions` / `一覧へ`. |

오류 UI: 오프라인 `Connect to the internet and try again` / `インターネットに接続して再試行してください`; 시간 초과/서버 실패 `Could not check this photo` / `写真を判定できませんでした`; 제한 `Too many attempts. Try again later` / `しばらくしてから再試行してください`; 접근 만료 `Demo access expired` / `デモの利用期限が切れました`; 저장 실패 `Could not save the result` / `結果を保存できませんでした`. 실패는 X로 표시하지 않는다. 재시도 버튼은 `Retry` / `再試行`이며 서버 Retry-After 동안 비활성이다.

카메라는 ActivityResultContracts.TakePicture + FileProvider + 외부 카메라 앱을 기본안으로 한다. 촬영 앱 부재·사용자 취소·URI 권한 실패를 별도 처리한다. 앱 자체 CAMERA 권한을 불필요하게 요구하지 않는다. CameraX로 바꾸면 권한 거부/영구 거부 경로를 별도 명세한다.

상태: Idle → Capturing → Preview → Uploading → Result 또는 Error. 회전/언어 변경에서 missionId·attemptId·사진 URI·표시 결과 유지. 프로세스 종료 후 자동 업로드하지 않고 미리보기/수동 재시도로 복귀한다. 제출 중 뒤로가기는 취소/이탈 확인; 이미 시작한 외부 과금 취소를 보장하지 않는다. 이탈·새 사진·Reset 이전 generation의 늦은 응답은 무시한다. 사진은 앱 전용 임시 공간, 갤러리 저장 없음. 미션 이탈/결과 종료/Reset 시 삭제하고 비정상 종료 잔여 파일은 24시간 내 다음 실행 시 정리한다.

## 3. API 계약 v1

`GET /health`는 상태/서비스 버전만 반환한다. 키·잔액·상세 설정·예외 stack은 노출하지 않는다.

`POST /v1/missions/evaluate`: HTTPS, `Authorization: Bearer <short-lived-demo-token>`, `Content-Type: multipart/form-data`.

| 필드 | 계약 |
| --- | --- |
| missionId | 서버 allowlist ID. 클라이언트가 정답·프롬프트·임계값·모델을 정하지 않는다. |
| missionVersion | 앱의 번들 미션 버전. 서버와 불일치하면 409 MISSION_VERSION_MISMATCH. |
| attemptId | UUID. 같은 사진·같은 미션의 재시도에서 유지. 새 촬영은 새 ID. |
| photo | 정규화된 baseline JPEG, 최대 2 MiB. 전체 요청 최대 3 MiB. |

성공 예:

```json
{"attemptId":"<uuid>","missionId":"pharmacy","verdict":"INSUFFICIENT","reasonCode":"LOW_CONFIDENCE","policyVersion":"field-v1-draft","modelVersion":"jev-1.14.0"}
```

verdict는 MATCH / NO_MATCH / INSUFFICIENT. reasonCode는 MATCHED / NOT_MATCHED / LOW_CONFIDENCE / NOT_ENOUGH_EVIDENCE. 앱은 서버 결과를 다시 채점하지 않는다. 신뢰도·확률 원문은 사용자 UI에 표시하지 않는다. 선택지 밖 값, 누락된 confidence, NaN/범위 밖 값, 모델 버전 불일치는 502 INVALID_UPSTREAM_RESPONSE다. `INSUFFICIENT` 선택은 confidence와 무관하게 보류; 나머지는 confidence >= 임계값일 때만 확정한다.

오류: 400 INVALID_REQUEST, 401 ACCESS_REQUIRED, 403 ACCESS_EXPIRED, 404 UNKNOWN_MISSION, 409 IDEMPOTENCY_CONFLICT 또는 IN_PROGRESS/결과 복구 불가, 413 IMAGE_TOO_LARGE, 415 UNSUPPORTED_IMAGE, 422 INVALID_IMAGE_DIMENSIONS, 429 RATE_LIMITED, 502 UPSTREAM_ERROR, 503 SERVICE_UNAVAILABLE/BUDGET_EXHAUSTED, 504 UPSTREAM_TIMEOUT. 본문은 `{error:{code,retryable},attemptId?}`만 허용한다. JEV 402는 503으로 변환하며 사용자에게 충전을 요구하지 않는다. JEV 429는 어댑터에서 제한된 Retry-After로 해석하지만 외부 호출 후 저장되는 모든 오류 receipt는 retryable=false, Retry-After 없음으로 반환한다. 같은 ID의 자동 재과금을 막기 위한 계약이며 실제 새 평가에는 새 attemptId가 필요하다. 서버 quota 제한과 IN_PROGRESS는 같은 ID 재시도를 허용한다. 서버 자동 재시도 없음; 타임아웃은 15초, 앱 요청 상한은 25초를 초기값으로 검증한다.

Android가 EXIF 방향을 실제 픽셀에 적용하고 긴 변 1280px 이하로 축소한다. 짧은 변이 280px 미만이면 비율을 왜곡하지 않고 여백을 추가한다. metadata 제거·quality 90에서 2 MiB 이하인지 확인한다. 과도하게 좁은/저품질 사진은 재촬영을 안내한다. Worker는 바이트 수·magic bytes·baseline 프레임·각 변 280~1280px·세그먼트/스캔 종료 구조를 검증하며 MIME만 신뢰하지 않는다. APP1~15/주석 메타데이터는 거절하고 APP0/JFIF는 허용한다. 픽셀 전체 디코딩은 하지 않아 entropy 손상은 제공자 오류로 처리될 수 있으며 오답으로 바꾸지 않는다. 현재 JEV 규격은 각 변 280~1568px이며 변경 시 계약·테스트를 같이 갱신한다.

## 4. 서버 운영·비용·중복 보호

`server/`에 독립 npm 프로젝트. JEV 키는 Cloudflare `JEV_API_KEY` Secret, 토큰 서명 키는 `DEMO_SIGNING_KEY` Secret. `SERVICE_ENABLED`와 `REVOKED_JTIS`도 Secret으로 관리하여 코드 재배포가 운영 중단/폐기 목록을 덮어쓰지 않게 한다. 활성 Secret 미설정은 비활성이다. .env는 로컬 개발 전용이고 APK·번들·로그·Git에 포함하지 않는다. Cloudflare 배포 인증과 JEV 키는 별개다. Wrangler 계정/Worker 이름 확인 후 기존 Worker에 배포한다. 기존 Flappy Bird 프로젝트는 수정하지 않는다.

작성자 기본안: 발표용 운영자 도구가 만료 최대 24시간의 서명된 토큰(sub, exp, jti)을 발급하고 별도 데모 설정 화면에서 사용자가 입력한다. APK에 공용 비밀 토큰을 박아 넣지 않는다. 일반 사용자 계정 서비스로 확장하지 않는다. 토큰도 복사 가능하므로 인증만으로 비용을 보호하지 않는다. 만료·폐기·기기 내 저장/초기화 정책을 테스트한다.

전역 Durable Object 한 개로 원자적 quota·attempt receipt를 관리한다(사진 DB 아님). 초기 제한: sub별 이동 60초 6회, 일 100회; 전체 일 500회, 동시 JEV 요청 3회. 날짜는 UTC 서버 기준으로 제한 계산, 학습 달력 날짜와 분리. 실제 Cloudflare 플랜의 Durable Object 제공·요금·Wrangler binding 호환성을 17B 착수 시 확인한다. 구현 불가하면 공개 무제한 API로 배포하지 말고 대안을 문서화한다.

`sub + attemptId`별 missionVersion·사진 SHA-256을 저장한다. 요청 선점/한도 예약은 외부 호출 전에 원자적으로 수행. 같은 payload의 완료 요청은 24시간 저장한 판정 receipt로 응답하며 추가 JEV 호출 없음. 같은 ID의 다른 payload는 409. 진행 중 중복도 409+Retry-After. 외부 응답 후 receipt 기록 전에 서버가 죽은 경우 재과금 없는 exactly-once는 보장할 수 없으므로 미확정 attempt를 자동 재호출하지 않고 복구 불가로 표시한다. 새 ID로 재시도하면 새 호출임을 안내한다. 24시간 지난 ID는 복구 보장 밖이다.

실행 로그에는 request ID·정책/모델 버전·결과 상태·소요시간·토큰 합계만 남긴다. 이미지/base64/Authorization/원본 프롬프트/개인정보를 출력하지 않는다. 서버는 사진 영구 저장·R2 업로드 없음. 외부 제공자의 보관 정책은 별개이며 첫 전송 안내와 개인정보 문서에서 실제 조건 확인 후 설명한다. Cloudflare 비용과 JEV 비용은 별도로 기록한다.

## 5. Android 모듈·저장 계약

domain: `FieldMission`, `MissionAttempt`, `MissionVerdict`, `MissionJudgePort`, `MissionAttemptStore`; Android URI/HTTP DTO를 코어에 전달하지 않는다. data: HTTP·촬영 파일 정규화·Room 어댑터. app: SC-14~17 Compose, ViewModel, 카메라 launcher, Hilt 조립. 현장 미션 상태는 스와이프 세션/pending/Undo와 분리한다.

`MissionJudgePort.evaluate(missionId, missionVersion, attemptId, PhotoPayload): MissionEvaluationResult`; `MissionAttemptStore.commitOnce(result, localDate): CommitResult`. PhotoPayload는 정규화 바이트와 MIME/해시이며 코어에 Android Context를 넣지 않는다.

Room `MissionAttemptEntity`는 attemptId unique, missionId/version, verdict, model/policyVersion, completedAt, localDate를 보관한다. 언어·사진·토큰은 넣지 않는다. 로컬 저장 성공을 완료 기준으로 하며 결과 저장 실패 때 이미 받은 결과만 재저장한다(다시 JEV 호출하지 않음). migration은 기존 데이터 보존. 실제 DB는 현재 v1이므로 구현 시 최신 버전 확인 후 다음 버전으로 올린다.

달력 집계는 기존 studyDays + 확정 MissionAttempt의 현지 날짜별 개수다. 단일 StudyActivity 집계 포트로 홈/달력 양쪽에 같은 결과를 공급한다. 기존 learning aggregate의 studyDays를 미션에서 직접 덮어쓰지 않는다. Reset은 미션 시도와 기존 학습 기록을 같은 Room 트랜잭션으로 제거하고 늦은 응답을 차단한다. 단어 기억 단계/정답률/복습일과 스와이프 Undo에는 미션 결과를 섞지 않는다.

## 6. 판정 검증·완료 경계

기존 2026-10-27 탐색: 실제 사진 27장+도로 도안 2개+생성 대조 1개, 60조건×3회=180 성공 요청. 실제 사진 기대값 149/162 일치, 477,705 입력 토큰, 공개 요금 환산 $0.02006361, 중앙값 0.2725초/p95 0.353초. 별도 HTTP 400 1회 후 전처리 적용. 모두 자체 라벨·PC API 실행이며 독립 평가·Android/Worker 통합 성공이 아니다. 파일럿 재사용·해외/동일 장소 중복이 있다. 0.9의 78/78 일치는 동일 표본에서 얻은 사후 결과이며 출시 정확도가 아니다.

17D에서는 별도 새 한국 현장 사진 최소 30장(정답/오답/근거 부족 각 10장), 독립 점포 중심으로 수집한다. 최소 5장은 목표 단어 없이 주변 단서로 판정하는 사례, 정육점/고깃집 경계 포함. 촬영 안내를 따른 정상 사진과 위반 사진을 구분하고 동일 점포의 변형을 개발/평가 세트로 나누지 않는다. 모델 결과를 보기 전에 사전 라벨을 검토한 뒤 모델 결과와 비교한다. 2026-10-28 사용자 결정: 사전 라벨 검토는 사람 검토 또는 사용자 요청에 따른 AI(Codex) 비전 검토로 할 수 있다. AI 비전 검토는 `labelReview.method=ai-vision-by-user-request`로 기록하며 사람 승인으로 표기하지 않는다. 모델 성능 검증(과금 평가)은 이와 별개로 남는다. threshold/프롬프트 수정은 개발 세트에서만 하고 최종 세트를 다시 튜닝에 쓰지 않는다.

작성자 제안 합격선: 최종 30장에 명백한 오답의 정답 승인 0건, 정상 정답 10장 중 8장 이상 승인, 근거 부족 10장 중 8장 이상 보류. 이는 작은 표본의 통과 기준이며 일반 정확도 보증이 아니다. 미달은 판정 정책/미션 범위 보정 후 새 홀드아웃으로 재평가. 수치 충족 전 P17D 완료로 표시하지 않는다. 실제 Android→배포 Worker→JEV로 정답/오답/보류/통신 실패 영상을 남긴다.

근거: [JEV 이미지 규격](https://docs.typesafe.ai/images), [Choice](https://docs.typesafe.ai/primitives/choice), [요금](https://docs.typesafe.ai/models). 실험 산출물은 git 제외 `artifacts/jev-validation-20261027/`에 있고 환경에 따라 없을 수 있다. 민감정보 없는 요약은 본 절로 인계한다.
