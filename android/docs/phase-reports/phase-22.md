# Phase 22 — 30단어·간판 사진·단일 음성 두 속도·문제

## 2026-10-29 최종 결과 — C30 적용 완료

- 선택 C8개를 재사용하고22개를 추가 생성·적용했다. 모델/화자를 섞지 않았다. 5묶음 중 한 묶음은 경계가 불확실하여 같은 C로5단어 개별 복구했다(총10 TTS HTTP). 원본/분리프레임/출처/해시를 보존했다.
- WAV30개 구조·파형·중복해시 검사와 정답 미주입 전체30단어 전사 일치. `audio/c30-final/`의 waveforms·blind-all·usage-summary가 실제 증거다. 자연스러움의 사람 승인을 대신하지 않는다.
- Node107·0, JVM386·0 + lint/debug APK/AAB 성공. `node-final-20261029.log`, `build-final-20261029.log`.
- 선택 C30으로 API26 data49·0(30파일×두속도60회 디코딩 포함), 설정/Listen/오프라인 일본어4·0. `data-final-20261029.*`, `app-audio-final-green-20261029.*`. 앱 전체96개를 다시 돌렸다는 뜻은 아니다.
- 설정 시험은 Room값이 저장된 직후 UI가 아직 이전 선택을 표시할 수 있어 최초1실패했다. 저장값과화면선택을 모두 기다리도록 시험만 보정 후4·0이다. 앱 동작은 변경하지 않았다.
- 실제 APK·설치본·AAB언어분할/자산/키 비노출 패키지 검사3·0. `package-final-20261029.md`, `installed-package-final-20261029.md`. 갤러리와30/30상태 갱신.
- QA APK/AAB·SHA-256: `artifacts/phase-22/packages-final-20261029.json`. APK는 `korean-sign-swipe-phase22-debug.apk`이다. C8부분본과 구marin검증 기록은 아래 과거 이력으로 보존한다.
- 사용자 요청대로 추가 기능/추가 검사를 진행하지 않는다. 완료된 c-22 자동화는 삭제했다. 에뮬레이터·ADB·Gradle·Kotlin 종료. 커밋·푸시·서버배포·production서명 없음. 앱 이름/아이콘은 이 Phase 범위 밖이다.


## 발표용 완료 기준 변경 — 사용자 검수 생략 (2026-10-28)

사용자가 발표용 앱이므로 사용자 검수를 생략하기로 명시했다. 발표용 완료 판단에서 외부 시험자5명 관찰·독립 문안 감수·별도 사람 수동 검수를 필수 gate로 요구하지 않는다. 이 결정은 과거 문서의 사람 gate가 발표용 완료를 막는다는 지침보다 우선한다. 미수행 검수는 사용자 결정에 따른 생략으로 기록하며, 승인/통과/실제 사람 검토로 바꾸지 않는다. 번역 metadata와 CSV는 draft를 유지한다. 자동 회귀·30개 자산 완결·최종 APK 검사는 유지한다. 실제 디바이스 시연 동영상은 수업 평가 항목으로 별도 준비가 필요하다. production 서명/Play 출시 범위는 추가되지 않았다.


기준일: 2026-10-28. [설계](../../../docs/superpowers/specs/2026-10-28-learning-content-30-design.md)·[계획](../../../docs/superpowers/plans/2026-10-28-learning-content-30-plan.md)·PRD 18절. 사용자 요청에 따라 Android 학습 콘텐츠를 3분류 각 10단어로 완성한다. HTML 프로토타입과 서버의 미션·업종 데이터는 별도 범위로 보존한다.

## 완료한 것

| 요구 | 구현·검증 |
| --- | --- |
| CONTENT-30 | `docs/content/2026-10-28-vocabulary-30.json` 원천30개. 음식/가게·생활/여행·시설 각10. 유지13개 ID 보존, 신규17개에 새 ID 부여 |
| PHOTO-30 | 내장 imagegen으로 새 가상 거리 사진30장 생성. 목표 한글·해당 외관·실사풍을 Codex 비전으로 검수. PNG 원본/생성 기록은 artifacts, 앱은 JPEG30장(합계10,099,380바이트)과 SHA-256. 실제 점포·지역으로 주장하지 않음 |
| QUIZ-60 | en/ja/zh-CN/zh-TW 각30뜻·맥락과60문제(정의/상황2종). 독립 감수 전 draft. 혼동쌍4개는 같은 문제의 보기에 함께 넣지 않음 |
| UPGRADE-30 | 삭제 current/pending이 있던 세션의 cursor·결과·대기를 현재 카탈로그로 정합화. records/history/studyDays 보존. 보정 저장 실패 시 오저장 차단, 홈 읽기 재시도. 완료 요약에서 삭제 항목 제외. DB 스키마 변경 없음 |
| AUDIO-30 | 사용자 비교 청취로 C(`gemini-3.8-flash-lite-tts`, `ko-kr-concierge-5`, 한국어·서울말 여성 화자) 선택. 일반1.0/느림0.8·피치1.0, 물리30파일 공유. 기존 typecast/gemini 선택값 호환. 최종 생성·기기 검증 결과는 아래 갱신 |

제외한 학습 단어는 찻집·횟집·소품샵·기념품·사진관·한복대여·공방이다. 해당 ID를 새 단어에 재사용하지 않는다. 기존 학습 이력은 보존하고 현재 목록/새 문제에서만 제외한다. 별도 현장 미션의 한복대여는 그대로다.

## TDD와 검토 증거

로그·사진·음원 비교는 저장소 루트 `artifacts/phase-22/`에 있다(Git 제외).

- 콘텐츠: 기존20을 대상으로 `LearningCatalog30ContractTest` RED2 → 30자산 GREEN2. `content-{red,green-contract}.log`, `content-audit.json`.
- 오디오: 공유 음원/재생 속도 계약 RED → GREEN. 초기 OpenAI marin은 단어 전사가 가능했지만 사용자 청취에서 외국인 억양으로 거절되어 최종 채택하지 않았다. 단어 전사 통과를 자연스러움 승인으로 취급하지 않는다. C 샘플 비교는 `tts-native-comparison/`.
- 업그레이드: `CatalogUpgradeTest` 7개 중 결함 재현5개 RED, 보존2개는 처음부터 통과한 회귀 보호. 수정 후7·0, 순수 정합화3개·명령digest 추가 검증 통과. `catalog-upgrade-{red,green,codec-green}.log`.
- 패키지: 이전 Phase21 APK가 새30개 기준에서 실패함을 확인(`package-red.log`). 새 산출물 검사는 아래 기록한다.
- 별도 읽기 전용 리뷰: 카드3×10·4언어·문제 연결·혼동쌍·오디오해시와 업그레이드 정합화에 중대 결함을 찾지 못했다. 이는 사람의 번역 감수나 실제 휴대폰 검증이 아니다.
- 기존20카드 순수 도메인 fixture는 앱 번들30과 독립된 시험 데이터로 유지한다. 실제 자산 시험과 계측만30기준으로 갱신한다.

## 실행 결과

- JVM/lint/debug 1차 전체: domain119·0 + data86·0 + app181·0 = **386·0**, `jvm-full.log`, `jvm-summary.json`. `verifyEditorialRelease`의 별도 이전 실패 XML은 사람 감수 차단 증거이며 이386개에 포함하지 않는다.
- API26 앱 전체 1차95개: 실패2·조건부skip2. 두 실패는 구20개 기대값(`StorageWiringTest`)과 커진 기록 목록의 보이지 않는 빵집을 스크롤 없이 찾던 시험(`HtmlParityTest`)이었다. 보정 및 아래 신규 재시도 시험 뒤 관련10·0(`app-device-fixes.log`). 최신 결과를 시험별 합친 누적96개는 통과94·skip2·실패0(`app-device-summary.json`). 95개 전체를 다시 실행했다는 뜻은 아니다.
- API26 data 전체49·0(`data-device-full.log`, `data-device-full.xml`). 새30사진/4언어 자산·Room·오프라인 일반/느림 디코딩·피치 유지 포함. **이때 APK 음원은 아직 임시 marin30이었다.** 선택 C의30개 재생 검증을 대신하지 않는다.
- 추가 UI 결함: 학습 ReadFailure가 Retry를 제공하지 않던 것을 새 시험 RED(`read-retry-red.log`)로 확인하고 연결. 관련 GREEN은 위10개에 포함된다. 홈으로 돌아가 재시도하는 기존 경로도 유지했다.
- 화면/시험 보정 후 domain/app JVM300·0 + lint 성공(`jvm-ui-final.log`). C 전체 전환 후 data 자산 계약은 다시 확인해야 한다.
- Node 전체107개 중106통과·1실패(`node-all.log`): 실패는 **선택 C30개 완결 자산 계약**이다. 아직 C8/30이어서 의도대로 차단하며, 감추거나 완화하지 않는다.
- 현재 C8개(g01~g08) 생성 성공 후 Gemini 무료 등급 일일10회 제한(HTTP429)에 막혔다. 사용자가 한도 초기화 후 같은 C로 이어가기로 선택했다. 미채택 marin은 최종본에 섞지 않는다. C30개·최종 APK/AAB 패키지 검사는 **Blocked/일일 한도 대기**. 현재 소스/앱은 C8개만 있고 거절 marin 혼합0개다. 나머지는 명시적 AudioAvailability.Missing으로 처리한다. 에뮬레이터에 C8 부분본을 설치했으며 설정에8/30으로 표시한다(`settings.png`). 최종 APK로 전달하지 않는다.
- C8 부분본으로 실제 Media3 일반/느림0.8·pitch1/정상복귀 및 처음부터 재생2·0(`selected-c-device-green.log`), 설정/샘플/학습 중 C재생1·0(`selected-c-settings.log`). 첫 속도 시험은 아직 없는 g18을 사용해 실패했고 시험 데이터만 준비된 g06으로 바꿔 실제 파라미터 검증을 유지했다. 30개 전체 디코딩 계약은 완화하지 않았다.
- C8 부분 APK의 패키지 검사에서30카드/사진/언어/비밀검사는 정상이나 음원22개 부족으로 의도대로 실패(`package-pending.md`). 녹색 최종 패키지 결과가 아니다.
- 후속 작업은 이 대화의 자동 실행 `c-22`로 2026-10-29 16:10 KST 재개하도록 예약했다. C8개 캐시를 재사용하고 같은 C로 나머지22개를 묶음 생성/무음 분리하여 호출 수를 줄인다. 원본·분리 프레임·해시를 보존하고 분리 경계를 검증한다. 기존3단어 C 샘플의 무음분리와 정답 미주입 전사3/3은 `audio/batch-preparation/proof.json`에 있다. 새22개가 생성됐다는 뜻은 아니다. 정확한 명령/무손실 분리/완성 후 적용 절차는 `artifacts/phase-22/audio/batch-preparation/HANDOFF.md`에 있다. 예약 동작은 이 인계서를 읽고 `--batch-size 5 --max-requests 10 --max-cost-usd 0.20`을 사용한다.

## 계획과의 차이·남은 gate

초기 Gemini 기본 화자 생성은 무료 한도에 걸렸고, 대체 OpenAI marin은 사용자 청취에서 부적합 판정을 받아 폐기했다. 사용자가 새 한국어 화자3개를 비교하고 C를 직접 선택한 뒤 동일 화자·모델로30개를 생성한다. 모델을 섞어 채우지 않는다. 초기/폐기 음원은 artifacts 백업에만 보존한다.

4언어 편집·한국어 의미 독립 감수, 실제 휴대폰 통합/TalkBack, 시험자5명 관찰, 기존 AI 해석 평가 라벨 사람 검토는 여전히 미완료다. 사용자 C 샘플 선택은 모든30개 음원의 독립 감수나 프로젝트 전체 완료를 뜻하지 않는다. 커밋·푸시·서버 재배포·production 서명은 하지 않는다.
