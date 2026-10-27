# Phase 17D — 판정·실기기 통합 검증

## 범위와 현재 상태

2026-10-28. **진행 중, Phase 미완료.** T6 중 평가 runner(RED→GREEN)와 호출 상한·재실행 과금 방지를 구현했다. 사용자 요청으로 인터넷 공개 한국 매장 사진 세트 초안과 정규화·중복 검사·검토표 도구를 준비했고, Codex AI 1·2차 검토 의견을 직접 재확인해 반영했다(77장, holdout 37장 외관). 고깃집 미션 정의를 서버·앱 문안에서 한국식 고깃집으로 맞췄다. 라벨은 사용자 요청에 따른 Codex 비전 검토로 확정했다(사람 승인 아님). dev/holdout 과금 평가·Android 실제 기기→배포 Worker→JEV 통합·TalkBack 음성 탐색·전체 회귀는 아직 수행하지 않았다. Phase 17 독립 감수 대기도 그대로다. 절차와 결과 표는 [현장 미션 판정 검증](../field-mission-validation.md)에 있다.

## 구현

- `server/tools/evaluation.ts`: manifest 검증(미션·라벨·경로·sha256·점포/바이트의 dev↔holdout 누설 거절), holdout 준비 조건, 운영 `evaluatePolicy` 재사용 판정, 집계(오답 승인·정상 승인·보류·오류·보류율·지연·토큰 비용), 호출 계획(상한·재실행 시 기록된 호출 제외).
- `server/tools/evaluate.ts`: PC에서 운영 `judge()`로 JEV 직접 호출. 호출 전 사진 해시·2MiB·서버 JPEG 규격 검사, `--cap` 상한, `--confirm-paid` 없으면 계획만 표시, 호출마다 결과 즉시 기록, 프롬프트/정책 해시가 다른 결과 혼합 거절, holdout은 운영 임계값만 허용, 402에서 중단. 키·사진·원문 응답은 출력하지 않는다.
- `server/src/policy.ts`: 임계값을 `CONFIDENCE_THRESHOLD`(0.90) 상수와 선택 인자로 분리. 운영 동작은 그대로이며 기존 policy 테스트가 0.899/0.9 경계를 계속 검사한다.
- `server/tsconfig.json`: 순수 평가 로직(`tools/evaluation.ts`)을 타입 검사에 포함. CLI는 Node 타입 패키지가 없어 `tsx` 실행으로만 확인했다.
- `server/tools/evaluation-manifest.example.json`: 비민감 manifest 예시.
- `server/tools/prepare_eval_set.py` + `requirements-eval.txt`(Pillow 11.3.0): Android PhotoNormalizer와 같은 규칙의 정규화, 기존 파일럿 출처 ID·원본 sha256·dHash 중복 검사, 같은 출처 재사용 검사, manifest(labelReview null)와 로컬 검토표 생성(`build`), 검토 결과 반영(`apply`). 모델을 호출하지 않는다.
- 세트 초안(Git 제외 `artifacts/phase-17d/set/`): 앱 촬영 안내(간판 전체, 필요 시 입구·메뉴)에 맞춰 holdout은 외관·간판 사진만 사용. 실내·음식 사진은 dev의 "안내 위반" 관찰용 8장뿐. 첫 초안은 실내·음식을 정상 촬영으로 잘못 분류해 사용자 지적 후 폐기·재구성했다.

## 요구사항과 증거

| 범위 | 증거 | 경계 |
| --- | --- | --- |
| 설계 6절 합격선, FR-33/34 판정 경계 | evaluate.test: 오답 승인 1건 불합격, 정상 승인/보류 80%·10건, 기록 누락 불합격, dev 사례 비집계 | 실제 사진 결과 없음 |
| 오류/보류를 정답으로 세지 않음 | evaluate.test: 오류는 승인·보류 모두 아님, 낮은 confidence는 보류 | — |
| 정책 경계 | evaluate.test: 0.899/0.9, 임계값 변경 시 보류, INSUFFICIENT 유지 | 운영 정책 테스트(policy.test)와 같은 함수 |
| 표본 독립성 | evaluate.test: 같은 점포·같은 바이트 dev/holdout 거절, 라벨 검토·30장·각 10장·주변 단서 5장·경계 사례 필수 | 검토 사실은 도구로 기록 |
| 검토 방식 구분 | evaluate.test: method 누락·미지정 값·요청자 없는 AI 검토 거절, AI 비전 검토는 humanApproved=false, 미검토는 pending | 사용자 결정(2026-10-28)으로 AI 비전 검토 허용 |
| 비용 통제 | evaluate.test: 토큰→비용 환산, 상한 초과 계획 거절, 기록된 호출 재과금 제외 | 실제 청구액은 제공자 콘솔 기준 |

## TDD 기록

로그는 Git 제외 `artifacts/phase-17d/`에 있다.

| RED → GREEN | 실제 실패 확인 |
| --- | --- |
| red.log → green-server.log | 평가 runner 30건(동작 없는 스텁의 NOT_IMPLEMENTED 실패, 실행환경 오류 0) → 서버 전체 81건 통과(기존 51 + 신규 30) |

## 검증 결과

- `npm.cmd test`: **7파일 81개, 실패 0** (`green-server.log`). `npm.cmd run typecheck` 통과 (`typecheck.log`). prettier 검사 통과.
- CLI 무과금 경로 확인(임시 1장 dev manifest): 확인 없이 계획만 표시하고 종료, 라벨 검토/표본 부족 holdout 거절, 상한 초과 거절, holdout 임계값 변경 거절. **과금 JEV 호출 0건.**
- 배포 Worker `GET /health`: `ok`(2026-10-28 확인). 데모 토큰은 2026-10-27T17:24Z 만료. adb 연결 기기 없음.
- Android Gradle 검사는 이번 변경이 서버 도구에만 있어 아직 다시 실행하지 않았다. 최종 회귀 때 실행한다.
- 세트 초안: 64장 정규화·서버 JPEG 규격 통과(runner 사전 검사, 과금 0건). 기존 파일럿과 중복 0건. 검토 기록을 가정한 임시 사본으로 holdout 요건 통과 확인 후 사본 삭제. 실제 manifest는 검토 기록이 없어 holdout을 거절한다.
- 검토표: 4장 사본을 앱 내 브라우저로 열어 사진 표시, 동의·라벨 수정·제외, 진행 집계, JSON 내보내기를 확인했고 `apply`가 수정·제외·검토자를 반영하며 검토자 없는 입력을 거절함을 확인했다. 전체 검토표(약 2.9MB)는 미리보기 창 크기 제한으로 열지 못했으며 일반 브라우저에서 연다.
- ~~확보 실패: 정육점·한복 대여 외관~~ → Codex 검토 반영 때 Unsplash·Pexels에서 보충(정육점 외관 오답 1·진열창 1, 한복 대여 정답 1·혼합 1).
- Codex AI 검토 반영(2026-10-28): 지적 사진을 원본 확대로 재확인. 라벨 변경 4·세트 이동 4·설명 수정 3·의견과 달리 유지 4·추가 10·제거 3. 보정 전 세트는 `artifacts/phase-17d/backup-20261028-pre-codex-fix/`. 처리 기록 `set/codex-review-resolution.md`. Codex 의견은 사람 승인으로 기록하지 않았다.
- Codex 2차 재검사 3건 반영: n06 설명 수정(근거 부족 유지), n07 실내라 dev 이동, n05 NO_MATCH로 dev 이동. holdout 근거 부족 보충 2(n11·n12), dev 경계 관찰 4(n13~n16). 보정 전 71장은 `backup-20261028-pre-codex-recheck/`.
- 재확인: holdout 37(정답 15 안내 준수/오답 11/근거 부족 11), 맥락 판단 5(브랜드+시각 2, 메뉴 글자 3, 순수 시각 0), 정육점 경계(정육점 오답 1·식육식당 정답 2), 점포·바이트 교차 중복 0. 검토 가정 임시 사본으로 holdout 요건 통과, 실제 manifest는 검토 기록 없음으로 거절. 과금 0건.
- 고깃집 정의 정리: `server/src/missions.ts`와 앱 `missions/en.json`·`ja.json` bbq 문안 수정(ja·en은 draft 유지, 감수 CSV 해시만 갱신). 서버 테스트 81·0, 타입 검사 통과, Android 미션·감수 단위 테스트 14·0(`artifacts/phase-17d/android-mission-text.log`). 배포 Worker는 이전 판정문이라 실기기 검증 전 재배포 필요(이번에 배포 안 함).

## 라벨 검토 방식 변경 (2026-10-28)

사용자 결정으로 사전 라벨 검토를 "사람 검토 또는 사용자 요청에 따른 AI 비전 검토"로 바꿨다(PRD AC-39, 설계 6절, 계획 T6 반영).

| RED → GREEN | 내용 |
| --- | --- |
| red-review-method.log → green-review-method.log | 검토 방식 5건 실패(method 누락·미지정·요청자 없음 미거절, 상태 함수 없음) → 서버 전체 87개 통과. AI 비전 검토로 holdout 준비 통과 테스트 1건은 처음부터 통과(RED 없음, 회귀 방지) |

- `labelReview.method`: `human` 또는 `ai-vision-by-user-request`(requestedBy 필수). runner 평가 요약에 `labelReviewStatus`(humanApproved 포함)를 남긴다.
- `prepare_eval_set.py`: `apply`는 method `human`을 기록, 새 `record-ai-review`는 AI 비전 검토를 기록하며 기존 기록을 덮어쓰지 않는다.
- 현재 세트 77장에 Codex 비전 검토를 기록했다. 최종 3건(n05 오답, n06 근거 부족, n07 근거 부족·부분 촬영)은 기존 세트와 같아 라벨 변경 없음. 기록 전 manifest는 `backup-20261028-pre-codex-recheck/manifest.before-ai-review-record.json`.
- 실제 manifest로 holdout runner를 확인 없이 실행: 요건 통과 후 과금 37건 계획만 표시하고 종료. **과금 호출 0건.**

## 과금 평가 결과 (2026-10-28)

| RED → GREEN | 내용 |
| --- | --- |
| red-threshold.log → green-threshold.log | 정책 경계 0.699/0.70 테스트 2건 실패 → `CONFIDENCE_THRESHOLD=0.7` 후 서버 87·0 |

- dev 40호출: 오류 0, 오답 승인 0. 0.90에서 정상 승인 3/6 → 세밀 재집계로 0.70 확정(근거: field-mission-validation 결과 절).
- holdout 37호출(0.70): 오답 승인 **0**, 정상 승인 **12/15(80%)**, 근거 부족 보류 **11/11**, 오류 0, 보류율 43%, 지연 중앙값 263ms/p95 480ms, 137,755 입력 토큰 $0.0058. 설계 6절 합격선 **통과**. 단 정상 승인이 하한과 같고 고깃집 미션(메뉴 단서·식육식당)이 약하다.
- 라벨은 사용자 요청 Codex 비전 검토(사람 승인 아님), 사진은 인터넷 공개 사진이다. 사용자 촬영 사진·실기기 경로 평가는 별도다.

## 회귀·배포·커밋 (2026-10-28)

- Worker 재배포: dry-run 통과 후 `korean-sign-study` 배포(버전 b3f52fe7), `/health` ok, 무인증 POST 401. 운영 비밀(SERVICE_ENABLED·REVOKED_JTIS)은 변경하지 않음. 배포 Worker는 임계값 0.70·한국식 고깃집 판정문을 사용한다.
- Android 전체 `:domain:check :data:check :app:check :app:assembleDebug` 통과(`full-check.log`). JVM **309개, 실패 0**(domain 110 / data 50 / app 149). release 감수 gate는 draft라 의도대로 차단(별도 실행 기록).
- API 26 계측: data **41개 실패 0**, app **79개 실패 0, 조건부 건너뜀 2**(`api26-connected.log`). 기존 스와이프·퀴즈·달력·미션 저장 회귀 포함.
- 커밋: `2fff577`(P17·17C Android), `147ff78`(17D 평가 도구·문서). **푸시 미수행: 저장소에 git remote가 설정되어 있지 않다.**
- 실기기 통합: adb에 실제 휴대폰이 없어 **미수행**. 에뮬레이터 결과를 실기기 증거로 쓰지 않는다. 데모 토큰도 재발급하지 않았다(실기기 시험 직전에 같은 sub로 발급).

## 남은 일

1. ~~라벨 사전 검토~~ → 2026-10-28 사용자 요청에 따른 Codex 비전 검토로 확정, `labelReview` 기록 완료(사람 승인 아님). 실제 모델 성능 검증은 아래 3번으로 별도 남김.
2. 정육점 외관 오답·한복 대여점 정답 사진은 실제 현장 촬영 때 보충한다. 인터넷 사진 결과와 사용자 촬영 사진 결과는 구분해 보고한다.
3. ~~dev 평가 → 임계값 고정 → holdout 평가~~ → 2026-10-28 완료, 합격(임계값 0.70).
4. (사용자 실기기 필요) 같은 sub로 새 데모 토큰 발급 → 실제 휴대폰에서 정상 3결과·오프라인·시간초과·접근 만료·저장 실패·재시도·Reset 확인, 영상 기록(키·토큰·개인정보 비노출). TalkBack 음성 탐색 확인(17C T4).
5. ~~회귀~~ → 2026-10-28 JVM 309·0, API 26 data 41·0 / app 79·0(skip 2). API 33 관리 기기 미션 계측은 미실행.
6. 실기기 통합·TalkBack 뒤 최종 커밋 `test: 현장 미션 판정과 실기기 통합 검증`. git remote 설정 후 푸시.
