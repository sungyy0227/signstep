# Phase 17 — 문화 해설·감수·확장

기준일: 2026-10-27. **Phase 미완료/감수 대기.** 계획서의 Phase 17 기술 구현과 초안을 작성했다. 영어·일본어 각각 20개 해설 모두 승인 0건이며, 독립 감수자·실제 승인 날짜를 확보하지 못했다. 자동 테스트 통과를 일본어 정식 지원 완료나 출시 승인으로 해석하지 않는다. Phase 18/19는 선행 gate가 충족되지 않아 진행하지 않았다.

## 구현한 것

| 영역 | 내용 |
| --- | --- |
| 일본어 해설 팩 | `data/src/main/assets/explanations/ja.json`: 20개 뜻·맥락, 3개 분류 이름·설명, 18개 지역명. 김밥은 キンパ, 국수는 특정 면 종류로 한정하지 않는 韓国の麺料理, 소품샵은 雑貨店, 한복은 한국 전통 의상으로 설명. 전부 초안 |
| 영어 팩 | 기존 HTML과 동일한 20개 뜻·맥락을 유지. 감수자·원문 revision·문안 해시를 기록할 metadata를 보강했으며 실제 감수자·날짜는 비워 둠 |
| 일본어 퀴즈 | `quiz/questions-ja.json`에 정의형/상황형 각 20문장. 한국어 보기는 그대로. `languages.json`의 quizPack을 통해 언어별 팩을 읽고 손상된 팩은 영어 bank 전체로 대체 |
| 해설 fallback | 기존 선택 로직을 `ExplanationResolver`로 추출. 요청 언어·실제 언어·fallback 상태, 의미 revision과 두 필드 완전성을 검사. 의미·맥락을 서로 다른 언어로 조합하지 않음 |
| fallback 안내 | 정답·뜻 미리보기·상세에서 영어 해설임을 현재 UI 언어로 안내 |
| 양쪽 해설 누락 | 확인 버튼과 ViewModel 명령 모두 확인을 거절. pending·기록 유지, 오류 문구·Retry·유효 Undo 제공. Retry는 카탈로그를 다시 읽으며 분류 명령을 재발행하지 않음 |
| 퀴즈 언어 전환 | 진행 중에도 같은 itemId의 문제 문장만 현재 언어로 조회. 문제·보기 순서·선택·채점·학습 저장은 유지 |
| 서식 | 일본어 상세 날짜를 `yyyy年M月d日 HH:mm`로 표시. 기존 영어 날짜 형식 유지. UI 키·위치 인자·0/1/2/10·긴 지명 서식 검사 추가 |
| 감수 검증 | `EditorialValidator`: draft/미승인, 누락/동일 감수자, 날짜, 원문 revision, 검토 뒤 문안 변경을 거절. [CSV](../localization-review.csv) 6행은 UI·해설·분류·지역·퀴즈 파일 전체 검토 기록. 원문은 카탈로그 SHA-256, 검토 문안은 파일 SHA-256으로 묶음 |
| 출시 gate | `:data:verifyEditorialRelease`를 `:app:preReleaseBuild`에 연결. debug는 초안 검토 가능. 실제 자료의 release 검증은 감수 미완료로 실패. 정상 승인 fixture는 debug/release 양쪽 검증 통과 |
| 감수 인계 | [감수 문서](../localization-review.md)에 한국어 원문 20개 의미 브리프, 오해 방지 기준, 문안·metadata 검토 방법을 기록 |

앱 언어·학습 DB·선호 schema·CardId·음원은 바꾸지 않았다. production 서명·업로드·커밋·푸시는 하지 않았다.

## 요구 ID와 테스트

| 요구 | 테스트·증거 | 한계 |
| --- | --- | --- |
| LOC-09 | `ExplanationResolverTest.missingJapaneseContextFallsBackWholeItem`, `staleJapaneseRevisionFallsBackAndBrokenQuizFallsBackAsAWhole` | 손상 fixture |
| LOC-09·UI-12 | `LearningViewModelTest.fallbackAnswerRetainsNoticeWithoutMixingLanguages`, `LearningFailureUiTest.fallbackNoticeIsVisibleOnTheAnswer` | API 26 화면 semantics 포함 |
| LOC-10 | `bothDamagedPacksReturnUnavailable`, `LearningViewModelTest.bothPacksMissingKeepsPendingAndShowsError`, `LearningFailureUiTest.missingExplanationDisablesConfirmationAndOffersRetryAndUndo` | 양쪽 손상 adapter와 화면/저장 경계 각각 확인 |
| LOC-11/20 | `EditorialValidatorTest` 3개, `EditorialReleaseTest` 2개, 실제 release gate 실패 | 사람 감수는 미확보 |
| LOC-12/13 | `JapaneseResourcesTest`: 두 언어 키/인자, 0/1/2/10·긴 문자열 형식화, 인자 타입 교환 검출 | 전체 320dp/200% 레이아웃 매트릭스는 P18 |
| LOC-14 | `RecordsViewModelTest.japaneseDatesUseYearMonthDayWithoutChangingTheInstant` + 기존 영어/시간대 검사 | epoch 불변 |
| LOC-15 | 한국어 의미 브리프와 20개 일본어 초안 | **문화 적합성 독립 감수 미완료** |
| LOC-17·QLT-04 일부 | `japanesePackAndQuizAreBundled`, API 26 `LocalizationAssetsTest.installedAssetsProvideBothLanguagesWithoutDownloading` | APK AssetManager로 두 언어 20/20·퀴즈 40/40, 네트워크 source 없음. 신규 설치/비행기 모드 전체 여정은 P18/19 |
| LOC-18 | `newLanguageDoesNotChangeLearningSchema` | 가상 fr registry/팩 추가, 동일 카드·schema 확인 |
| LOC-07 보정 | `QuizViewModelTest.languageChangeUpdatesPromptButKeepsQuestionChoicesAndGrading` | CHECK 선택 전후·채점 후 언어 전환, 저장 불변 |
| Reset·언어·음성 보존 | 기존 SettingsViewModel/SettingsReset/LocaleRecreation 회귀 | API 26에는 OS 앱별 언어 설정이 없어 해당 1건 건너뜀 |

## TDD 증거

로그는 git 제외 `artifacts/phase-17/`에 있다.

| 단계 | 결과 |
| --- | --- |
| `red-first.log` | 일본어 팩 가용성 실패, 양쪽 해설 누락인데 확인 명령이 pending을 지우는 assertion 실패 |
| `red-editorial.log` | 검증이 빈 오류 목록을 반환하는 stub에서 draft/불완전 승인 거절 2개 실패 |
| `red-fallback-notice.log` | 해설 fallback 정보가 정답 화면 상태까지 전달되지 않아 실패 |
| `red-date.log` | 일본어 날짜가 영어 순서로 표시되어 기대하는 연월일과 불일치 |
| `red-quiz-locale.log` | 진행 중 언어 변경에도 시작 시 문제 문장이 남아 실패 |
| `red-approved.log` | 코드 리뷰에서 찾은 승인본 차단: 모두 승인된 임시 fixture가 일반 검사에서 실패 |
| RED 없음 | 항목 전체 fallback·가상 새 언어 fixture는 기존 동작으로 처음부터 통과. 추가 서식·손상 bank·실기기 자산·화면 검사는 구현 뒤 작성한 회귀 방지 검사 |
| GREEN | `green-targeted.log`, `check-final.log`, 아래 기기 실행 결과 |

## 실행 결과

`android/` 기준 명령이다. 이번 실행은 API 26 에뮬레이터 하나만 사용했다.

| 실행 | 결과 |
| --- | --- |
| `:domain:check :data:check :app:check :app:assembleDebug` | JVM **291 · 실패 0** (domain 110 / data 41 / app 140), lint·debug 빌드 성공. `check-final.log` |
| API 26 전체 `:data:connectedDebugAndroidTest :app:connectedDebugAndroidTest` | data **32 · 0**, app **74 · 0**, app 건너뜀 2. `api26.log`, `api26-app-full.xml`. 퀴즈 문장/날짜의 마지막 보정 직전 실행 |
| API 26 새 자산 검사 | **1 · 0**. 양쪽 팩·분류·지역·퀴즈를 설치 자산에서 읽음. `api26-language-assets.log` |
| API 26 보정 후 관련 화면 | **14 · 0**, 건너뜀 1. LearningFailureUiTest 4 / LocaleRecreationTest 5 / QuizFlowTest 3 / RecordDetailTest 2. `api26-final-targeted.log` |
| `:data:verifyEditorialRelease` | **예상된 차단**: 실제 자료 미승인 실패 1, 승인 fixture 통과 1. `release-gate.log` |
| `:app:preReleaseBuild` | 동일한 감수 검사에서 **예상된 차단**, release 설치본을 생성하지 않음. `release-build-gate.log` |
| diff·schema | `git diff --check` 통과. Room schema 변경 없음 |

계측 콘솔은 건너뛴 케이스를 중복 집계해 76/74 또는 15/14로 표시하기도 하므로 위 수량은 XML의 tests/skipped를 따른다.

검증 중 문제와 해결:

- 처음 감수 CSV를 만들기 전에 실행한 task는 입력 파일 부재로 실패했다. CSV 생성 후 재실행했다.
- 계측 실행 중 별도 Gradle 빌드를 겹쳐 `classes.jar` 파일 잠금 오류가 발생했다. 계측 종료 후 순차 실행으로 해결했다. 앱 결함으로 분류하지 않는다.
- 관련 클래스 지정에 존재하지 않는 `RecordsFlowTest`를 넣어 로더 오류가 1번 발생했다. 실제 `RecordDetailTest`로 바로잡아 통과했다. 실패 로그는 `api26-targeted-invalid-class.log`에 보존했다.
- API 32/33/37 매트릭스는 이번에 다시 실행하지 않았다. P16의 과거 통과를 이번 변경의 실검증으로 세지 않는다.

## 코드 리뷰·결정·계획과의 차이

별도 코드 리뷰 에이전트가 중요한 결함 2개를 찾았다. 모두 실패 테스트를 확인한 뒤 고쳤다. 이 리뷰는 언어 감수가 아니다.

1. 실제 자산을 반드시 draft로 기대하던 테스트 때문에 승인 후 출시가 막혔다. 실자산의 DRAFT 강제를 제거하고, draft 거절은 명시적 fixture로 검사하며 승인 fixture가 같은 검사 함수를 양 모드로 통과하도록 했다.
2. 진행 중 퀴즈 문장이 옛 언어로 남았다. 현재 bank에서 동일 itemId/cardId/type 문장만 다시 조회하며 선택·채점을 보존했다.
3. 파일 감수의 원문 revision 상수를 실제 카탈로그 SHA-256으로 바꿔 원문 변경 후 재감수가 필요하도록 했다.
4. 영어 본문은 프로토타입 동등성 계약을 유지하기 위해 보존했다. 영어 문화 문안 수정은 독립 감수 후 원본·테스트와 함께 처리한다. 비용: 영어 문화 편집 완료를 아직 주장할 수 없다.
5. 사람 감수 gate를 건너뛰지 않는다. Phase 18/19 미진행의 비용은 최종 인수·설치본 인계가 실제 감수 이후로 남는 것이다.
6. POSIX 실행 스크립트 대신 기존 Windows/PowerShell 흐름을 쓰고 진행 기록은 `artifacts/phase-17/progress.md`에 보존했다. 사용자가 요청하지 않아 커밋하지 않았다.

## 남은 일

- en/ja 각 20개 해설, UI·분류·지역·퀴즈의 실제 독립 감수 및 승인 기록. 승인·검토자·날짜를 자동으로 꾸미지 않는다.
- 일본어 현지 자연스러움·지명 관용 표기·문화 오해 검토. 영어 퀴즈의 편의점 24시간·저렴한 숙박 단정도 검토 대상이다.
- 감수 완료 뒤 문안 변경분 회귀·출시 gate 재실행. 두 언어 승인 없이는 Phase 17 완료 체크하지 않는다.
- P18 전체 접근성/기기/오프라인 인수와 시험자 5명 관찰. P19 최종 QA 설치본·패키지·언어 split 검사·인계.
