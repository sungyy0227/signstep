# Phase 25 — 기능 첫 진입 안내·제작 문구 정리

## 2026-11-02 후속 — 안내창 디자인 보정

사용자가 기존 설명창이 프로토타입처럼 보인다고 지적해 [시각 보정 기준](../../../docs/superpowers/specs/2026-11-02-feature-guide-polish.md)을 적용했다. 기본 중앙 AlertDialog를 **흰색 하단 시트**로 바꾸고 앱의 기능별 아이콘/색·3개 번호 카드·큰 파란 확인 버튼·보조 Skip을 사용한다. 다시 보기 목록도 아이콘 카드 행으로 바꿨다. 단계 내용만 스크롤되고 확인/스킵은 고정된다. 기능·저장 키·확인 상태는 바꾸지 않았다.

기존 큰글자 계측 시험에 3단계 존재와 마지막 단계 스크롤 도달을 보강해 RED(단계 없음)를 확인했고, 보정 후 일본어200%에서 7개 안내 모두 통과했다. 최종 app 계측 지정21·0, JVM app193·0/data82·0, lint·APK/AAB·bundletool 성공. package3·0(ja/zh367/367·30개 자산 SHA). 새 JVM/계측 시험을 추가하지 않고 기존 시험을 보강했다. 4언어 모두 직접 작성한 3단계로 분리하며 번역 draft는 유지한다.

최신 산출물·로그·AI 확인 캡처·비교 페이지는 **`artifacts/phase-25/refined/`**다. 아래 본문 및 상위 폴더 산출물은 최초 기능 구현 이력이다.

- APK: `refined/signstep-debug.apk`, SHA256 `543eb7edbd389f9e2898f28865542a7b34717fd96770eef8bfecf4ff31bf7ea5`.
- AAB: `refined/signstep-debug.aab`, SHA256 `d425dd580787717238e636f6a252f3490abf7fe70f82c97e319da94b23084b4f`.
- UI: `refined/quiz-guide.png`, `guide-index.png`, `review.html`.
- 검증: `refined/red-layout.log`, `build-device.log`, `app-device.xml`, `package-report.md`, `verification-summary.json`.
- 커밋·푸시·서버 배포·유료 API 호출 없음. 작업 프로세스 종료 확인은 `refined/process-shutdown.json`에 기록한다.


작업일: 2026-11-01~02. 사용자 선택: **첫 실행은 스와이프만, 나머지는 기능 첫 진입 때 안내**. [설계](../../../docs/superpowers/specs/2026-11-01-contextual-guides-design.md)·[계획](../../../docs/superpowers/plans/2026-11-01-contextual-guides-plan.md), PRD 21절(FR-59~62·AC-63~68)을 따른다. 수동 검수는 사용자 결정으로 생략하며 번역은 draft다.

## 1. 결과

- 기존 첫 안내는 스와이프 학습만 설명한다. 퀴즈·현장 미션·간판 해석·전체 간판·학습 단어·Saved Signs·달력의 첫 진입에 각각 짧은 안내를 표시한다. 복습은 같은 스와이프이므로 별도 팝업 없음.
- 확인·Skip·바깥 누르기·시스템 뒤로 모두 해당 안내를 확인한 것으로 저장한다. 기기별 기능 버전 키를 별도 SharedPreferences에 보관하며 읽기/쓰기 모두 IO dispatcher에서 한다. 학습 DB·언어·크레딧·Saved Signs는 수정하지 않는다.
- 이미 확인한 안내는 앱 재실행·화면 재생성에도 자동 반복하지 않는다. 설정의 **Feature guides**에서 다시 열 수 있고 기존 **How swiping works**도 유지한다.
- 저장 실패는 사용을 막지 않고 현재 세션에서만 숨긴다. 다음 프로세스 실행에는 다시 표시될 수 있다. 다른 기능으로 이동한 뒤 늦게 끝난 읽기는 팝업을 띄우지 않는다.
- 첫 안내의 `AI-created`, 지역 라벨의 `fictional AI scene`, 음성 설정의 제작 방식 설명을 4언어에서 학습/재생 설명으로 정리했다. 단어 상세도 내부 생성·변경 이력 원문을 UI로 출력하지 않는다. 출처·fictional 메타데이터는 파일 안에 유지하며 실제 사진이라고 쓰지 않는다. AI 해석 오류 안내와 사진 외부 전송 동의는 유지한다.
- 이름 SignStep·선택 아이콘·30개 이미지/음원/단어·기존 기록·Worker 계약은 유지한다. 서버 배포·과금 API 호출·커밋·푸시는 없다.

## 2. 구성

| 영역 | 파일·역할 |
| --- | --- |
| domain | `FeatureGuide` 7개 ID와 `FeatureGuideStore` 포트 |
| data | `SharedPreferencesFeatureGuideStore`: 독립 파일, 기능별 Boolean commit, IO dispatcher |
| bootstrap | `GuidanceModule`: 생성자 DI |
| app | `FeatureGuidesViewModel`: 확인·스킵·재열람·늦은 읽기 차단. `FeatureGuidesHost`: 단일 Dialog/목록. 화면별 `FeatureGuideTrigger`와 설정 재열람 행 |
| 문안 | 4언어 strings, 설명팩 지역 라벨(revision 3). CSV는 8개 변경 파일의 해시만 갱신하고 draft 유지 |
| 계측 | 기존 기능 시험은 본 것으로 처리한 테스트 저장소를 주입하고, 전용 시험에서 미확인 상태로 돌린다. 실제 저장소는 별도 기기 시험과 정상 앱 프로세스 재시작으로 확인. 시험 저장소가 APK dex에 없는 것도 검사 |

## 3. 요구 ↔ 검증

| 요구 | 근거 |
| --- | --- |
| FR-59·AC-63/64 | `FeatureGuidesViewModelTest.everyGuideShowsOnceAndANewViewModelKeepsTheAcknowledgement`, UI `FeatureGuidesTest`(스킵·재진입·재생성·WORDS/SAVED_SIGNS 별도·시스템 뒤로) |
| FR-60·AC-66 | UI `settingsReplaysAGuideWithoutOpeningTheFeature`, 안내 VM은 저장 포트 외 학습/AI/크레딧 포트를 받지 않음 |
| FR-61·AC-68 | 기존 `BundledCatalogAdapterTest`의 일반 지역 라벨 계약, `RecordDetailTest`의 학습 문구 표시·생성 원문 미노출, APK의 지역 라벨 4언어 확인 |
| FR-62·AC-65/66 | VM 늦은 응답·이전 화면 leave·쓰기 실패 시험, 실제 `FeatureGuideStoreTest`, 정상 APK force-stop 후 재실행 확인 |
| AC-67 | 4언어 리소스 계약·기기 자산 검사, `FeatureGuideLayoutTest` 일본어 200%에서 7개 안내 확인 버튼 접근 |

## 4. RED·GREEN·검토

로그는 `artifacts/phase-25/`, 첫 문구 계약 RED는 `artifacts/phase-24/copy-cleanup/red.log`다.

- 기존 지역 라벨 계약을 새 요구로 바꾼 뒤 7개 중 1개 실패를 확인했다. 문구 변경 후 data JVM 전체82·0.
- 안내 VM 시험 8개를 먼저 추가했다. 구현 전 `red-guidance.log`는 새 모델/포트/VM 부재로 컴파일 실패한 RED다. 이후 8개 모두 통과.
- 최초 기기 지정21개는 20통과·1실패(`app-device-red.xml`). 설정에 재열람 행이 늘어나면서 `StreakFlowTest`가 화면 밖 Reset 행을 스크롤 없이 눌러 확인 창이 없었다. 같은 시험을 그대로 다시 돌려 재현(`streak-reproduced.log`)했고, 시험에 `performScrollTo()`만 추가했다. 제품 초기화 동작은 바꾸지 않았다. 최종 같은21개 전체 재실행·실패0.
- 독립 AI 코드 검토에서 안내 저장·생명주기·IO의 중요 결함은 없었다. 퀴즈 안내의 '답변 방식 선택'은 설정에서만 가능한 동작이라 4언어에서 빼고 시작 화면 동선에 맞췄다.

## 5. 최종 검증

| 확인 | 결과 |
| --- | --- |
| JVM | domain119 + data82 + app193 = **394·0**. 신규 안내8개 포함. 최종 실행 일부 domain은 Gradle UP-TO-DATE이며 전체 결과는 `verification-summary.json` |
| 빌드·lint | `final-build-device.log` 성공: check·debug APK/AAB·bundletool APK set |
| API26 data | 지정2·0: 실제 확인 상태 보관·새 어댑터 유지, 4언어 번들 자료 |
| API26 app | 지정21·0·skip0: 새 안내4, 기존 상세·시작·퀴즈·미션·해석·달력·설정. 앱 계측 전체를 다시 실행했다는 뜻은 아님 |
| 정상 앱 확인 | `onboarding.png/xml`, `quiz-guide.png/xml`; 실제 저장소를 사용하는 APK에서 Skip→force-stop→재실행→퀴즈 진입 시 안내 없음(`quiz-reopened.xml`) |
| 설치본·AAB 패키지 | **3·0**, ja/zh 각365/365, 30개 자산 SHA·비밀 값 미포함·언어 분할 없음(`package-report.md`) |
| 추가 패키지 검사 | 시험 안내 저장소/모듈이 dex에 없음, 4언어 지역 라벨 제작 문구 없음, 최종 SHA 기록(`verification-summary.json`) |

실제 휴대폰·사람 감수·외부 시험자 검수는 수행하지 않았으며 통과로 기록하지 않는다. 이번 작업에서 AI 정확도 평가나 서버 E2E를 추가 실행하지 않았다.

## 6. 산출물

- `artifacts/phase-25/signstep-debug.apk` — SHA256 `3916db118ab850d5d10a8412f63a7e7a5feda2d0379cad2faa1090ba84e8ec6d`.
- `artifacts/phase-25/signstep-debug.aab` — SHA256 `7aacba980ccefb05ba2572c3c0e7bdbf1705c44f7917c437e58a82d78f1ad9cd`.
- QA debug용이며 production 서명·Play 업로드는 없다. 종료 확인은 `process-shutdown.json`에 기록했으며 에뮬레이터·ADB·Gradle·Kotlin 관련 프로세스0이다.
