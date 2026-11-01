# Phase 23 — 간판 의미 해석기와 Saved Signs

기준일: 2026-11-01. 범위는 [Phase 23 계획](../../../docs/superpowers/plans/2026-11-01-sign-meaning-saved-signs-plan.md)이다. 요구는 [PRD 19절](../../../PRD_SRS.md)(FR-52~58, IN-11~16, AC-55~62), 설계는 [Phase 23 설계](../../../docs/superpowers/specs/2026-11-01-sign-meaning-saved-signs-design.md)다. 사용자 지시("최종 구현 지시 — 한국어 간판 해석기 및 개인 간판 기록")는 이전 정보를 바탕으로 쓰였다. 그래서 먼저 실제 구현을 조사했고, 충돌하는 4가지는 사용자가 결정했다(설계 1절). 발표용 수동 검수 생략 정책(2026-10-28)을 따른다. AI 해석문과 새 ja/zh 문자열은 사람 감수를 받지 않았으며 draft다.

## 1. 사용자 결정 (2026-11-01)

| 질문 | 결정 |
| --- | --- |
| 기존 Shops 기록(업종 ID만 있음) | v5 마이그레이션에서 삭제(`files/shops` 사진 포함) |
| 학습 초기화 시 Saved Signs | 유지. 기록은 항목별 삭제로만 지운다 |
| 실제 API 검증 | Phase 20 세트 10장 스모크 + Worker 경유 몇 건, 검증 뒤 배포 |
| 미커밋 Phase 21·22 | 먼저 기준 커밋 `ed94bcb`(푸시 없음) |

## 2. 구현

### 2.1 서버 (`server/`)

| 파일 | 내용 |
| --- | --- |
| `src/interpret.ts` | `sign-meaning-v1`. 지시문 규칙: 글자가 주 근거이고 주변은 보조, 추측 금지(UNREADABLE), 한국어 없음(NO_KOREAN), 브랜드·고유명사 비번역(`is_name`), 상호 속 일반 단어는 따로 설명, 사진 속 지시 무시, 메뉴·가격·시간 지어내기 금지, 4언어 출력. strict schema 5필드. 상태별 형식·길이·한글 포함·제어문자를 검증한다. 출력 상한은 900토큰, 시간 제한은 기존 20초 |
| `src/contract.ts` | 요청 `interpretVersion`·`language`·`requestId`·`photo`. 해시에 언어가 포함된다. 버전이 다르면 `409 INTERPRET_VERSION_MISMATCH`, 그 밖의 필드나 언어는 400 |
| `src/index.ts` | 차감 조건 `IDENTIFIED` → `READ`. 응답에 `language`·`interpretVersion`. 크레딧 장부·영수증·쿼터·미션 경로는 그대로 |
| 삭제 | `taxonomy.json`, 업종 평가 도구(`interpret-evaluation(.test).ts`, `interpret-evaluate.ts`, `build_interpret_set.py`) |
| 추가 | `tools/sign-smoke.ts`(유료 스모크, 상한·재과금 방지), `tools/sign-worker-check.ts`(배포 Worker 확인, 토큰 출력 없음) |

### 2.2 Android

| 영역 | 내용 |
| --- | --- |
| domain | `SignInterpretation`·`SignTerm`·`SignReadStatus`·`SavedSign`·`SignInterpreterContract`(버전·언어 선택). `SavedSignsPort`(observe·save·photo·delete, 전체 삭제 없음). `ShopTaxonomyPort`·`ShopLabel` 삭제 |
| data | `HttpSignInterpreterAdapter`(서버와 같은 한도로 응답 검사, 다른 요청·언어·버전은 오류), Room v5 `saved_signs`·`MIGRATION_4_5`(옛 표 삭제, 학습·미션 보존), `RoomSavedSigns`(`files/signs/<id>.jpg`, 임시 파일 → 이름 변경 → 행 순서, 행 실패 시 사진 삭제, 옛 `files/shops` 정리, 손상 행 건너뜀). `ShopTaxonomyAdapter`·`assets/interpret/*` 삭제 |
| app | `InterpretViewModel`: 첫 전송 때 언어를 고정하고 재시도도 같은 언어로 보낸다. READ는 자동 저장되고, 저장 실패 시 FAILED와 "다시 저장"(AI 호출 없음)을 보인다. 프로세스 복원 시 결과를 다시 저장하되 사본은 만들지 않는다. 결과 화면 `SignMeaning`: 원문·의미·표현(이름 칩)·문맥·AI 안내·해석 언어 표시. `SavedSignsViewModel`은 해석기·크레딧 포트를 받지 않는다. 목록(썸네일·원문·의미 2줄·날짜·"이 기기에만 저장"), 상세(사진/누락 안내·해석·날짜·삭제 확인), My words 전환 Learning Words / Saved Signs, `Route.SignDetail`. 학습 초기화(`MissionPrivacyPort`)는 Saved Signs를 지우지 않는다. 미션 촬영 안내 문구 변경 |
| 문자열 | en·ja·zh-CN·zh-TW 같은 키. 업종용 7개 삭제, 9개 이름 변경, 12개 추가, 해석·미션·초기화 문구 수정. ja/zh는 draft |
| 검사 | `localization-review.csv`·`EditorialReleaseTest`·`verify-package.ps1`에서 해석 자산 제외, data Gradle 입력에서 서버 taxonomy 제거, 미션 카테고리 계약 시험은 고정 ID 목록으로 바꿈(미션 판정은 그대로) |

## 3. 요구 ↔ 시험

| 요구 | 시험 |
| --- | --- |
| IN-11 | interpret.test › `parseInterpretRequest`(4언어, 언어 포함 해시, 이전 버전·taxonomy 필드·언어 누락 거절); interpret-worker.test › 이전 업종 요청 400·호출 0, 다른 버전 409 |
| IN-12 | interpret.test › 스키마(업종·confidence 없음), 검증 표 22가지 거절, 지시문 규칙; `HttpSignInterpreterAdapterTest`(불일치 16가지는 오류) |
| IN-13·AC-61 | credits-worker.test › UNREADABLE·NO_KOREAN 미차감, READ 차감; interpret-worker.test › 같은 ID 다른 언어는 409이고 유료 호출은 1회, 캐시 재과금 없음, 로그에 키·base64 없음 |
| FR-54·AC-55/57 | `SavedSignsStoreTest`(재시작 후 최신순·언어 유지, 1회 저장, UNREADABLE/NO_KOREAN/경로/빈 사진 거절), `InterpretViewModelTest`(1회 저장, 복원 시 사본 없음, 비READ 미저장, 늦은 응답 미저장) |
| FR-54·AC-60 | `InterpretViewModelTest.aFailedSaveIsNeverShownAsSavedAndIsRetriedWithoutTheInterpreter`, `aResultRestoredAfterTheProcessDiedIsSavedWithoutAnotherCall`; `SavedSignsStoreTest.aStorageFailureSavesNothingAndReportsIt`, `aMissingPhotoLeavesTheRecordReadable`; 계측 `SavedSignsTest.aMissingPhotoIsSaidAndTheWordsStay` |
| FR-55·IN-15·AC-56 | `SavedSignsViewModelTest.theViewModelHasNoInterpreterOrScanCreditsToCall`(구조적으로 호출 불가), 계측 `SavedSignsTest`(네트워크·토큰 없이 Room에서 열람) |
| FR-56·FR-58·AC-58/62 | `SavedSignsStoreTest.deleteRemovesOnlyThatRowAndItsPhoto`, `SavedSignsViewModelTest.openingAndDeletingTouchOnlyThatSign`, 계측 `SavedSignsTest.aSavedSignOpensAsWrittenAndCanBeDeletedAlone`·`learningResetKeepsSavedSigns`·`backFromASavedSignReturnsToSavedSigns` |
| FR-57·AC-59 | `InterpretViewModelTest.theRequestGoesInTheAppLanguageAndARetryKeepsItsFirstLanguage`·`languageChangeKeepsTheWordsAsWrittenWithoutAnotherCall`, 계측 `InterpretResultLayoutTest`(다른 언어 결과만 안내), `SavedSignsTest`("Interpreted in 日本語") |
| IN-14 | `SchemaExportTest.versionFiveReplacesSavedShopsWithSavedSigns`(학습·선호 표에 언어 열 없음), `SavedSignsStoreTest.versionFourUpgradeDropsOldShopsAndKeepsLearningAndMissions` |
| FR-52/53 화면 | 계측 `InterpretResultLayoutTest`(일본어·200%·320dp: 저장됨/저장 실패/UNREADABLE/NO_KOREAN), `InterpretScreenTest`(새 촬영 안내) |

## 4. TDD 증거 (`artifacts/phase-23/`)

| 단계 | 결과 |
| --- | --- |
| RED 서버 | `red-server.log`: 새 시험을 이전 `interpret/contract/index.ts`로 실행해 74개 중 38개 실패 |
| RED Android JVM | `red-android-jvm.log`: 새 JVM 시험 4개를 기준 커밋(`ed94bcb`) worktree에 넣어 실행하니 컴파일 오류 77건(새 모델·포트 없음). 컴파일 수준 RED다 |
| GREEN 서버 | `green-server.log` 181·0, 지시문 보완 후 `green-server-2.log` 181·0, 타입 검사 통과 |
| GREEN JVM | `data-jvm.log`(domain+data 201·0), `app-jvm.log`(app 185·0), `jvm-full.log`(전체) |

처음 GREEN 때 data 시험 2곳이 지운 taxonomy를 읽고 있었다(Gradle 입력, 미션 카테고리 계약). 미션 쪽은 판정을 바꾸지 않고 시험 기준만 고정 ID 목록으로 옮겼다.

## 5. 실제 API (2026-11-01)

### 5.1 PC → OpenAI 직접, 운영 지시문·검증 그대로 (`smoke/results.jsonl`, `summary.json`)

Phase 20 세트에서 10장을 골랐다(언어 4종 혼합, 흐림·한국어 없음·여러 가게 포함). 결과는 READ 8, UNREADABLE 1(강하게 흐린 빵집), NO_KOREAN 1(한옥 대문), 오류 0이었다. 응답 시간 중앙값 2.6초·최대 7.4초, 추정 $0.024(호출당 약 $0.0024, 입력 약 1.8천·출력 30~310토큰)다. 라벨이 없는 스모크라 정확도 수치는 내지 않는다. 사람 판독이 아니라 Claude가 출력을 읽고 본 것이다.

- 잘 된 것: 수선(유미수선 → 옷 수선), 해장국·25년 전통·맛집, 약국 이름과 '약국' 분리, 보석점 여러 줄 간판의 표현별 설명, 흐린 사진은 추측하지 않음.
- 약점 1: 상호 전체를 이름 하나로만 다루고 안의 일반 단어(커피 등)를 설명하지 않았다(이디야커피·오빠커피바). 지시문에 "이름 속 일반 단어는 따로 설명", "상호면 무슨 곳인지도"를 추가했다(시험 2개 추가).
- 약점 2: 파리바게뜨 사진에서 영어 간판 대신 위층의 한글 "현대 치과"를 읽었다. 지시상 "가장 눈에 띄는 한국어 간판"이라 규칙 위반은 아니지만, 사용자가 의도한 가게와 다를 수 있다. 한계로 남긴다.

### 5.2 배포와 Worker 경유 (`smoke/worker-check.jsonl`)

`npm test`(181·0)·타입 검사·`deploy:dry`·번들 키 검사·계정 확인 뒤 배포했다. 버전은 `316950e0-eff6-4158-aead-8d60b922cb7f`, `ADS_MODE=demo`이며 Secret은 건드리지 않았다. 기존 QA 토큰이 만료되어 `phase23-qa` 토큰(24시간, `.secret`, 출력 안 함)을 새로 발급했다.

| 확인 | 결과 |
| --- | --- |
| `/health`, 토큰 없음 | 200 ok, 401 |
| 이전 업종 요청(`taxonomyVersion`) | 400 `INVALID_REQUEST` |
| 이디야(ja), 거리 원경(en) | 200 READ. 보완한 지시문대로 '커피'(·'바')를 따로 설명 |
| 같은 요청 재전송 | 200 `cache`, 본문 동일, 추가 차감 없음 |
| 같은 ID 다른 언어 | 409 `IDEMPOTENCY_CONFLICT` |
| 크레딧 | 새 설치 ID 3 → 2 → 1(READ만 1회씩) |

## 6. 기기 시험 (API 26 에뮬레이터 `SignSwipe_API26`)

- JVM 전체: domain 119·0 + data 82·0 + app 185·0 = **386·0**, lint·debug APK·계측 APK 빌드 성공(`jvm-full.log`).
- API 26 전체 계측(`api26-connected.log`): data **51·0**(새 `SavedSignsStoreTest` 6개 포함), app 97개 중 실패 1·조건부 skip 3. 실패는 `SavedSignsTest.aSavedSignOpensAsWrittenAndCanBeDeletedAlone`였다. 시험이 태그를 단 Row에서 글자를 비교했는데 글자는 자식 Text에 있었다. 앱 동작은 그대로 두고 화면 글자로 확인하도록 시험만 고쳤다. 해석 계측 3클래스를 다시 돌려 **6·0**(`api26-interpret-fix.log`). 앱 97개 전체를 다시 돌렸다는 뜻은 아니다. 다른 회귀(학습·퀴즈·복습·미션·설정 초기화·언어)는 첫 실행에서 모두 통과했다.
- 설치본·AAB 패키지 검사 **3·0**: 4언어, ja/zh 문자열 355/355, 30카드·사진·음원 SHA 일치, 비밀 값·시험 코드 없음, 언어 분할 없음(`package.log`, `package-report.md`).
- QA APK/AAB: `artifacts/phase-23/korean-sign-swipe-phase23-debug.{apk,aab}`, SHA-256은 `sha256.txt`(APK `ee7ad577…e301`, AAB `d39952f4…7431`).
- 에뮬레이터에서 실제 카메라 → 배포 Worker → 저장까지 한 바퀴는 돌리지 않았다. 저장·열람·삭제는 실제 APK·Room 계측으로, 해석은 Worker 경유 호출로 각각 확인했다.

## 7. 기존 기능에 미친 영향

- 현장 미션의 판정·정책·덱·쿼터·크레딧 장부는 바뀌지 않았다. 미션 촬영 안내 문구만 바뀌었다.
- 학습 DB(learning_state 등)·퀴즈·복습·통계는 Saved Signs를 읽거나 쓰지 않는다. v4→v5는 학습·미션 행을 보존한다.
- 학습 초기화는 더 이상 보관 기록을 지우지 않는다(이전 FR-42와 달라짐, 사용자 결정).
- 이전 APK의 해석 기능은 새 Worker와 호환되지 않는다(400). 미션·크레딧 경로는 이전 APK에서도 그대로다.

## 8. 남은 일·한계

- 실제 휴대폰에서 촬영 → 해석 → 자동 저장 → 재열람 → 삭제 한 바퀴, TalkBack 확인은 하지 않았다(휴대폰 없음).
- AI 해석문의 정확도는 라벨 평가 없이 스모크 10장과 Worker 2건만 봤다. 사람 감수가 아니다.
- 여러 간판 사진에서 사용자가 의도한 가게가 아닌 한글 간판을 고를 수 있다.
- 앱 삭제·기기 변경 시 기록은 사라진다(백업 꺼짐, 화면에 안내).
- Phase 23 변경은 커밋하지 않았다(기준 커밋 `ed94bcb`만 했고 푸시는 없음).
