# 현장 미션 판정 검증 절차·결과

설계 [6절](../../docs/superpowers/specs/2026-10-27-field-mission-design.md#6-판정-검증완료-경계)의 17D 평가를 실행하는 방법과 결과 기록이다. 2026-10-28 현재 평가 runner와 **인터넷 공개 사진 기반 세트 초안(77장, AI 라벨 초안, Codex AI 1·2차 검토 반영)** 을 준비했다. **라벨은 사용자 요청에 따른 Codex 비전 검토로 확정했다(사람 승인 아님). 과금 모델 평가·실기기 통합은 수행하지 않았다.** 아래 결과 표의 평가 수치는 비어 있으며 미리 기입하지 않는다.

## 평가 방식

- `server/tools/evaluate.ts`가 운영과 같은 `src/judge.ts`(모델·프롬프트·선택지)와 `src/policy.ts`(confidence 임계값)를 import하여 **PC에서 JEV를 직접** 호출한다. 토큰·지연을 측정하기 위해서이며 Worker 접근 토큰/quota 경로는 거치지 않는다. 따라서 이 결과는 Android→Worker→JEV 통합 증거가 아니다(실기기 절은 별도).
- 사진은 서버와 같은 규격(baseline JPEG, 각 변 280~1280px, 2MiB 이하, APP1~15 메타데이터 없음)으로 미리 정규화한다. runner가 sha256·크기·`validateJpeg`를 호출 전에 확인하고 하나라도 어긋나면 한 건도 보내지 않는다.
- 판정·정답 집계 규칙은 `server/tools/evaluation.ts`의 순수 함수이며 `server/test/evaluate.test.ts` 30건이 경계를 고정한다.

## 사진 세트와 라벨

세트는 Git 제외 `artifacts/phase-17d/set/`에 둔다. `manifest.json` 형식은 [예시](../../server/tools/evaluation-manifest.example.json)를 따른다.

| 필드 | 의미 |
| --- | --- |
| `split` | `dev`(임계값/프롬프트 조정용) 또는 `holdout`(최종 평가) |
| `storeId` | 같은 점포의 변형 사진은 같은 값. dev와 holdout에 같은 점포·같은 바이트가 있으면 runner가 거절 |
| `expected` | 사용자가 검토한 정답 `MATCH`/`NO_MATCH`/`INSUFFICIENT` |
| `capture` | `guided`(촬영 안내 준수) 또는 `partial`(일부만 촬영) |
| `contextual` | 목표 단어 없이 화로·메뉴·진열 등 주변 단서로 판단하는 사례 |
| `boundary` | 정육점/고깃집 등 경계 사례 표시 |
| `source` | `user-photo`(사용자 직접 촬영) 또는 `downloaded`. 결과 보고에서 구분 |
| `labelReview` | **모델 결과를 보기 전에** 남기는 라벨 검토 기록. `method`는 `human`(사람이 검토표로 검토) 또는 `ai-vision-by-user-request`(사용자 요청에 따른 AI 비전 검토, `requestedBy` 필수). AI 비전 검토는 사람 승인으로 보고하지 않으며 평가 요약(`summary-*.json`)에 `humanApproved:false`로 남는다. 2026-10-28 사용자 결정으로 AI 비전 검토를 허용했다 |

holdout은 runner가 다음을 모두 만족할 때만 실행한다: 라벨 검토 기록(사람 또는 사용자 요청 AI 비전 검토), 30장 이상, 촬영 안내를 지킨 MATCH 10장·NO_MATCH 10장·INSUFFICIENT 10장 이상, 주변 단서 사례 5장 이상, 경계 사례 1장 이상.

## 현재 세트 초안 (2026-10-28, Codex AI 1·2차 검토 반영본)

- 위치: Git 제외 `artifacts/phase-17d/set/`(manifest.json, review.html, dev/, holdout/, codex-review-resolution.md). 원본·출처 메타데이터는 `artifacts/phase-17d/originals/`, `sources/provenance.json`. 보정 전 세트는 `artifacts/phase-17d/backup-20261028-pre-codex-fix/`(64장), `backup-20261028-pre-codex-recheck/`(71장)에 보존했다.
- 출처: Wikimedia Commons 한국 카테고리 68장, Unsplash 7장, Pexels 2장. 모두 `source: downloaded`이며 **사용자 직접 촬영 사진이 아니다.** 라이선스(CC0·CC BY·CC BY-SA·퍼블릭 도메인·Unsplash License·Pexels License)와 출처 페이지·저작자를 사진마다 manifest에 기록했다. 평가용 로컬 사용만 하고 재배포하지 않는다.
- **앱 촬영 안내 기준**(`mission_capture_hint`: 간판 전체, 업종이 애매하면 입구·메뉴 포함)으로 holdout은 매장 외관·간판 사진만 쓴다. 단 원경·야간·간판이 작은 근거 부족 사진 5장은 `partial`로 표시했다. 실내·음식·물건 근접 사진은 dev에 "안내 위반" 관찰용 8장만 둔다.
- 구성: holdout 37장(정답 15 전부 안내 준수 / 오답 11 / 근거 부족 11), dev 40장(정답 15 / 오답 15 / 근거 부족 10). 77장 모두 서로 다른 점포이며 dev와 holdout 사이 점포·바이트 중복 없음. 미션별 holdout: 고깃집 12, 카페 9, 한복 대여 6, 빵집 5, 약국 5.
- 맥락 판단 5장(holdout, 간판에 목표 업종명 없음): 브랜드+시각 단서 2(파리바게뜨 2곳의 빵 진열), 메뉴 글자 단서 3(삼겹살 메뉴판 2, 식육식당 메뉴). **글자 없이 불판·덕트 같은 시각 단서만으로 판단하는 holdout 외관 사례는 없다.** 시각 단서만의 사례는 dev의 안내 위반 사진(실내·음식)뿐이며, 결과 보고 때 이 구분을 따로 적는다. 5장은 요건 하한이라 검토에서 하나라도 빠지면 holdout이 막힌다.
- 정육점/고깃집 경계(holdout): 정육점 외관 오답 1(강화 현대정육점), 식육식당 정답 2(한우 식육식당, 용두식육 로스전문). dev에 광장시장 정육점 진열창(오답), 고기 숙성 진열장·생갈비 접시(근거 부족, 안내 위반), 케틀 그릴 컨테이너(미국식 바비큐 경계)가 있다.
- 한복 대여: holdout 정답 1(부산 "衣裳貸與 Costume rental shop" 간판), dev 정답 1(잘린 "HANBOK RENT" 간판과 판매 안내판), dev 오답 1(한복 행인이 지나가는 소품 공방). 정답 사진이 1장뿐이라 한복 대여 미션의 승인 성능은 이 세트로 일반화할 수 없다.
- 그 밖의 경계: 갈비탕 해장국집·돈가스집·버거집(고깃집 아님), 화장품 매장·편의점(약국 아님), 옷 수선집·한옥 음식점(대여 아님), 빈대떡 노점·쌀상회(빵 아님).
- 중복 제외: 기존 파일럿에서 사용·검토한 Commons 출처 ID 118건과 같은 점포(뺑드비, 종로·시흥 약국, 인사동 스타벅스, 태백·안산 정육점 등)를 제외했다. 기존 파일럿 이미지와 원본 sha256 및 dHash(해밍 거리 10 이하)를 비교해 중복 0건.

### Codex AI 검토 반영 (2026-10-28)

Codex가 64장을 검토한 AI 의견(`set/ai-review-codex.*`)을 받아, 지적된 사진을 원본 확대로 직접 다시 보고 처리했다. **Codex 검토는 사람 승인 기록이 아니다.** 사용자 요청에 따라 최종 라벨 검토로 채택했으며 `labelReview`에 `ai-vision-by-user-request`로 기록했다(라벨 검토 절차 참조). 사례별 처리는 `set/codex-review-resolution.md`와 검토표 맨 앞의 변경표에 있다.

- 동의해 반영: 라벨 변경 h16(도예카페→근거 부족)·h24(한복 진열→근거 부족, 실내라 dev 이동)·h33(교촌식당→오답)·d19(한우 숯불→정답), 설명·분류 수정 h25·h27·h35·d04, 교체 h31·h32·h36(대상 점포 모호).
- 다르게 판단: h30은 라벨 유지(원경이라 대상을 정할 수 없는 제출은 보류가 정답). d17 태극당·d18 꺼먹돼지는 정답 승격을 받지 않음(빵·불판·덕트가 사진에서 식별되지 않음). h29는 오답 라벨을 따르되 근거가 작은 그림뿐이라 dev로 이동. h10 돈돈GO는 설명을 생고기로 고치고 구이 근거가 간접적이라 dev로 이동.
- 보충: 정육점 오답(Unsplash 강화·광장시장), 식육식당 정답(Unsplash), 한복 대여 정답(Pexels 부산)과 대여·판매 혼합(Pexels), 대상이 하나로 분명한 근거 부족 외관(강릉 한옥 대문, 도깨비야식, LAPEDORO 상호 벽, 비행기 모양 식당), 쌀상회(빵/떡 경계).
- 2차 재검사(Codex, 3건): n06 도깨비야식은 메뉴 판독 내용으로 설명을 고치고 근거 부족 유지, n07 숙성 진열장은 실내라 partial로 dev 이동, n05 공방 앞 한복 행인은 소품 진열로 다른 곳 판단도 가능해 NO_MATCH로 dev 이동. 줄어든 holdout 근거 부족은 n11·n12로 보충했다.

### 고깃집 미션 정의 정리

PRD 15.1의 의도(숯불구이 메뉴·불판·식당 시설로 판단, 정육점과 구별)와 달리 서버 판정문과 앱 영어 문안은 "grilled meat"여서 버거·치킨까지 포함될 수 있었다. 다음을 맞췄다.

- 서버 `src/missions.ts` bbq: 테이블에서 삼겹살·갈비·소고기를 굽는 한국식 고깃집. 식육식당(정육 겸 식당)은 포함, 생고기만 파는 정육점과 버거·치킨·돈가스·국·면 중심 식당은 제외.
- 앱 `missions/en.json`·`ja.json` bbq: 질문은 업종명을 드러내지 않고 "테이블에서 고기를 직접 구워 먹는 식사" 상황으로, 해설은 한국식 고깃집(gogitjip/コギチプ)과 제외 대상을 명시. 두 파일은 여전히 감수 대기 draft이며 `localization-review.csv`는 바이트 해시만 갱신했다.
- 평가 기준: 버거 가게(d16)는 오답으로 확정. 검토표의 고깃집 미션 요약도 같은 정의로 바꿨다.
- 판정문이 바뀌어 runner의 프롬프트·정책 해시가 달라졌다(이전 결과 없음). **배포된 Worker는 아직 이전 판정문**이므로 실기기 검증 전에 서버 재배포가 필요하다. 이번에는 배포하지 않았다.

준비 도구는 `server/tools/prepare_eval_set.py`(Pillow 11.3.0, `requirements-eval.txt`)다. Android `PhotoNormalizer`와 같은 규칙(EXIF 회전, 긴 변 1280, 최소 280 흰 여백, JPEG 90, 메타데이터 없음)으로 정규화하고 중복을 검사한 뒤 manifest와 검토표를 만든다. `--removed`로 이전 초안에서 뺀 사례를 넘기면 검토표 맨 앞에 변경표가 생긴다.

```powershell
python server/tools/prepare_eval_set.py build --selection artifacts/phase-17d/sources/selection.json --provenance artifacts/phase-17d/sources/provenance.json --originals artifacts/phase-17d/originals --out artifacts/phase-17d/set --exclude-ids artifacts/phase-17d/sources/pilot-exclude.txt --removed artifacts/phase-17d/sources/removed.json --reference artifacts/image-pilot-20261027/real artifacts/jev-validation-20261027/photos
python server/tools/prepare_eval_set.py apply --set artifacts/phase-17d/set --review <내려받은 label-review.json>
```

### 라벨 검토 절차

**현재 세트(2026-10-28)**: 사용자 요청에 따라 Codex 비전 검토 결과로 라벨을 확정하고 `prepare_eval_set.py record-ai-review`로 `labelReview`(method `ai-vision-by-user-request`, reviewer "Codex 비전 검토", requestedBy 사용자)를 남겼다. 최종 3건은 Codex 판단을 따랐다: n05 오답(소품 공방, 행인의 한복은 대여 근거 아님), n06 근거 부족(삼겹살 메뉴는 있으나 테이블 구이 확인 불가), n07 근거 부족·부분 촬영(숙성 고기만으로 정육점과 구이 식당 구분 불가). `build`를 다시 실행하면 manifest의 검토 기록이 지워지므로 세트를 바꾸면 검토를 다시 기록해야 한다.

사람이 직접 검토할 때는 아래 절차를 따른다.

1. 브라우저로 `artifacts/phase-17d/set/review.html`을 연다. 사진(클릭 시 전송될 JPEG 원본), 미션(한국어 요약+서버 영어 문장), AI 초안 라벨과 근거, 촬영 구분, 출처가 함께 보인다. 모델 결과는 없다.
2. 사례마다 동의 / 라벨 수정 / 세트에서 제외를 고르고, 검토자 이름을 넣어 "검토 결과 내보내기"로 `label-review.json`을 받는다. 선택은 그 브라우저에만 임시 저장된다.
3. `apply`로 manifest에 반영한다. 모든 사례를 검토해야 하며 검토자·날짜가 manifest의 `labelReview`가 된다. 수정 전 라벨은 `draftExpected`로 남는다.
4. 반영 뒤 runner가 holdout 요건(30장, 각 라벨 10장, 주변 단서 5장, 경계 사례)을 다시 확인한다. 제외·수정으로 요건이 깨지면 holdout은 실행되지 않으며 사진을 보충한다.

## 실행

`server/`에서. `--confirm-paid` 없이는 계획 호출 수만 표시하고 종료한다.

```powershell
npx.cmd tsx tools/evaluate.ts ..\artifacts\phase-17d\set\manifest.json --split dev --cap 40
npx.cmd tsx tools/evaluate.ts ..\artifacts\phase-17d\set\manifest.json --split dev --cap 40 --confirm-paid
npx.cmd tsx tools/evaluate.ts ..\artifacts\phase-17d\set\manifest.json --split holdout --cap 40 --confirm-paid
```

- `--cap`: 이번 실행의 최대 과금 호출 수. 계획이 상한을 넘으면 아무 호출도 하지 않는다.
- 결과는 `results-<split>.jsonl`에 호출마다 바로 추가한다. 다시 실행하면 이미 기록된 사례는 건너뛰므로 중단 후 재개해도 같은 사례를 두 번 과금하지 않는다. **결과 파일을 지우거나 새 폴더에서 재실행하면 새 과금이다.**
- 각 기록에 judge/missions/policy 파일 해시를 넣는다. 프롬프트·미션·정책이 바뀐 뒤 같은 결과 파일에 섞으면 runner가 거절한다.
- holdout은 운영 고정 임계값(`CONFIDENCE_THRESHOLD`, 현재 0.90)으로만 평가한다. dev는 0.80/0.85/0.90/0.95를 같은 호출 결과로 비교한다(추가 호출 없음). 임계값을 바꾸려면 `src/policy.ts`를 바꾸고 새 holdout으로 평가한다.
- JEV 402(`BUDGET_EXHAUSTED`)가 나오면 즉시 중단한다. 1초 간격으로 순차 호출한다.
- 비용 환산 기본값은 입력 100만 토큰당 $0.042, 출력 $0이다(2026-10-27 탐색에서 [공개 요금](https://docs.typesafe.ai/models)으로 사용한 값). 실행 직전 요금표를 다시 확인하여 `--price-input`/`--price-output`으로 넘긴다. 실제 청구액은 제공자 콘솔이 기준이다.

## 판정 규칙

| 지표 | 규칙 | 합격선 |
| --- | --- | --- |
| 명백한 오답 승인 | `NO_MATCH` 정답 사진이 최종 `MATCH` | 0건 |
| 정상 정답 승인 | `MATCH`·`guided` 사진 중 최종 `MATCH` | 80% 이상, 10건 이상 |
| 근거 부족 보류 | `INSUFFICIENT` 정답 사진 중 최종 `INSUFFICIENT` | 80% 이상, 10건 이상 |
| 오류 | 통신·제공자 오류는 승인도 보류도 아님(정답으로 세지 않음) | 별도 보고 |
| 낮은 confidence | 운영 정책대로 `INSUFFICIENT`(보류)로 계산 | — |
| 기록 누락 | holdout 사례에 결과가 없으면 불합격 | — |

부분 촬영 MATCH, 근거 부족 사진의 MATCH 승인, 보류율, 지연 중앙값/p95, 토큰·환산 비용도 함께 보고한다. 표본이 작으므로 합격은 일반 정확도 보증이 아니다. 미달이면 정책/미션 범위를 보정하고 새 holdout을 모아 재평가한다. 수치를 완화하여 완료 처리하지 않는다.

## 결과

| 항목 | dev | holdout |
| --- | --- | --- |
| 사진 수(사용자 촬영/다운로드) | 0 / 40(안내 위반 10 포함) | 0 / 37(외관, 원경 partial 5 포함) |
| 라벨 검토 | Codex 비전 검토(사용자 요청, 사람 승인 아님) | Codex 비전 검토(사용자 요청, 사람 승인 아님) |
| 평가 임계값 | 0.50~0.95 비교(같은 호출) → **0.70 확정** | 0.70 (운영 고정값) |
| 오답 승인 | 0 (모든 임계값) | **0** |
| 정상 정답 승인(안내 준수) | 0.70에서 5/6, 0.90에서 3/6 | **12/15 (80%)** |
| 안내 위반·부분 촬영 정답 승인 | 0.70에서 7/9 | 해당 없음 |
| 근거 부족 보류 | 0.70에서 10/10 | **11/11** |
| 근거 부족 사진의 MATCH 승인 | 0 (0.60 이상) | 0 |
| 오류 | 0/40 | 0/37 |
| 보류율 | 0.70에서 42% | 43% (오답 사진 2장도 보류) |
| 지연 중앙값/p95 | 256 / 358 ms | 263 / 480 ms |
| 입력/출력 토큰, 환산 비용 | 141,543 / 0, $0.0059 | 137,755 / 0, $0.0058 |
| 판정 | 임계값 결정용 | **합격(2026-10-28)** — 정상 승인은 하한 80%에 딱 맞음 |

평가 실행: 2026-10-28, PC에서 `jev-1.14.0` 직접 호출(Worker 경유 아님), 요금표 확인($0.042/Mtok 입력, 출력 무료). 로그·결과는 Git 제외 `artifacts/phase-17d/`(dev-run.log, holdout-run.log, set/results-*.jsonl, set/summary-*.json, dev-sweep-fine.log). 두 실행 합계 77호출 약 $0.012(공개 요금 환산, 실제 청구는 제공자 콘솔 기준).

**임계값 결정(dev 전용)**: 0.90에서는 정상 정답 3/6만 승인됐다. 오답 승인·근거 부족 승인 0을 유지하면서 잘못 고른 MATCH의 최고 확신도(0.56, 근거 부족 사진)보다 0.1 이상 높은 가장 낮은 값으로 0.70을 골랐다. `server/src/policy.ts`의 `CONFIDENCE_THRESHOLD`와 경계 테스트(0.699/0.70)를 바꾼 뒤 holdout을 한 번만 평가했다. policyVersion 문자열(`field-v1-draft`)은 앱 응답 검사와 맞추기 위해 유지했다.

**holdout 해석과 한계**
- 고깃집 미션이 약하다. 정상 정답 미승인 3건이 모두 고깃집이었다(우와돈 MATCH 0.11, 한우 식육식당 NO_MATCH 0.51, 용두식육 MATCH 0.52 → 모두 보류). 메뉴 글자 단서·식육식당 경계는 모델이 확신하지 못한다.
- 정육점 외관(현대정육점)은 오답이 아니라 근거 부족(0.11)으로 판정됐다. 승인되지 않았으므로 안전 기준은 지켰지만 "정육점은 아니다"를 명확히 말하지 못한다. 교촌식당(한복 대여 미션 오답)도 확신도 0.69로 보류됐다.
- 근거 부족 사진 중 2장(FILAMENTREE, 작은 간판 건물)은 모델이 MATCH를 골랐으나 확신도 0.28·0.31이라 보류됐다. 임계값을 더 낮추면 위험하다.
- 표본이 작고(정답 15, 오답 11, 근거 부족 11) 인터넷 공개 사진이며 라벨은 사람이 아닌 Codex 비전 검토다. 합격은 일반 정확도 보증이 아니다. 사용자 직접 촬영 사진 평가는 아직 없다.

## 실제 휴대폰 통합

미수행. 2026-10-28 확인 시 adb에 연결된 기기가 없고 기존 데모 토큰은 2026-10-27T17:24Z에 만료되었다. 실행 시 같은 sub로 새 토큰을 발급한다([서버 README](../../server/README.md)). 확인 항목은 [17D 계획](../../docs/superpowers/plans/2026-10-27-field-mission-plan.md#phase-17d--판정실기기-통합-검증-3-man-day) T6와 [Phase 17D 보고서](phase-reports/phase-17d.md)에 있다.
