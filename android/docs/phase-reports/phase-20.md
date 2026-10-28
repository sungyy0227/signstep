# Phase 20 — AI 간판 의미 해석기

기준일: 2026-10-28. 범위는 [Phase 20 계획](../../../docs/superpowers/plans/2026-10-28-sign-interpreter-plan.md)이고, 요구는 [PRD·SRS 16절](../../../PRD_SRS.md)(FR-37~41, IN-01~10, AC-41~46), 설계는 [간판 해석기 설계](../../../docs/superpowers/specs/2026-10-28-sign-interpreter-design.md)다. 서버·앱 구현, 자동 테스트, 실제 API 평가, Worker 배포까지 했다. **실기기 확인과 신규 일본어 문구 감수는 하지 않았고, 평가 라벨은 사람 승인이 아니다.** 그래서 Phase 20은 완료가 아니다.

## 1. 수정한 문서

| 문서 | 내용 |
| --- | --- |
| [PRD·SRS 16절](../../../PRD_SRS.md) | 목적·범위, FR-37~41, 구현·판단 계약 IN-01~10, 인수 기준 AC-41~46 추가 |
| [간판 해석기 설계](../../../docs/superpowers/specs/2026-10-28-sign-interpreter-design.md) | 분류 체계 `shop-taxonomy-v1`(업종 7, 설명 17), 식당/한식당 통합 결정, 모델 계약, 서버 검증, 결과 상태·화면, 재사용, 비용 제한, 검증 지표 |
| [Phase 20 계획](../../../docs/superpowers/plans/2026-10-28-sign-interpreter-plan.md) | 20A 서버, 20B Android, 20C 평가, 20D 배포 |
| `localization-review.csv` | `interpret/{en,ja}.json` draft 행 추가, 문자열 파일 해시 갱신(상태는 draft 그대로) |
| [server README](../../../server/README.md) | 해석 경로·Secret 등록·평가 runner |

## 2. 구현 범위

### 2.1 서버 (`server/`)

| 파일 | 내용 |
| --- | --- |
| `src/taxonomy.json` | 업종 7개(식당·카페·제과점·약국·편의점·정육점·한복 대여)와 설명 17개(업종마다 GENERAL 1개, 식당 상세 9, 카페 상세 1). 모델용 판단 기준(영어)의 단일 원천 |
| `src/interpret.ts` | OpenAI Responses 호출 1회(`gpt-6.1-terra`, effort none, `store:false`, 이미지 high, 출력 200토큰 상한, strict JSON schema: status·category_id·description_id). 지시문에 판단 규칙 7개. 응답 검증: 허용 ID, 업종-설명 소속, 미지원·판단 불가는 두 ID null, 모델명·completed·사용량. 거절(refusal)·잘린 응답·추가 필드(예: confidence)는 `INVALID_UPSTREAM_RESPONSE`이고, 다른 설명으로 바꾸지 않는다. 429 잔고 부족→`BUDGET_EXHAUSTED`, 429→`RATE_LIMITED`, 401/403→`SERVICE_UNAVAILABLE`, 5xx→`UPSTREAM_ERROR`, 시간 초과→`UPSTREAM_TIMEOUT` |
| `src/contract.ts` | 요청 파서 공통화(정확한 필드, 사진 규칙, 해시). `parseInterpretRequest`: `taxonomyVersion`·`requestId`(UUID)·`photo`만. 버전이 다르면 `409 TAXONOMY_VERSION_MISMATCH` |
| `src/index.ts` | 경로 `/v1/signs/interpret` 추가. 인증·예약·receipt·로그 흐름을 현장 미션과 공유하고, 쿼터는 별도 Durable Object 인스턴스 `interpret-v1`(사용자 60초 6회·하루 100회, 전체 하루 500회, 동시 3회) |
| `tools/set-openai-secret.ts` | 루트 `.env`의 키를 stdin으로 `wrangler secret put OPENAI_API_KEY`(출력 가림, 번들 포함 여부 검사) |
| `tools/interpret-evaluation.ts`, `interpret-evaluate.ts`, `build_interpret_set.py` | 평가 집계(순수 함수), 과금 runner(운영 지시문·검증 그대로, 상한, 지시문 해시가 다르면 기존 결과와 섞지 않음), 세트 빌더(앱과 같은 사진 정규화) |

### 2.2 Android

| 영역 | 내용 |
| --- | --- |
| domain | `ShopInterpretation`, `InterpretStatus`, `DescriptionLevel`, `InterpretResult`, `ShopLabel(Result)`, 포트 `SignInterpreterPort`·`ShopTaxonomyPort` |
| data | `HttpSignInterpreterAdapter`(같은 Worker·전송 계약, 응답 일관성 검사, 오류 코드 매핑), `ShopTaxonomyAdapter`(번들 en/ja 문구, 버전이 다른 팩은 무시, 일본어 항목이 손상되면 그 항목 전체 영어 + 안내), 자산 `interpret/{en,ja}.json`(일본어는 draft) |
| app | `InterpretViewModel`(사진당 요청 ID 1개: 재시도·재생성은 같은 ID, 새 촬영만 새 ID. 진행 중 중복 탭 무시, 동의 거절 시 전송 없음, 판단 불가 뒤 자동 호출 없음, 앱이 모르는 ID는 결과 대신 오류, 언어 변경 시 재호출 없이 문구만 교체, 프로세스 복원 시 자동 전송 없음), `InterpretScreen`(촬영 안내·미리보기·분석 중·결과 4종·오류·재시도·데모 접근), `Route.Interpret`, 홈 진입 버튼 "What’s this shop? / このお店は何？", 뒤로가기 → 홈, 카메라 화면 프로세스 복원에 포함, en/ja 문구 20개 |
| 공유 | 현장 미션의 사진 임시 파일·정규화·카메라·접근 토큰을 그대로 쓴다. 접근 토큰 대화상자는 두 화면이 함께 쓰도록 `AccessDialog`로 분리했다 |

현장 미션의 JEV 호출·판정 정책·임계값은 바꾸지 않았다. 해석 결과는 학습 DB에 쓰지 않는다.

## 3. 자동 테스트

| 요구 | 테스트 | 위치 |
| --- | --- | --- |
| IN-05·FR-39 | interpret.test › taxonomy 계약(업종 7, GENERAL 1개씩, 고유 ID·소속); ShopTaxonomyAdapterTest › `bundledTextMatchesTheServerTaxonomyInEveryLanguage`(서버 taxonomy ↔ en/ja 자산 ID·소속·버전), `aMismatchedEnglishPackFailsClosed` | 서버, JVM |
| FR-40·IN-01~04 | interpret.test › 지시문 규칙 포함, 스키마에 confidence·자유 문장 없음, 허용 조합만 통과(9가지 거절), 요청 1회·`store:false`·출력 상한, 깨진 응답·오류 코드 매핑·시간 초과 | 서버 |
| IN-05~08·AC-44 | interpret.test › 요청 파서(버전·UUID·추가 필드·사진 규칙); interpret-worker.test › 인증 전 미호출, 키 없으면 503, 캐시로 두 번째 과금 없음, 잘못된 답은 오류 receipt, 버전 위조 사전 거절, 로그에 키·base64 없음, 현장 미션과 쿼터 분리 | 서버 |
| FR-38/41·AC-42 | HttpSignInterpreterAdapterTest(상세·일반·미지원·판단 불가 구분, 불일치 7종은 오류, 오류 코드 의미 유지, 오프라인·시간 초과 재시도 가능) | JVM |
| FR-37/41·AC-43 | InterpretViewModelTest 8개(중복 탭·동의 거절, 재시도 같은 ID·새 사진 새 ID, 판단 불가 뒤 자동 호출 없음, 모르는 ID는 오류, 언어 변경 재호출 없음, 복원 시 미전송, 이탈 시 늦은 답 무시·사진 삭제, 접근 없음) | JVM |
| AC-41/42 | InterpretScreenTest(홈 진입·촬영 안내·Back), InterpretResultLayoutTest(일본어·200%·320dp에서 결과 4종이 서로 다르게 읽힘) | API 26 |
| 평가 집계 | interpret-evaluation.test 10개 | 서버 |
| IN-10 | EditorialReleaseTest 감수 목록에 해석 자산 추가 | JVM |

### TDD 증거 (`artifacts/phase-20/`)

| 단계 | 결과 |
| --- | --- |
| RED 서버 | `red-server.log`: 해석 모듈 없음으로 테스트 파일 로딩 실패, Worker 경로 테스트 6개 실패 |
| RED data | `red-data.log`: 어댑터 없음(컴파일 실패) |
| RED app | `red-app.log`: ViewModel 없음(컴파일 실패). 첫 구현에서 Hilt 바인딩 누락으로 빌드 실패 → 바인딩 추가 |
| RED 감수 목록 | `red-review-inventory.log`: CSV에 해석 자산 행이 없어 실패 → draft 행 추가 |
| RED 평가 집계 | `red-eval.log`: 모듈 없음. 첫 GREEN에서 테스트 기대값 1개가 틀려(일반 기대 사례 수 1 → 2) 테스트를 고침 |
| RED 없음 | 계측 테스트 2개는 구현 뒤 작성해 처음부터 통과(회귀 방지) |
| GREEN | 서버 138·0(`server-full.log`), JVM 326·0(domain 110 / data 59 / app 157, lint 포함, `jvm-check.log`), API 26 해석 계측 2·0(`api26-interpret.log`) |
| 회귀 | API 26 전체 data 41·0, app 87·0(`api26-full.log`, 건너뜀 3). 건너뜀 중 `OfflineLanguageTest`는 이번 실행에서 호스트 네트워크 차단이 적용되지 않아서였고, 차단을 확인한 뒤 따로 다시 돌려 1·0(`api26-offline.log`). 나머지 2개는 기존과 같은 API 조건부 건너뜀 |

## 4. 실제 API 검증

### 4.1 평가 세트 (`artifacts/phase-20/set/`, git 제외)

외관 사진 57장. 파일럿(17D 세트) 외관 46장, Wikimedia Commons 신규 7장(김밥천국 2, 분식 가게 1, 여러 가게 거리 4), 기존 사진을 흐리게·잘라 만든 합성 4장.

| 기대 | 수 | 비고 |
| --- | --- | --- |
| 업종 + 상세 설명 | 14 | 고깃집 5, 국물 2, 분식 2(김밥천국), 돈가스·치킨·버거, 일부 자른 간판 |
| 업종 + 일반 설명 | 21 | 카페 7, 제과점 5, 약국 3, 편의점 2, 정육점·한복 대여, 혼합 메뉴 식당 1, 일부 자른 혼합 현수막 1 |
| 미지원 | 11 | 화장품·수선·도장·정비·주유·서점·빨래방·휴대폰·쌀상회·소품 공방 |
| 판단 불가 | 11 | 업종 단서 없음 5, 여러 가게 5, 강한 흐림 1 |

태그: 브랜드 13(본죽은 Commons에 외관 사진이 없어 **포함하지 못함**), 낯선 상호 12, 혼합 7, 야간 7, 여러 가게 5, 흐림 2, 일부 3, 합성 4.

**라벨 검토 방법: AI 초안(`ai-vision-draft`), 사람 승인 아님.** 파일럿 46장은 17D 라벨 근거 메모를 새 분류 체계로 옮겼고, 신규·합성 11장은 Claude가 사진을 보고 붙였다. 사람 검토를 기다린다.

### 4.2 결과 (PC → OpenAI 직접, 운영 지시문·검증 그대로, 2026-10-28)

`eval-run-1.log`, `set/results.jsonl`, `set/summary.json`. 호출 63회(57장 + 반복 6회), 오류 0, 같은 사진 반복 응답 불일치 0.

| 지표 | 원래 라벨 | 보정 라벨(아래) |
| --- | --- | --- |
| 상태 일치(57장) | 54 | 56 |
| 큰 업종 정확도: IDENTIFIED 응답 중 업종 일치 | 35/37 | 37/37 |
| 큰 업종: 업종 기대 사진 중 정답 업종 | 35/35 | 37/37 |
| 상세 설명 정확도(상세 기대 사진) | 14/14 | 15/15 |
| 업종 맞고 상세 틀림 | 0 | 0 |
| 상세 대신 일반으로 내려감 | 0 | 0 |
| 근거 부족 시 일반 유지(일반 기대 사진에서 상세를 지어내지 않음) | 21/21 | 22/22 |
| 미지원 일치 | 11/11 | 11/11 |
| 판단 불가 일치 | 8/11 | 8/9 |
| 응답 분포 | 업종 37 · 미지원 12 · 판단 불가 8 | 같음 |
| 응답시간 중앙값 / p95 | 1.80초 / 3.01초 | — |
| 사용량·비용 | 입력 180,186 · 출력 1,915토큰, $0.190(호출당 약 $0.0030, 입력 $1·출력 $5 / 백만 토큰) | — |

틀린 3건은 모두 여러 가게 사진이었다. 원본을 다시 확대해 보니 2건은 **라벨 작성자(Claude)의 오류**였다.

- `x-street-9619`: 가운데 노란 간판에 작은 "일반음식점" 표기가 있고 주된 매장이다. 모델의 식당·일반 설명이 맞다.
- `x-insadong-signs`: 위쪽 큰 간판이 "인사인해 차와 전통주"다. 모델의 카페·일반 설명도 타당하고, 아래 필방 간판도 커서 판단 불가도 타당한 애매한 사례다.
- `x-street-9609`(드럼학원·세탁소·학원이 나란히 있음): 모델은 미지원으로 답했다. 보이는 가게가 모두 미지원 업종이라 사실과 맞지만, 설계 규칙(대상이 모호하면 판단 불가) 기준 기대값은 그대로 두었다.

보정 라벨 결과는 같은 응답을 다시 집계한 것이다(추가 호출 없음, `set/summary-corrected.json`). 결과를 본 뒤의 라벨 수정이므로 두 값을 함께 적는다.

본죽 대신 김밥천국 간판의 "죽" 표시로 혼동을 시험했다. 김밥천국 2장은 모두 분식으로 답했고 죽 전문점을 고르지 않았다.

### 4.3 Worker 경유 (배포 버전 `a0684ca4`, `worker-check.jsonl`)

- 실제 사진 4장(김밥천국 → 식당·분식, 조개먹는돼지 → 식당·고깃집, 약국 → 약국·일반, 에뛰드 → 미지원)이 모두 200으로 돌아왔다. 지연은 1.75~2.83초였다.
- 같은 요청 ID로 다시 보내면 캐시(`X-Result-Source: cache`)에서 127ms에 같은 응답이 왔고, 추가 OpenAI 호출은 없었다.
- 버전을 위조한 요청은 `409 TAXONOMY_VERSION_MISMATCH`로 거절됐다.
- `/health`는 ok였고, 인증 없는 요청은 두 경로 모두 401이었다.
- 확인용 토큰은 sub `phase20-check`로 1시간 동안만 유효하다.

### 4.4 해석과 한계

- 소규모(57장) 인터넷 사진 개발용 평가이고 라벨은 AI 초안이다. 일반 정확도를 보장하지 않는다.
- 상세 설명 기대 사례가 15장뿐이다. 횟집·국수·전통찻집 외관 사진은 확보하지 못해 이 설명들의 선택은 검증되지 않았다.
- 여러 가게가 보이는 사진에서 모델은 판단 불가보다 가장 눈에 띄는 가게를 고르는 경향이 있다. 지시문이 "주된 매장은 판단해도 된다"고 허용한 범위와 맞물린다. 실제 거리 촬영에서 다시 볼 항목이다.
- 합성 흐림·자르기는 실제 흔들린 사진을 대신하지 않는다.

## 5. 실기기에서 발견한 결함과 수정 (2026-10-28)

사용자 휴대폰에서 촬영 → 미리보기까지는 됐지만, 전송하면 "Could not prepare this photo"가 떴다.

- **원인**: 최신 Android의 JPEG 인코더(`Bitmap.compress`)가 sRGB 출력에도 ICC 색상 프로필(APP2, 552바이트)을 넣는다. 서버의 사진 검사(FM-04)는 APP1~15 세그먼트를 메타데이터로 보고 415로 거절하고, 앱은 이 오류를 사진 준비 실패 문구로 보여 준다. API 26 인코더는 프로필을 넣지 않아 에뮬레이터 회귀에서는 드러나지 않았다. **같은 정규화기를 쓰는 현장 미션도 실제 휴대폰에서는 같은 이유로 실패했을 결함**이다(17C·17D는 실기기 미검증).
- **RED**: `PhotoNormalizerTest.outputPassesTheServerJpegRules`(서버 규칙을 옮긴 검사, Display P3 원본) — API 33 관리 기기에서 `segment 0xE2 (552 bytes)`로 실패(`red-jpeg-api33.log`). `JpegMetadataTest` 3개 — 함수 없음으로 실패(`red-jpeg-jvm.log`).
- **수정**: `JpegMetadata.strip`이 인코더 출력에서 APP1~15·COM을 제거한다(스캔 이후는 그대로). 그리는 비트맵이 sRGB라 색은 변하지 않는다.
- **GREEN**: JVM 3·0, API 33 PhotoNormalizerTest 4·0(`green-jpeg-api33.log`), JVM 전체 check 통과(`jvm-check-2.log`).
- **통합 확인**: 에뮬레이터 API 26과 API 37에서 카메라 앱 촬영 → 미리보기 → 전송 동의 → 배포 Worker → OpenAI → 결과 화면까지 동작했다(가상 장면이라 둘 다 "판단 불가", Worker 로그 200, 입력 약 2.9천·출력 28토큰). 실제 휴대폰 재확인은 사용자 재시험이 필요하다.

## 6. 실기기 확인과 화면 디자인 수정 (2026-10-28)

- **실기기**: 수정 APK로 사용자 휴대폰에서 촬영 → 전송 → 결과까지 동작했다. 봉구스밥버거 외관(모니터에 띄운 블로그 사진을 휴대폰으로 촬영)을 식당 + 버거(BURGER) 설명으로 답했다. 사용자 제공 화면 캡처 1건이 증거이며, 여러 장의 체계적인 실기기 시험은 아니다.
- **디자인**: 첫 화면이 기본 Material 위젯을 나열한 문서 같은 모양이라는 사용자 지적에 따라 앱의 디자인 체계로 다시 만들었다. AppBar와 뒤로 아이콘, 파란 안내 카드(아이콘·제목·"Internet required" 칩), 번들 거리 사진의 "Good example" 카드, 둥근 사진 카드(분석 중에는 사진 위 진행 표시), 정답 화면과 같은 회색 결과 카드(상태 칩·큰 업종명·설명·구분선 아래 일반 특징 안내), 미지원·판단 불가 칩, 오류는 공용 `ErrorNotice`, 하단 고정 버튼, 데모 접근은 아래쪽 보조 링크. 판단 불가·미지원 결과의 버튼은 "Retake", 업종 결과는 "Explain another shop". en/ja 문구 6개를 추가했다(일본어 draft).
- **검증**: API 37 에뮬레이터에서 안내·미리보기·분석 중·결과 화면을 캡처해 확인했고(상세 설명 결과 카드는 임시 캡처 테스트로 확인 후 삭제), JVM 전체 check 통과(`jvm-check-3.log`), 해석 계측 2·0(`api37-interpret-design.log`).

## 7. UI/UX 개선 (2026-10-28 사용자 요청)

API 호출·프롬프트·서버 계약·검증·재시도는 바꾸지 않았다. Terra 응답은 상태·업종 ID·설명 ID·설명 수준뿐이며, 화면 문장은 번들 문구에서 온다.

- **결과 위계**: 설명 ID마다 번들 문구에 짧은 제목(`title`, 예: "Korean porridge restaurant" / "韓国粥（チュク）の専門店")을 추가했다. 응답 ID로 고르는 앱의 검증된 문구라 API 계약 밖의 정보를 만들지 않는다. 상세 결과는 업종을 작은 칩, 제목을 크게, 설명을 본문 크기(16sp, 줄 간격 25sp)로 보여 준다. 일반 결과는 "Shop type" 칩과 업종명 제목, "정확한 종류는 사진으로 확인되지 않음" 보조 문구를 쓴다. 회색 카드를 없애고 주의 문구는 구분선 아래 보조 정보로 내렸다. 설명문 첫 문장이 제목과 겹치지 않도록 en/ja 설명을 다듬었다(일본어 draft).
- **시작**: "Discover what this shop does" 제목과 한 줄 설명, 크게 보이는 "Good example" 사진, 촬영 요령 체크 3개(한 가게, 읽히는 간판, 외관). 인터넷 안내는 촬영 버튼 아래 보조 문구.
- **분석 중**: 사진 위 어두운 막을 없애고 사진 아래에 진행 표시(불확정)와 "몇 초 걸린다"는 안내만 둔다. 가짜 진행률·단계 없음. 하단은 취소 버튼(기존 `leave`).
- **판단 불가·미지원**: 아이콘 원, 짧은 제목·안내, 판단 불가에는 촬영 요령 체크(원인 진단이 아닌 일반 안내), 미지원에는 지원 업종 칩. 버튼은 다시 찍기. 시스템·네트워크 오류는 공용 오류 상자로 구분.
- **데모 접근**: "Demo access saved" 문구를 없앴다. 상단 바의 설정 아이콘으로 열고, 토큰이 없을 때만 안내 띠를 보여 준다. 접근 기능은 그대로다.
- **깜빡임**: 사진 위치를 단계마다 유지하고 내용 영역에 크기 애니메이션을 둔다.
- **검증**: `ShopTaxonomyAdapterTest`에 제목 계약(모든 설명에 en/ja 제목, 일본어 제목이 비면 항목 전체 영어)을 먼저 추가해 RED(`red-title.log`) 후 GREEN(`green-title.log`). JVM 전체 check(`jvm-check-ux.log`), API 37 해석 계측 2·0(`api37-interpret-ux.log`), 현장 미션 계측 5·0(`api37-mission-ux.log`). 실제 앱 API 37 영어(시작·미리보기·분석 중·판단 불가)와 일본어·글자 200%·320dp(시작·판단 불가)를 캡처해 확인했고, 성공·일반·미지원 결과는 번들 문구로 그린 임시 캡처 테스트로 영어와 일본어 200%·320dp를 확인한 뒤 삭제했다.
- **미확인**: 실제 가게를 찍은 성공 화면의 휴대폰 렌더링, TalkBack 음성 낭독.

## 8. 해석 결과 보관 — My words › Shops (FR-42, 2026-10-28 사용자 요청)

"찍은 사진을 한 번 보고 마는 게 아니라 기록·보관 탭에서 다시 볼 수 있게" 요청으로 추가했다. 서버·API·지시문·검증·재시도는 바꾸지 않았다. 설계는 [설계서 8절](../../../docs/superpowers/specs/2026-10-28-sign-interpreter-design.md), 요구는 PRD 16절 FR-42·IN-08 수정·AC-47.

- **보관**: 화면에 표시된 업종 결과(IDENTIFIED)만 자동 보관한다. Room 스키마 v3 `shop_interpretations`(ID·수준·taxonomy/모델 버전·저장 시각, 문장·언어 열 없음)와 `files/shops/<requestId>.jpg`. `MIGRATION_2_3`은 표 추가만 한다. 요청 ID당 한 행이라 재생성·복원 시 사본이 생기지 않는다. 미지원·판단 불가·오류·번들에 없는 ID는 보관하지 않는다.
- **화면**: My words 상단 Words/Shops 전환(선택 상태는 상세를 다녀와도 유지). Shops는 최신순 카드(썸네일·제목·상세 업종·저장 시각), 비었으면 "Explain a shop". 상세는 실시간 결과와 같은 `ShopMeaning`(업종 칩·제목·설명·주의 문구)과 사진·저장 시각, 상단 휴지통 → 확인 후 삭제. 결과 화면에 "Saved in My words › Shops" 안내. 일반 설명 카드에서 업종명이 제목과 겹쳐 두 번 보이던 것을 캡처에서 발견해 상세 수준일 때만 업종을 붙이도록 고쳤다.
- **문장·언어**: 다시 볼 때 ID로 앱 언어의 번들 문구를 찾는다. taxonomy 버전이 다르거나 모르는 ID면 다른 설명으로 바꾸지 않고 "이 버전에서 표시할 수 없음"을 보인다.
- **삭제·초기화**: 항목 삭제는 행과 사진을 함께 지운다. 학습 초기화(`MissionPrivacyPort`)가 보관한 가게 전체도 지우며, 초기화 안내 문구(en/ja)에 이를 적었다.
- **문구**: en 13개 추가·초기화 안내 1개 수정, ja 같은 키 draft. `localization-review.csv` 해시만 갱신(draft 유지).

| 요구 | 테스트 |
| --- | --- |
| FR-42 보관·재시작·최신순 | `ShopHistoryStoreTest.aSavedShopAndItsPhotoSurviveAReopenNewestFirst` |
| FR-42 1회·IDENTIFIED만·경로 거절 | `ShopHistoryStoreTest.theSameRequestIsKeptOnceAndOnlyIdentifiedResultsAreKept` |
| FR-42 삭제·초기화 | `ShopHistoryStoreTest.deleteAndClearRemoveRowsAndPhotos`, `SavedShopsTest.resetRemovesSavedShops` |
| AC-47 v2→v3 | `ShopHistoryStoreTest.versionTwoUpgradesWithAnEmptyShopList`, `SchemaExportTest.versionThreeAddsSavedShopsWithoutLanguageColumns` |
| 자동 저장·중복 없음 | `InterpretViewModelTest.anExplainedShopIsSavedOnceWithItsPhoto`, `onlyAShownExplanationIsSaved` |
| 목록→상세→삭제, Back | `SavedShopsTest.aSavedShopOpensAgainAndCanBeDeleted`, `backFromASavedShopReturnsToShops` |
| 결과 화면 안내(ja·200%·320dp) | `InterpretResultLayoutTest` |

TDD 증거(`artifacts/phase-20/history/`): 저장소 RED `red-store-compile.txt`(클래스·마이그레이션 없음) → GREEN `green-store-api37.txt`(API 37 5·0), ViewModel RED `red-viewmodel.txt`(생성자·상태 없음) → GREEN `green-viewmodel.txt`(10·0), 화면 `ui-api37.txt`(API 37 7·0). 첫 전체 회귀(`regression-api26.txt`)에서 `AtomicCommitTest.newerSchemaFileIsReportedAndKept`가 실패했다: "더 새 스키마" 버전을 3으로 하드코딩해 둔 테스트라 v3가 현재 버전이 되자 의미를 잃었다. 현재 버전+1로 바꿔 다시 돌렸다. 최종: JVM 333·0(`jvm-final.txt`), API 26 data 46·0(`regression-api26-2.txt`), app 90·0·건너뜀 2(`regression-api26-app.txt`, 두 실행이 한 에뮬레이터에서 겹쳐 파일 잠금으로 중단된 회차를 버리고 단독 재실행). 실제 앱 API 37 영어 캡처(목록·상세·삭제 확인·빈 화면)는 임시 캡처 테스트로 확인한 뒤 테스트를 삭제했다.

미확인: 실제 휴대폰에서 촬영→보관→다시 보기 한 바퀴, 일본어 캡처, TalkBack.

## 9. 디자인 평가 후속: 보이지 않던 버튼과 현장 미션 화면 (2026-10-28 사용자 요청)

전체 화면을 캡처해 평가하던 중 결함을 찾았다.

- **결함**: Android 8(API 26)에서 퀴즈의 "Start quiz"가 흰색으로만 보였다(UI 트리에 있고 누르면 시작됨). 홈 아래의 "Field missions" 배경, Quiz 타일 테두리도 같은 증상이었다. 공통점은 `clip → background → alpha(enabled ? 1 : 0.4)` 순서다. 데이터를 읽은 뒤 `enabled`가 바뀌어 alpha 레이어가 갱신되면, API 26에서 그 아래 같은 레이어에 그린 배경이 사라졌다.
- **RED**: `ButtonPaintTest`(실제 픽셀을 읽어 칠해진 비율 확인). Start quiz 0.0, Field missions 0.02로 실패(`design-fix/red-paint-api26.txt`).
- **수정**: `PillButton`은 그래픽 레이어 대신 색에 투명도를 준다(배경·글자 색 × 0.4). 홈 `Tile`·`QuizTile`과 `DangerButton`은 alpha를 맨 바깥으로 옮겨 배경까지 감싸게 했다(이미 정상인 듣기 버튼과 같은 구조). GREEN(`design-fix/try1-paint-api26.txt`, 2·0). 실제 앱 캡처로 세 곳 모두 정상 확인.
- **현장 미션 화면**: 해석기와 같은 틀로 바꿨다. 아이콘 뒤로가기·제목 상단 바와 설정 아이콘(데모 접근)을 쓰고, 제목+설명 머리말을 둔다. 미션은 번호 원이 붙은 회색 카드로, 고른 미션은 위쪽 파란 카드("Your mission")로 보인다. 사진은 둥근 사진 영역에 놓는다. 확인 중에는 진행 표시를 보인다. 오류는 공용 오류 상자와 재시도/새 확인 동작으로 처리한다. 결과는 상태 원·제목·한국어·뜻·저장 안내 순서이고, 그 아래 "다른 미션"과 "다시 찍기"를 둔다. "Demo access saved" 문구와 텍스트 "Back"을 없애고, 토큰이 없을 때만 안내 띠(해석기와 공용 `AccessNeeded`)를 보인다. ViewModel·서버 호출·흐름은 바꾸지 않았다.
- **문구**: en/ja `mission_start_title`·`mission_start_body`·`mission_label`을 추가했다(ja draft). 쓰지 않게 된 `mission_back`·`mission_access_ready`는 삭제했다. CSV는 해시만 갱신했다.
- **회귀**: JVM 333·0, API 26 app 계측 92·0·건너뜀 2(`design-fix/regression-api26.txt`).
- **미확인**: API 37·실제 휴대폰에서의 미션 화면, 일본어 캡처, TalkBack.

## 10. 색·아이콘 정리: 글자 위주 화면 줄이기 (2026-10-28 사용자 요청)

사용자는 프로토타입 느낌의 원인을 두 가지로 짚었다. 연파랑·회색·흰색 세 가지 색만 쓰는 것, 그리고 아이콘 없이 글자 위주인 UI다. 아이콘과 색이 있는 홈은 덜 그렇다는 판단이다. 기능·흐름·문구 의미는 바꾸지 않고 겉모습만 고쳤다.

- **기능 색(`SignSwipeColors.*Hue`)**: 해석기 청록, 미션 황토, 퀴즈 보라, 복습 분홍, 전체 보기·목소리 파랑, 설정 회색. 연한 바탕과 진한 잉크 한 쌍으로, 아이콘 타일·칩·라벨에만 쓰고 큰 배경에는 쓰지 않는다.
- **아이콘 17개**를 기존 24px 선 스타일로 추가했다: camera, flag, shuffle, target, folder, globe, check-circle, help, store, cup, bread, grill, pill, hanbok, utensils, basket, meat. 공용 `IconBadge`·`SectionTitle`을 만들고, `PillButton`에 선택 아이콘을 붙일 수 있게 했다.
- **홈**: "What's this shop?"·"Field missions"를 한 줄 전체 버튼에서 복습·전체 보기와 같은 반반 타일로 바꿨다(카메라·깃발 아이콘, 한 줄 설명 추가). 타일 아이콘에 기능 색을 넣었고, Quiz 타일은 보라색이다.
- **퀴즈**: 모드마다 아이콘(섞기·과녁·폴더)을 넣었다. Start quiz 버튼에 재생 아이콘을 붙였다.
- **설정**: 섹션 제목에 아이콘(스피커·체크·지구본)을 넣었다. 줄 항목에는 도움말·휴지통 아이콘을 넣었다.
- **현장 미션**: 번호 대신 미션별 아이콘(컵·빵·불판·약·한복)을 쓴다. 고른 미션 카드는 미션 색이다. Take photo 버튼에 카메라 아이콘을 붙였다.
- **해석기·가게 기록**: 업종 칩에 업종 아이콘과 청록색을 넣었다. 촬영 버튼에 카메라 아이콘을 붙였다. My words의 Words/Shops 전환에 책·가게 아이콘을 넣었고, 빈 화면에는 청록 가게 아이콘을 쓴다.
- **문구**: en/ja `interpret_tile_detail`·`mission_tile_detail`을 추가했다(ja draft). CSV는 해시만 갱신했다.
- **회귀**: JVM 333·0, API 26 app 계측 92·0·건너뜀 2(`design-fix/icons-regression-api26.txt`).
- **확인**: API 26 실제 앱 캡처 9장(홈·퀴즈·설정·미션·해석기·Shops·가게 상세)을 찍었고, 임시 캡처 테스트는 삭제했다.

## 11. 선명한 파랑(B안)·퀴즈 위치·복습 빈 상태 (2026-10-28 사용자 요청)

- **색**: 주 색이 채도 약 36%의 회청색(`#4F76A6`)이라 버튼이 비활성처럼 보였다. 사용자가 비교 시안 세 가지 중 B안(선명한 파랑)을 골랐다. 이후 미리보기 APK로 확인했다. 테마 파일의 파랑 계열만 바꿨다: accent `#2F6FEB`, accentInk `#2563D9`, navy `#1F5BD8`, accentSoft·accentCard는 맑은 하늘색이다. 흰 글자 대비는 약 4.6:1이다. 기능 색(청록·황토·보라·파랑)도 함께 조금 더 선명하게 했다.
- **홈**: 퀴즈를 학습 카드 바로 아래(한 줄 전체)로 옮겼다. 그 아래 복습·전체 보기·해석기·미션 네 타일이 2×2로 맞아떨어진다.
- **복습 빈 상태**: 퀴즈의 Mistakes 모드와 홈의 Review(스와이프 복습) 타일이 둘 다 "복습"으로 읽힌다. 게다가 0개일 때 타일이 흐려져 사용자가 퀴즈가 꺼진 것으로 오해했다. 이제 Review 타일은 항상 누를 수 있다. 0개면 설명이 "All caught up"으로 바뀌고, 누르면 "Nothing to review yet" 안내(이유 설명 + "Take a quiz"/"OK")를 띄운다. 세션은 만들지 않는다.
  - RED `HomeViewModelTest.reviewWithNothingToReviewExplainsInsteadOfStarting`(`red-review-empty.txt`, 상태 없음으로 컴파일 실패) → GREEN 14·0. `StartSessionTest.homeShowsCountsTenSevenThree`에 안내 열기·닫기를 추가했다(API 26 5·0, `green-review-empty.txt`).
- **회귀**: JVM 334·0, API 26 app 계측 92·0·건너뜀 2(`palette-review-regression-api26-2.txt`). 첫 실행은 에뮬레이터가 도중에 꺼져(device offline) 중단되어, 다시 켜서 재실행했다.
- **문구**: en/ja `review_tile_none`·`review_empty_*` 5개를 추가했다(ja draft). CSV는 해시만 갱신했다.

## 12. 남은 일

| 항목 | 상태 |
| --- | --- |
| 실기기(AC-46) | 5절 결함 수정 뒤 휴대폰 1건 정상(6절). 여러 업종·실제 거리 다중 매장·TalkBack 등 체계적 실기기 시험은 남음 |
| 일본어 감수 | 업종·설명·UI 문구 draft. release 빌드가 막힌다 |
| 평가 라벨 사람 검토 | AI 초안. 보정 2건 포함 사람 확인 필요 |
| 평가 보강 | 본죽·횟집·국수·전통찻집·실제 흔들림·실제 거리 다중 매장 사진 |
| 운영 | 사용자별 무료 횟수·결제 등은 사용자 결정 전이라 미구현. 쿼터 인스턴스만 분리해 두었다 |
| 가게 보관(8절) | 자동 검증 완료. 휴대폰 실사용 확인·일본어 감수 남음 |
