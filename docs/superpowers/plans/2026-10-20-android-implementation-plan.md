# Korean Sign Swipe — 1인 Kotlin Android 구현 계획서

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:executing-plans` to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking. 개발자는 1명이며 Phase를 순서대로 수행한다. 2026-10-24 기준 Phase 1 구현·검증·사후 리뷰, Phase 2~6 구현·검증 완료. Phase 6부터 학습·정답·첫 안내 화면과 Theme 토큰은 확정 디자인(`bf01385`)을 따른다. 결과는 아래 체크박스와 Phase 보고서에 기록한다. 2026-10-25 Phase 6B·7·8·9·10·10B·10C·11·12·13·14 완료. 2026-10-26 Phase 15 완료. 2026-10-27 Phase 16 완료(일본어 문구 감수는 P17 gate). 2026-10-27 Phase 17 코드·일본어 초안 구현 및 기술 검증 진행, 독립 감수 미완료로 Phase 17은 대기 상태다. 2026-10-28 사용자 요청으로 Phase 18·19의 자동·기기 부분을 진행했다. 사람 gate(P17 감수, 시험자 5명 관찰, 실기기·TalkBack)는 열려 있어 두 Phase 모두 완료가 아니다([인수 매트릭스](../../../android/docs/acceptance-matrix.md)). 2026-10-27 현장 미션 문서 추가: P17B 서버 구현·배포·실호출 검증 완료(51 테스트). P17C 앱 구현·자동 검증을 진행했고 수동 TalkBack 확인이 남았다. 다음 기술 작업은 P17D 판정·실기기 검증이다. P17 감수 대기 중 해당 기술 작업은 진행할 수 있으나 P18 진입에는 감수 승인과 P17B~D 완료가 모두 필요하다.  이어서 작업하는 사람·에이전트는 저장소 루트 [AGENTS.md](../../../AGENTS.md)부터 읽는다.

**Goal:** index.html의 모바일 화면·상호작용·20개 콘텐츠·두 음성을 Kotlin Android 앱으로 모두 구현하고, SRS의 영어/일본어·실패 보호·접근성·테스트 요구까지 충족한다.

**Architecture:** app/domain/data 3개 모듈의 경량 헥사고날이다. 순수 Kotlin 코어와 생성자 DI를 유지하고 Hilt가 외부 어댑터를 조립한다. 저장 성공을 기준으로 UI를 전이하며 모든 기능은 TDD로 구현한다.

**Tech Stack:** Kotlin, Compose, Material 3, ViewModel/StateFlow, Hilt, Room, Media3, AppCompat 앱 언어, JUnit·coroutines-test·Compose/Room instrumented tests.

**Spec:** [구현 설계서 1.1](../specs/2026-10-20-android-implementation-design.md), [PRD·SRS 1.4](../../../PRD_SRS.md), [최우선 화면·동작 기준 index.html](../../../index.html).

## 1. 범위·우선순위·산정

### 1.1 우선 기준

1. 기존 기능의 화면·문구·사진 구도·버튼·흐름은 **현재 index.html이 최우선**이다. 핵심 기능만 구현하고 부가 화면을 제외하는 MVP 계획이 아니다.
2. Android 뒤로가기·수명주기·저장·오프라인·오류 처리는 SRS의 Android 대응을 따른다. 가짜 시계·목업 테두리·데스크톱 홍보 영역은 제외한다.
3. 경량 헥사고날·DI·TDD는 모든 Phase에 적용한다. 이를 앱 완성 후 별도 리팩터링으로 미루지 않는다.
4. SRS에 추가된 영어/일본어·언어 설정·문화 현지화도 필수 범위다. HTML에 없다는 이유로 제외하지 않되 기존 HTML 동등 구현을 먼저 완성한다.
5. 정상 동작 충돌은 HTML을 따르고 차이를 기록한다. 플랫폼 필수 대응과 명시적인 다국어·현장 미션 확장을 제외한 임의 화면 재설계·새 기능은 넣지 않는다.

### 1.2 인력·시간

- 개발자 **1명**, 순차 작업. 1 man-day는 구현·TDD·자체 리뷰·검증·문서화를 포함한 **8시간의 개발 작업량**이다.
- 각 Phase 예산은 **최대 약 3 man-day**다. Phase 1~18과 6B·10B·10C의 기본 작업 63 man-day(504시간), Phase 19 보정·최종 인계 최대 3 man-day를 포함해 **기존 예산 66 man-day(528시간)**다. 10B는 2026-10-24 연속 학습(SRS FR-27), 6B·10C는 2026-10-25 기억 단계(FR-28)·4지선다 퀴즈(FR-29/30) 추가로 생긴 블록이다.
- 2026-10-27 P17B/C/D 각각 최대 3 man-day 추가로 총 계획 예산은 **75 man-day(600시간)**다. 실측 개발시간이나 완료 예정일이 아니다.
- 주 5일 전담 작업 환산 약 15주다. 이는 시작일 없는 작업량 추정이며 휴일·외부 감수/시험 참여자 대기 시간은 별도다. 각 Phase를 반드시 3일 채워야 한다는 뜻은 아니다.
- 일본어 전문 편집·한국어 의미 교차 감수와 사용자 관찰은 개발 병렬 인력이 아니다. 개발자 1명의 초안·통합·검수 대응 시간을 포함하고, 독립 감수자의 가용성은 별도 완료 의존성으로 관리한다.
- 각 Phase는 실패 테스트·구현·검증을 포함한다. Phase 18만 테스트 기간인 계획이 아니다. 3 man-day를 넘으면 작업을 다음 3 man-day 블록으로 나누며 기능 삭제나 테스트 생략으로 일정을 맞추지 않는다.
- Phase 19를 넘는 보정이나 외부 승인 지연은 실제 잔여 작업으로 재산정한다. 예산이 소진됐다고 완료 처리하지 않는다.

### 1.3 전체 순서

Day는 실제 날짜가 아닌 1인 작업일 누적 예산이다. 선행 Phase의 완료 조건을 통과한 뒤 진행한다. 예외: P17의 외부 감수 대기 중 P17B~D 기술 작업을 허용하며 P18 gate는 완화하지 않는다.

| Phase | 예산 | 누적 작업일 | 주 산출물 |
| --- | --- | --- | --- |
| 1 | ~3 man-day | D1~3 | 앱 실행·모듈/DI·HTML 시각 기반·첫 사진 |
| 2 | ~3 man-day | D4~6 | 20개 카탈로그·순수 학습 규칙·포트/fixture |
| 3 | ~3 man-day | D7~9 | 실제 Room 저장·원자성·중복 명령 |
| 4 | ~3 man-day | D10~12 | 첫 안내·홈·카테고리·세션 교체·Continue |
| 5 | ~3 man-day | D13~15 | 실제 카드 덱·분류 버튼·정답 팝업·결과 |
| 6 | ~3 man-day | D16~18 | 실제 좌우 스와이프·경계·다중 포인터 |
| 6B | ~3 man-day | D19~21 | 기억 단계·학습 이력·기존 기록 마이그레이션 |
| 7 | ~3 man-day | D22~24 | Undo·사진 전체 확대·핀치·복귀 |
| 8 | ~3 man-day | D25~27 | 전체 보기·자유 학습·두 범위 복습 |
| 9 | ~3 man-day | D28~30 | My signs·필터·상세·날짜·장면 출처 |
| 10 | ~3 man-day | D31~33 | 설정·안내 재보기·초기화·오류/빈 상태 |
| 10B | ~3 man-day | D34~36 | 연속 학습·하루 목표·학습 달력·3탭 홈 |
| 10C | ~3 man-day | D37~39 | 4지선다 어휘 퀴즈 3모드·2유형·채점 설정 |
| 11 | ~3 man-day | D40~42 | 실제 부끄/Kore 40개 로컬 음원·재생기 |
| 12 | ~3 man-day | D43~45 | 음성 선택·샘플·저장·순서 역전 보호 |
| 13 | ~3 man-day | D46~48 | Android Back·재생성·process death·중단 |
| 14 | ~3 man-day | D49~51 | DB/명령/복원 장애 통합·생성 테스트 |
| 15 | ~3 man-day | D52~54 | HTML 전체 기능·시각 1차 동등성·성능 |
| 16 | ~3 man-day | D55~57 | 앱 언어 설정·en/ja 리소스·상태 보존 |
| 17 | ~3 man-day | D58~60 | 20개씩 문화 해설·감수·fallback·확장 |
| 17B | ~3 man-day | D61~63 | Worker API·접근/한도·JEV·배포 검증 |
| 17C | ~3 man-day | D64~66 | 촬영·판정·재촬영·시도 이력·달력 |
| 17D | ~3 man-day | D67~69 | 새 사진 판정·실기기 통합·회귀 |
| 18 | ~3 man-day | D70~72 | 신규 기능 포함 전체 인수·접근성·언어·사용자 관찰 |
| 19 | ~3 man-day | D73~75 | 보정·최종 설치본·증거·운영 인계 |

**중간 목표:** Phase 6B 이후 모든 학습 판단이 기억 단계로 저장되고, Phase 10C에서 퀴즈가 같은 단계를 공유한다. Phase 10B는 연속 학습이 실제 저장 기록으로 동작하는 시점이다. Phase 5는 버튼으로 저장되는 실제 학습, Phase 7은 스와이프·Undo·확대를 갖춘 핵심 경험, Phase 15는 기존 HTML 전체 동등 구현, Phase 18~19는 다국어를 포함한 SRS 전체 인수다. 중간 목표를 최종 납품으로 대신하지 않는다.

## 2. Global Constraints

- Kotlin, minSdk 26, app/domain/data의 3개 Gradle 모듈.
- `app → domain`, `app → data`, `data → domain`; domain에 Android·Compose·Room·Hilt·JSON parser·R 의존 금지.
- 코어 생성자 DI, Hilt는 조립 지점. Clock·IDs·Dispatcher·Player·저장소 대역 교체 가능.
- REVIEW=86,400,000ms, KNOWN=604,800,000ms, 한 세션 최대 10개.
- 사진 20개·부끄 MP3 20개·Kore WAV 20개 재사용. API 호출·키·새 이미지 생성 없음.
- 실제 다음 사진 최대 2개. 왼쪽 저장→같은 사진 답→확인→다음, 오른쪽은 저장 후 답 팝업 없이 다음.
- 기억 단계: 표현별 1~5단계·다음 복습·마지막 학습 시각·누적 정답/오답·오답 이력 여부를 현재 상태로, 학습 이력을 추가 전용 기록으로 분리 저장한다. 간격 1/3/7/14/30일과 시작 단계(스와이프 정답 3, 퀴즈 정답 2, 오답 1)는 한 설정에서 관리한다. 예정일 전 정답은 불변, 오답은 1단계. Review=1~2단계, Known=3~5단계는 계산값으로 저장하지 않는다(SRS FR-28, 5.5절). 기존 status 기록은 REVIEW→1단계·오답 이력, KNOWN→3단계로 손실 없이 이전하며 이력을 지어내지 않는다.
- 4지선다 퀴즈: 같은 기억 단계·학습일을 쓰며 Random/Mistake/Category 3모드, DEFINITION/SITUATION 문제, 혼동 쌍 제외, 즉시/확인 후 채점 설정(SRS FR-29/30, 5.6절). 문제 문장은 로컬 번들이며 실행 중 AI·네트워크 호출이 없다.
- 연속 학습: 분류 또는 퀴즈 답 제출 순간의 현지 날짜별 수(studyDays)를 학습 상태 aggregate에 포함해 같은 commit으로 저장한다. 연속=오늘 또는 어제부터 이어진 학습일, 하루 목표 10장, Undo·Reset과 함께 되돌림·삭제, 알림 없음(SRS FR-27, 5.4절).
- 시각 기준은 2026-10-24 확정 디자인이 반영된 index.html이다(흰 바탕·연회색 카드·원형 버튼·3탭). 이미 끝난 P4/P5 화면은 P6(학습·정답·Theme 토큰), P9(My words·상세), P10(설정), P10B(홈·결과·3탭·연속 학습)에서 확정 디자인으로 고친다.
- 오른쪽 기준선을 넘긴 채 누르고 있는 동안만 뜻 미리보기(저장 없음). 해제=KNOWN, 기준선 아래 복귀=취소, 왼쪽 기준선=REVIEW. I know it 버튼 뒤 4초 확인과 I didn’t know 원자적 정정(SRS FR-26, 6.3절).
- 가로 25%·축 결정 10dp 초과·표시 이동 dx×0.65/폭 ±45%·회전 ±8도. 좌 REVIEW/우 KNOWN.
- 분류/결과/커서/pending 원자성. revision 단조 증가·명령 receipt 최근 200개·Undo는 프로세스 메모리.
- 초기 음성 부끄, 기본 언어 기기 설정/미지원 영어, 언어와 음성 독립.
- 첫 설치에 en/ja UI·언어별 20개 승인 해설. 직역 금지·사람 감수·향후 언어 추가에 DB 변경 없음.
- Reset은 학습만 삭제하고 안내 완료·음성·언어를 보존.
- 구현 변경은 RED→GREEN→REFACTOR. 실제 저장·기기 검증을 fake/웹 테스트로 대체하지 않음.
- 사용자 범위 밖의 로그인·촬영·OCR·서버·지도·결제·스토어 업로드는 추가하지 않음.
- 영어 prefix와 한글 설명으로 커밋. Phase별 실제 RED/GREEN·APK·검증 결과를 남김.

## 3. Review Focus

| 위험 입력 | 반드시 확인할 결과 | 소유 Phase·테스트 |
| --- | --- | --- |
| commit 성공 후 응답 소실·옛 receipt·Reset 뒤 Retry | 분류 중복/과거 snapshot/기록 부활 없음 | P3/P14, DB-05/08/09, UND-11 |
| 빠른 음성 선택과 오래된 저장 Retry·안내 갱신 | 마지막 선택만 유효·선호 열 덮어쓰기 없음 | P12, AUD-06/09 |
| 저장·답 대기 중 외부 locale 변경·재생성 | 명령 재발행 없음·같은 답/Undo·해설 역전 없음 | P16, LOC-07/08 |
| ja와 en 해설 모두 손상·Undo 없음 | 무한 로딩/조용한 답 확인 없이 보호 오류 | P17, LOC-09/10 |
| AAB 언어 분할로 오프라인 ja 전환 실패 | 실제 설치본에 두 UI/팩이 처음부터 존재 | P19, LOC-17, UI-14 |
| 미리보기 중 경계 통과·포인터 취소·재생성, 정정 저장 실패 | 미리보기만으로 기록 없음·경계는 한 번 처리, 정정 실패 시 KNOWN 유지·재시도 | P6/P7, AC-25/26 |

## 4. 파일 경로·계약 규칙

아래는 앞으로 생성할 Android 프로젝트 경로다. 내부 namespace는 `com.koreansignswipe`로 통일한다. production applicationId·스토어 이름 확정은 별도 배포 설정이며 이 계획에서 업로드하지 않는다.

| 접두어 | 정확한 경로 |
| --- | --- |
| A | android/app/src/main/kotlin/com/koreansignswipe |
| D | android/domain/src/main/kotlin/com/koreansignswipe/domain |
| R | android/data/src/main/kotlin/com/koreansignswipe/data |
| AT | android/app/src/test/kotlin/com/koreansignswipe |
| DT / RT | domain/data의 src/test/kotlin/com/koreansignswipe/domain 또는 data |
| AI / RI | app/data의 src/androidTest/kotlin/com/koreansignswipe |
| F | android/domain/src/testFixtures/kotlin/com/koreansignswipe/fixtures |
| RES | android/app/src/main/res |
| ASSET | android/data/src/main/assets |

예를 들어 `D/policy/SelectionPolicy.kt`는 `android/domain/src/main/kotlin/com/koreansignswipe/domain/policy/SelectionPolicy.kt`다. Phase 1에서 계층별 package 경계를 명시했다. 파일 책임·생성 Phase를 아래에서 고정한다. 이미 만든 파일을 다음 Phase가 확장할 때 Create 대신 Modify로 취급한다.

포트의 기본 시그니처는 설계서 4절을 그대로 사용한다. 모델·추가 인터페이스는 아래 계약을 따른다.

```kotlin
SelectionPolicy.select(cards: List<Card>, records: Map<CardId, LearningRecord>, request: SessionRequest, nowMs: Long): List<CardId>
LearningReducer.reduce(state: LearningState, command: LearningCommand, processedAtMs: Long, newSessionId: SessionId?): TransitionResult
ExecuteLearningCommand.execute(command: LearningCommand): CommandResult
ExecuteLearningCommand.retry(envelope: CommandEnvelope): CommandResult
ResumePolicy.resolve(learning: ReadLearningResult, onboardingComplete: Boolean): ResumeTarget
SwipePolicy.reduce(state: GestureState, sample: GestureSample): GestureDecision
BackPolicy.resolve(state: AppNavigationState): BackDecision
AppLanguagePort.current(): AppLanguageState
AppLanguagePort.choose(choice: LanguageChoice): LanguageApplyResult
```

위 공통 타입은 `D/model/`에서 정의하되 Back/Navigation/Language UI 타입은 `A/ui/navigation/` 또는 `A/platform/locale/`에 둔다. 코어 LearningCommand는 StartSession/Classify/AcknowledgeAnswer/Undo/SkipImage/ResetLearning이다. 앱 Coordinator가 유효 UndoToken과 in-flight envelope를 보관한다. Scene/Explanation/Audio 결과는 설계서의 논리 ID를 사용한다.

서로 다른 계층의 반환형을 억지로 합치지 않는다. Domain 오류 코드를 `A/ui/format/UiText.kt`에서 리소스로 매핑한다. 각 Phase의 인터페이스가 바뀌면 소비 Phase와 테스트를 같은 변경에서 갱신한다.

### 공통 실행·기록 방식

명령은 미래 프로젝트가 생성된 뒤 `android/`에서 실행한다. `U`=`.\gradlew.bat :domain:check :data:check :app:check`, `I`=`.\gradlew.bat :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest`, `B`=`.\gradlew.bat :app:assembleDebug`다. 현재 이 명령이 실행됐다는 뜻은 아니다.

Phase별 Red 명령은 해당 테스트의 Gradle task에 `--tests "전체클래스명.테스트명"`을 사용하거나 instrumented runner의 class/method 필터를 사용한다. RED는 기대 assertion의 실패를 확인하고, GREEN은 해당 task exit 0·실패 0을 확인한다. 테스트를 새로 선언만 하고 RED를 생략하지 않는다.

프로젝트 실행·타입 선언에 필요한 최소 scaffold는 테스트가 컴파일되도록 먼저 둔다. 동작은 구현하지 않는다. 클래스가 없어 컴파일만 실패했다면 계약 stub을 추가한 뒤 기대 행동의 assertion 실패를 다시 확인한다. 특히 P1의 빈 Activity 실행 자체와 첫 사진/시각 기능의 RED를 구분한다.

`android/docs/phase-reports/phase-NN.md`에 요구 ID·테스트 이름·RED/GREEN 결과·기기/API/locale·화면 증거·잔여 이슈를 기록한다. 보고서는 각 Phase 검증 단계에서 작성한다. 체크박스는 실제 완료 전까지 미완료다.

## Phase 1 (~3 man-day) — 실행 기반과 HTML 시각 기준

**작업량:** 프로젝트/버전/DI 1.0 + 시각/자산 첫 화면 0.9 + 테스트/기기/리뷰 1.1. **선행:** 없음.

**Files:** Create `android/settings.gradle.kts`, `android/build.gradle.kts`, `android/gradle/libs.versions.toml`, 각 모듈 `build.gradle.kts`, `android/gradlew`, `android/gradlew.bat`, `android/gradle/wrapper/{gradle-wrapper.jar,gradle-wrapper.properties}`, `android/app/src/main/AndroidManifest.xml`, `A/bootstrap/MainActivity.kt`, `A/bootstrap/SignSwipeApplication.kt`, `A/bootstrap/InjectionModules.kt`, `A/ui/theme/Theme.kt`, `RES/values/strings.xml`, `RES/values/themes.xml`, `AT/architecture/DependencyRuleTest.kt`, `AI/bootstrap/LaunchTest.kt`, `D/port/EpochClock.kt`, `R/time/SystemClockAdapter.kt`.

**Interfaces:** Produces `EpochClock.nowMs(): Long`, Compose를 호스트하는 AppCompatActivity, app/domain/data 의존 규칙. Hilt 실제 Clock과 fake 교체가 실행되어야 한다.

- [x] RED: `domainDoesNotDependOnAndroid`·`uiDoesNotImportDataAdapters`·`launchShowsPrototypeThemeAndFirstScene`를 작성한다. 잘못된 의존 fixture는 검사 실패, 첫 씬은 현재 g01과 paper #faf8f2/green #244f40 기준을 기대한다.
- [x] RED 실행: 검사 task와 LaunchTest를 실행해 기능 미구현 assertion 실패를 기록한다. Gradle 도구 부재는 RED 대신 먼저 해결한다.
- [x] 구현: namespace·minSdk 26·SDK/라이브러리 호환 조합을 잠그고 Hilt·Compose·Room·Media3 테스트 의존을 구성한다. HTML의 모바일 바탕·폰트 위계·버튼·시스템 inset·사진 영역을 옮긴다. 20개 사진 중 g01을 실제 표시하되 아직 없는 분류를 완료 기능으로 표시하지 않는다.
- [x] GREEN: `U+B`와 API 26/현재 target 실행. QLT-01/02를 통과하고 API 26/32/33/target 시험 장치를 등록한다. Java/Kotlin·Gradle·AGP 버전을 보고서에 적는다.
- [x] 커밋: `7a2d82d` — `chore: Android 모듈과 프로토타입 시각 기반 구성`. 실제 검증·결정·화면은 [Phase 1 보고서](../../../android/docs/phase-reports/phase-01.md)에 기록한다.

**완료:** 설치 가능한 초기 APK·실제 사진·모듈/DI 검사. 임시 fake는 debug/test에만 허용하고 최종 빌드 잔존 검사를 등록한다. 언어 감수자·시험 참여자 섭외 의존성을 이때 등록한다.

## Phase 2 (~3 man-day) — 카탈로그·순수 학습 규칙

**작업량:** 자산/계약 0.8 + 순수 규칙 1.2 + TDD/리뷰 1.0. **선행:** P1.

**Files:** Create `D/model/{Ids,Card,LearningState,LearningCommand,CommandResult,CommandEnvelope,LearningChange,SessionRequest,TransitionResult,StoreResults,CatalogResult,PreferencesResult,AudioModels}.kt`, `D/port/{LearningStore,PreferencesStore,CatalogPort,IdGenerator,KoreanSpeechPort}.kt`, `D/policy/{SelectionPolicy,LearningReducer,ResumePolicy}.kt`, `R/catalog/BundledCatalogAdapter.kt`, `ASSET/catalog/{cards,languages}.json`, `ASSET/explanations/en.json`, `DT/policy/{SelectionPolicyTest,LearningReducerTest}.kt`, `F/{FixtureCards,InMemoryLearningStore,FixedClock}.kt`, `android/test-fixtures/learning-golden.json`.

**Interfaces:** Produces 설계서 4절의 전체 모델/포트. `SelectionPolicy.select(List<Card>, Map<CardId, LearningRecord>, SessionRequest, Long): List<CardId>`와 `LearningReducer.reduce(LearningState, LearningCommand, Long, SessionId?): TransitionResult`를 고정한다. StartSession에만 새 SessionId가 필수다.

- [x] RED: `dueReviewComesBeforeNewAndKnown`, `leftCreatesPendingAnswer`, `invalidCurrentCardDoesNotMutate` 및 SEL-01~09, QUIZ-08/09의 순수 규칙을 작성한다. 고정 now=1,000에서 REVIEW 다음 시각=86,401,000, KNOWN=604,801,000을 assert한다.
- [x] RED 실행: 해당 domain 테스트를 필터 실행하고 의미 있는 assertion 실패를 기록한다.
- [x] 구현: HTML의 20개 ID·원문·의미·맥락·지역·10/7/3 분류를 그대로 추출한다. 사진 20개를 assets로 복사하고 locale 독립 데이터/영어 팩을 분리한다. 최대 10개·ID 순·due 선정·분류·확인·Undo/skip/Reset 전이와 불변식·ResumePolicy를 구현한다.
- [x] GREEN: domain check와 카탈로그 hash/ID 검증. 명령 fixture를 저장하고 감수용 영어 의미 브리프·일본어 작업 목록을 만든다. 초기 schema에서 불필요한 번역 DB 열을 만들지 않는다.
- [x] 커밋: `feat: 간판 카탈로그와 순수 학습 규칙 구현`. 실제 RED/GREEN·결정·잔여 이슈는 [Phase 2 보고서](../../../android/docs/phase-reports/phase-02.md)에 기록한다. 소비 Phase를 위해 `CatalogPort.readLabels(locale)`를 추가했고 StartSession은 선정된 `cardIds`·`replaceActive`를 담는다.

**완료:** 화면 없이 상태 전이를 재현하며 source 카드 20개와 일치. 공유 fixture는 domain의 java-test-fixtures source set으로 내보내고 다른 모듈 test 의존에 연결한다. production에는 포함하지 않는다. 기존 JavaScript 규칙과 수작업 기대값을 교차 확인한 golden을 보관한다.

테스트 fixture 공개를 위해 `android/domain/build.gradle.kts`의 java-test-fixtures와 app/data test 의존도 이 Phase에서 갱신한다. 초기 카탈로그 검사는 현재 도입한 20사진/en 팩을, P11은 40음원을, P17은 en/ja 승인 전체를 검사한다. 최종 완전성 gate는 이 도입 순서와 별개로 P19 설치본에서 다시 강제한다.

## Phase 3 (~3 man-day) — 실제 저장과 원자적 명령

**작업량:** Room/codec 0.9 + command/DI 1.0 + 실제 DB 계약 1.1. **선행:** P2.

**Files:** Create `R/storage/{SignSwipeDatabase,LearningDao,PreferencesDao,Entities,LearningStateCodec,RoomLearningStore,RoomPreferencesStore}.kt`, `D/application/ExecuteLearningCommand.kt`, `R/time/UuidGenerator.kt`, `R/storage/NonDestructiveCorruptionGuard.kt`, `A/ui/navigation/LearningCoordinator.kt`, `RI/storage/{LearningStoreContractTest,AtomicCommitTest}.kt`, `RT/storage/LearningStateCodecTest.kt`; Modify `A/bootstrap/InjectionModules.kt`.

**Interfaces:** Consumes LearningReducer/Store 포트. Produces `execute(LearningCommand): CommandResult`, `retry(CommandEnvelope): CommandResult`. Envelope는 frozen commandId·expectedRevision·처리 시각·새 sessionId·LearningChange·Undo 효과를 갖고 Retry에서 재계산하지 않는다.

- [x] RED: `writeFailureRollsBackEveryField`, `duplicateCommandCommitsOnce`, `lostResponseRetryReturnsLatestState`, `sameIdDifferentDigestRejected`, `corruptOpenDoesNotDeleteFile`을 작성한다. DB-01~10, QLT-03의 실제 adapter 계약과 fake 계약을 같은 기대 결과로 정의한다.
- [x] RED 실행: JVM codec·유스케이스 및 실제 Room instrumented tests를 실행한다. SQL write 뒤 receipt 실패 지점도 주입한다.
- [x] 구현: aggregate 한 행·선호 테이블·receipt와 revision+1 트랜잭션, canonical digest, 200개 정리, Conflict/AlreadyApplied/실패 결과를 연결한다. 학습 명령을 직렬화하고 성공 상태만 발행한다. 코어 JSON/Room 의존을 막는다. DB open 시 SQLite 기본 손상 처리의 자동 파일 삭제도 차단하고 읽기 보호 오류를 반환한다.
- [x] GREEN: `U+I`. 다른 명령 같은 revision은 한 개만 성공하고 old receipt는 옛 snapshot을 반환하지 않아야 한다. app이 실제 Room을 주입받는 wiring smoke test를 통과한다.
- [x] 커밋: `feat: 원자적 학습 저장과 중복 명령 보호 구현`. 실제 RED/GREEN·기기·결정은 [Phase 3 보고서](../../../android/docs/phase-reports/phase-03.md)에 기록한다. 소비 Phase를 위해 `ExecuteLearningCommand.startSession(request, replaceActive)`와 `CommandResult.CatalogUnavailable`을 추가했고 카탈로그 Hilt 조립도 이 Phase에서 완료했다.

**완료:** UI보다 실제 DB가 진행의 단일 원천. 최초 schema v1과 schema export를 보관하며 destructive migration을 금지한다.

## Phase 4 (~3 man-day) — 첫 안내·홈·세션 진입

**작업량:** 화면/읽기 1.0 + 세션/이동 1.1 + TDD/검토 0.9. **선행:** P3.

**Files:** Create `A/ui/onboarding/{OnboardingViewModel,OnboardingScreen}.kt`, `A/ui/home/{HomeViewModel,HomeScreen}.kt`, `A/ui/navigation/{Route,AppCoordinator}.kt`, `AI/flow/StartSessionTest.kt`, `AT/home/HomeViewModelTest.kt`; Modify `RES/values/strings.xml`, `A/bootstrap/MainActivity.kt`.

**Interfaces:** Consumes ResumePolicy, PreferencesStore, ExecuteLearningCommand. Produces `HomeViewModel.start(categoryId)`, `continueSession()`, `confirmReplace()`; `AppCoordinator`는 저장된 세션으로 SC-04를 연다.

- [x] RED: `firstLaunchRequiresOnboardingSave`, `homeShowsCountsTenSevenThree`, `replaceCancelPreservesSession`, `continueKeepsFixedOrder`를 작성한다. UI-01·UND-09와 시작 저장 실패를 기대한다.
- [x] RED 실행: ViewModel·StartSessionTest를 필터 실행한다.
- [x] 구현: SC-01/02의 HTML 카피·사진·방향·카테고리·가능 수·Review 수·Continue·하단 탭·Settings 진입을 연결한다. DG-02의 계속/교체/취소를 실제 저장과 연결한다. 초기 읽기 오류는 학습을 막고 복구를 요청한다.
- [x] GREEN: 안내→홈→카테고리→저장된 첫 사진, 홈→Continue, 교체 세 가지 결과를 실제 APK에서 확인한다. 아직 P5 기능은 완료로 표시하지 않는다.
- [x] 커밋: `feat: 첫 안내와 홈 및 학습 세션 진입 구현`. 실제 RED/GREEN·기기 화면·디자인 기준 변경은 [Phase 4 보고서](../../../android/docs/phase-reports/phase-04.md)에 기록한다. 홈 문구는 새 HTML("0 of 10 learned · 10 ready")을 따르고, Review·Browse·My signs는 소유 Phase까지 비활성이다.

**완료:** 안내 완료·ready 수·고정 세션 순서가 DB에 기반한다. Browse·복습·기록 경로는 후속 Phase 소유로 명시한다.

## Phase 5 (~3 man-day) — 실제 카드 덱·정답·완료

**작업량:** 덱/UI 1.0 + 저장/팝업/결과 1.1 + TDD/시각 대조 0.9. **선행:** P4.

**Files:** Create `A/ui/learning/{LearningViewModel,LearningScreen,CardDeck,AnswerSheet,SessionSummaryScreen}.kt`, `AT/learning/LearningViewModelTest.kt`, `AI/learning/RecallFlowTest.kt`.

**Interfaces:** Consumes 저장 상태·현재 카드·다음 2개 ID. Produces `classify(status)`, `acknowledgeAnswer()`, LearningUiState Question/AnswerPending/Summary/Empty/ReadFailure. 팝업은 별도 커서가 아니라 pendingAnswer로 현재 사진을 결정한다.

- [x] RED: `leftRevealsOnlyAfterSave`, `rightNeverRevealsMeaning`, `lastLeftWaitsBeforeSummary`, `deckUsesNextRealCards`를 작성한다. QUIZ-01~07을 UI까지 검증한다. 진행 수 0→1, preview 수 2→1→0을 assert한다.
- [x] RED 실행: 유스케이스·ViewModel·RecallFlowTest를 순서대로 실행한다.
- [x] 구현: SC-04/05와 DG-01 전체 문구·순번·지역·진행·방향·양쪽 버튼·저장 잠금·다음/결과 확인·세션 합계를 구현한다. 음성 자리는 P11에서 실제 연결하며 선택 음원을 자동 재생하지 않는다.
- [x] GREEN: 버튼만으로 10개 세션 완료·마지막 왼쪽 답 확인·저장 실패 답 비공개를 확인한다. 접근성 텍스트에도 답을 미리 넣지 않는다.
- [x] 커밋: `feat: 사진 덱과 정답 확인 및 세션 결과 구현`. 실제 RED/GREEN·기기 화면은 [Phase 5 보고서](../../../android/docs/phase-reports/phase-05.md)에 기록한다. Undo(P7)·세션 복습(P8) 버튼은 소유 Phase까지 비활성이다.

**완료:** 핵심 학습이 실제로 저장되며 가짜 화면 순차 재생이 아니다. Undo·복습 버튼의 후속 연결은 P7/P8에서 완료한다.

**요구 변경(2026-10-21, SRS FR-26):** `rightNeverRevealsMeaning`의 의미를 "오른쪽 KNOWN 저장 뒤 AnswerPending·정답 팝업으로 가지 않으며, 질문 화면·접근성 텍스트에 답을 미리 넣지 않는다"로 좁힌다. 오른쪽 누름 유지 미리보기(P6)와 I know it 버튼 뒤 직전 표현 확인(P7)은 이 테스트의 위반이 아니라 FR-26의 허용 예외다. 해당 Phase에서 테스트 이름·설명을 이 의미에 맞게 갱신하고, 예외 동작은 별도 테스트로 검증한다.

## Phase 6 (~3 man-day) — 모바일 스와이프

**작업량:** 순수 policy 0.8 + Compose 입력/표시 1.2 + 경계·기기 검증 1.0. **선행:** P5.

**Files:** Create `D/policy/SwipePolicy.kt`, `D/model/Gesture.kt`, `A/ui/learning/SwipeGestureAdapter.kt`, `DT/policy/SwipePolicyTest.kt`, `AI/learning/SwipeTest.kt`; Modify `A/ui/learning/CardDeck.kt`.

**Interfaces:** Produces `reduce(GestureState, GestureSample): GestureDecision` with Continue/Cancel/Commit(status)/Tap, 그리고 오른쪽 유효 상태의 진입·이탈을 알리는 Peek(on). Peek는 표시만 바꾸고 저장 명령을 만들지 않는다. Adapter가 dp→px·pointer ID·고정 앱 경계를 전달하고 Commit을 P5의 classify로 연결한다.

- [x] RED: `quarterWidthCommits`, `verticalFirstNeverClassifies`, `frameExitCommitsOnce`, `secondPointerCannotFinishFirst`, `dragDoesNotOpenPhoto`와 GST-01~09·QUIZ-10을 작성한다. 폭 320에서 79.68/80/80.32px와 동등 dp 입력을 검증한다. FR-26 누름 유지 미리보기로 `heldRightPastThresholdPeeksWithoutSaving`, `releaseWhilePeekingCommitsKnown`, `dragBackFromPeekCancels`, `farLeftFromPeekCommitsReview`, `leftDragNeverPeeks`, `peekClosesOnCancelAndFrameExit`를 추가한다(AC-25).
- [x] RED 실행: policy JVM과 실제 drag UI를 실행한다.
- [x] 구현: Theme 토큰을 확정 디자인 토큰(src/styles.css :root)으로 바꾸고, P5의 SC-04 학습·DG-01 정답 화면을 확정 디자인(원형 버튼·사진 위 칩·전체 화면 정답 카드)으로 고친다. P1/P4 시각 테스트 기대값도 같은 변경에서 갱신한다.
- [x] 구현: 10dp 축·25% 조건·±45% 이동·±8도·한 pointer·경계 완료·취소·up 중복 차단을 연결한다. 사진 버튼/세로 스크롤/저장 중/pending 입력을 분리한다. 미리보기는 움직이는 카드가 아닌 학습 화면 고정 위치에 한국어·뜻·조작 안내(Let go / Drag back / Far left)로 표시하고 접근성 트리에서 제외한다. 첫 안내·학습 하단 안내 문구(Hold to check the meaning / Not sure? Swipe right and hold…)를 HTML과 맞춘다.
- [x] GREEN: 양방향 앱 경계·짧은 드래그·다른 손가락·cancel을 API 26/target에서 확인하고 버튼 결과와 비교한다. 실제 손가락으로 누름 유지→해제/되돌림/왼쪽 전환 세 결과의 DB 기록을 확인한다.
- [x] 커밋: `feat: 화면 경계에 맞춘 모바일 스와이프 구현`. 실제 RED/GREEN·기기 DB 확인·디자인 기준 변경은 [Phase 6 보고서](../../../android/docs/phase-reports/phase-06.md)에 기록한다. `SwipePolicy.reduce`는 밀도 환산값 `GestureConfig`를 세 번째 인자로 받는다.

**완료:** HTML처럼 화면 밖 포인터를 무한히 따라가지 않고 실제 다음 카드가 드러난다. 오른쪽 누름 유지로 저장 전에 뜻을 확인할 수 있다.

## Phase 6B (~3 man-day) — 기억 단계·학습 이력·기존 기록 마이그레이션

**작업량:** 도메인 규칙·설정 0.9 + 저장/마이그레이션 1.1 + TDD/화면 표시 1.0. **선행:** P6. **배경:** 2026-10-25 SRS FR-28·5.5절 추가. P7의 Undo·정정이 이 모델 위에서 동작하므로 P7보다 먼저 한다.

**Files:** Create `D/model/{MemoryLevel,StudyHistory}.kt`, `D/policy/MemoryPolicy.kt`, `DT/policy/MemoryPolicyTest.kt`, `R/storage/LearningStateMigration.kt`, `RT/storage/LearningStateMigrationTest.kt`, `RI/storage/StudyHistoryStoreTest.kt`; Modify `D/model/{Card,LearningState}.kt`, `D/policy/{SelectionPolicy,LearningReducer}.kt`, `R/storage/{Entities,LearningStateCodec,RoomLearningStore}.kt`, `A/ui/learning/{LearningScreen,AnswerSheet}.kt`(단계 칩).

**Interfaces:** `MemoryPolicy.apply(record: MemoryRecord?, correct: Boolean, method: StudyMethod, nowMs: Long): MemoryOutcome(record, history)`와 `MemoryConfig(intervalsDays = [1,3,7,14,30], startOnCorrect = {SWIPE:3, QUIZ:2}, startOnWrong = 1)`. LearningRecord는 level·nextReviewAt·lastStudiedAt·correctCount·wrongCount·everMissed. `isReview = level <= 2`, `isKnown = level >= 3`, `isDue = now >= nextReviewAt`는 계산 함수다. 학습 이력은 aggregate 밖의 추가 전용 `study_history` 테이블에 같은 트랜잭션으로 쓴다(배포 전이므로 schema v1에 추가하고 export를 갱신한다. 배포된 DB가 생긴 뒤라면 실제 migration으로 처리). codec은 버전 1 aggregate를 읽으면 REVIEW→1단계·everMissed, KNOWN→3단계로 바꾸고 이력은 만들지 않는다. 버전 2는 다시 변환하지 않는다.

- [x] RED: MEM-01~10으로 `swipeFirstKnownStartsAtThree`, `firstWrongStartsAtOne`, `dueCorrectRaisesOneLevel`, `earlyCorrectKeepsLevelAndDate`, `levelFiveStaysWithThirtyDays`, `anyWrongResetsToOne`, `intervalsComeFromConfig`, `undoRestoresLevelCountsHistory`, `legacyReviewBecomesLevelOneWithMistake`, `migrationRunsOnce`를 작성한다. SelectionPolicy는 Due(낮은 단계 우선) → 미학습 순서로 기대값을 갱신한다(AC-29/30).
- [x] RED 실행: 고정 시각 fixture와 버전 1 aggregate 실제 행으로 실행한다.
- [x] 구현: 도메인 규칙·설정, reducer의 분류 경로, 이력 테이블·codec·마이그레이션, 학습 화면의 New word/단계 칩을 연결한다. 세션 결과 REVIEW/KNOWN은 이번 세션 선택으로 그대로 둔다.
- [x] GREEN: `U+I`, 기기에서 버전 1 데이터가 든 DB로 설치·실행해 단어별 단계·날짜·오답 이력이 보존되는지 확인한다. 실제 결과와 계획과의 차이(단계 칩은 정답 화면만, 기기 확인은 실제 DB 파일 instrumented)는 [Phase 6B 보고서](../../../android/docs/phase-reports/phase-06b.md)에 기록한다.
- [x] 커밋: `feat: 기억 단계와 학습 이력 및 기존 기록 마이그레이션 구현`.

**완료:** 모든 판단이 기억 단계·이력으로 저장되고 기존 기록이 손실 없이 이전된다.

## Phase 7 (~3 man-day) — Undo와 사진 전체 보기

**작업량:** Undo 0.8 + 확대/핀치 1.2 + TDD/복귀 1.0 + FR-26 버튼 정정 약 0.5. **선행:** P6. 정정 추가로 3 man-day를 넘으면 정정을 다음 블록으로 나누되 생략하지 않는다.

**Files:** Create `A/ui/photo/{PhotoViewer,ZoomState,ZoomGestureAdapter}.kt`, `A/ui/learning/KnownCheckToast.kt`, `AI/learning/{UndoFlowTest,KnownCorrectionTest}.kt`, `AI/photo/PhotoViewerTest.kt`, `AT/photo/ZoomStateTest.kt`; Modify `D/model/LearningCommand.kt`, `D/policy/LearningReducer.kt`, `DT/policy/LearningReducerTest.kt`, `A/ui/learning/{LearningViewModel,AnswerSheet,SessionSummaryScreen}.kt`, `A/ui/navigation/LearningCoordinator.kt`.

**Interfaces:** `undoLast(): Unit`는 메모리 UndoToken으로 새 commit, `PhotoViewer(cardId, onClose)`는 호출 카드를 보존한다. `ZoomState.changeBy(delta: Float)`·`reset()`·`pan()`·`pinch()`는 1.0~4.0 범위다. 코어 LearningCommand에 `CorrectKnownToReview(undoToken, cardId)`를 추가한다. 직전 KNOWN의 Undo snapshot 복원(P6B의 단계·누적·이력 포함)과 같은 표현의 오답 규칙(1단계)·pendingAnswer 분류를 한 transition·한 commit으로 처리하고, 새 UndoToken은 I know it 이전 상태를 가리킨다. `LearningViewModel.correctToReview()`와 4초 KnownCheck UI 상태(마지막 사진·스와이프 KNOWN에는 없음)를 제공한다.

- [x] RED: `undoRestoresPreviousDates`, `undoFromPendingAndSummary`, `secondUndoRejected`, `pinchNeverClassifies`, `closePhotoKeepsCard`를 작성한다. UND-01~05·GST-10을 검증한다. FR-26 정정으로 `buttonKnownShowsCheckForFourSeconds`, `didntKnowCorrectsAtomicallyToReview`, `undoAfterCorrectionRestoresBeforeKnown`, `lastCardButtonKnownSkipsCheck`, `swipeKnownShowsNoCheck`, `correctionSaveFailureKeepsKnown`를 추가한다(AC-26).
- [x] RED 실행: 이전 기록 존재/미존재 fixture와 실제 확대 UI를 실행한다. 정정은 receipt·revision 경쟁을 포함한 실제 Room commit으로 실행한다.
- [x] 구현: 상단 Undo·팝업 Undo·결과 Undo를 동일 명령에 연결한다. 원본 전체·100~400%·50%p 버튼·Reset view·핀치·이동·닫기·이미지 조작과 분류 분리를 구현한다. 확대 닫기는 학습·상세 화면 이동을 함께 일으키지 않는다(HTML 수정 사항). KnownCheck는 다음 분류·Undo·화면 이동·4초 경과로 닫히고 TalkBack에는 상태 알림으로 읽힌다.
- [x] GREEN: DB 기록/날짜/진행 복원·token 1회·사진 전체 가독성과 복귀를 확인한다. revision은 Undo해도 증가하며 Player가 연결된 뒤 확대 stop 회귀에 포함한다. 버튼 KNOWN→I didn’t know→정답 팝업→확인→다음, 정정 뒤 Undo를 실제 기기에서 확인하고 결과 수가 1개로 유지되는지 본다.
- [x] 커밋: `feat: 직전 분류 복원과 간판 사진 확대 구현`. 실제 RED/GREEN·기기·결정은 [Phase 7 보고서](../../../android/docs/phase-reports/phase-07.md)에 기록한다. 정정은 토큰의 이전 상태에서 REVIEW로 다시 분류하는 한 전이로 만들었고, 거절 사유 `INVALID_CORRECTION`을 추가했다.

**완료:** HTML의 사진 탭/Expand와 Undo 세 진입점, I know it 버튼 뒤 정정이 모두 동작한다.

## Phase 8 (~3 man-day) — 전체 보기·자유 학습·복습

**작업량:** 전체 보기 0.8 + 복습/ready 1.2 + TDD/통합 1.0. **선행:** P7.

**Files:** Create `A/ui/catalog/{BrowseViewModel,BrowseScreen}.kt`, `D/application/ObserveReviewAvailability.kt`, `AT/catalog/BrowseViewModelTest.kt`, `AI/flow/ReviewScopeTest.kt`; Modify `A/ui/home/HomeViewModel.kt`, `A/ui/learning/SessionSummaryScreen.kt`.

**Interfaces:** `startSet(categoryId: CategoryId, setIndex: Int)`, `startReview(scope: ReviewScope)`; ReviewScope는 All/Session(sessionId), 자유 학습 request는 BROWSE다. ready 갱신은 Clock과 주입된 scheduler를 사용한다.

- [x] RED: `browseIncludesNotYetDueKnown`, `homeReviewDiffersFromSessionReview`, `readyUpdatesAtExactDueTime`, `summaryCountsExcludeSkipped`를 작성한다. SEL-10·QUIZ-12와 기존 SEL 전체를 실행한다.
- [x] RED 실행: 고정 시각/복습 직전·경계·직후와 10/7/3 세 묶음 UI를 실행한다.
- [x] 구현: SC-03 카테고리 선택·한국어 목록·Set n·Start this set, 홈 전체 REVIEW·결과 세션 REVIEW·0개 안내·홈 복귀·후보 없음 Browse this category를 연결한다. 표현 목록에 답을 미리 표시하지 않는다.
- [x] GREEN: 전체 복습/세션 복습/자유 학습이 서로 다른 후보를 쓰며 활성 세션 교체 확인을 공유하는지 확인한다. foreground 경계·onResume만 갱신하고 알림/서버는 추가하지 않는다.
- [x] 커밋: `feat: 전체 표현 탐색과 자유 학습 및 복습 구현`. 실제 RED/GREEN·기기·결정은 [Phase 8 보고서](../../../android/docs/phase-reports/phase-08.md)에 기록한다. 홈의 진입점은 기존 캐러셀 홈에 연결했고 확정 디자인 홈은 P10B에서 구성한다.

**완료:** 이미 아는 카드·날짜 전 카드도 원하는 묶음으로 다시 학습 가능하다.

## Phase 9 (~3 man-day) — 기록·필터·상세·출처

**작업량:** 목록/필터 0.8 + 상세/날짜/출처 1.2 + TDD/복귀 1.0. **선행:** P8.

**Files:** Create `A/ui/catalog/{RecordsViewModel,RecordsScreen,DetailViewModel,DetailScreen}.kt`, `A/ui/format/DateTimeFormatter.kt`, `AT/catalog/RecordsViewModelTest.kt`, `AI/catalog/RecordDetailTest.kt`; Modify 사진 확대 진입과 하단 navigation.

**Interfaces:** `records(filter: RecordFilter): StateFlow<RecordsUiState>`, `openDetail(cardId)`, `format(epochMs, locale, zone): String`. 목록은 lastClassifiedAt 내림차순/ID 순, 상세 조회는 read-only다.

- [x] RED: `recordsSortByLatestChoice`, `filtersDoNotMutateRecords`, `detailBackRestoresFilterAndScroll`, `sourceExplainsFictionalScene`를 작성한다. QUIZ-11·AC-10을 검증한다.
- [x] RED 실행: ALL/REVIEW/KNOWN·동일 시각·빈 목록 fixture와 상세 왕복을 실행한다.
- [x] 구현: SC-06/07의 수집 수·행·상태·빈 목록/필터·Show all·Start learning·원문·뜻·맥락·최근/다음 날짜·Ready to revisit·About this scene을 HTML대로 구현한다. AI 가상 장면과 지역 참고·변환 내역을 표시한다.
- [x] GREEN: DB snapshot 전후 동일·선택 필터/스크롤 복귀·원본 사진 확대·기기 시간대 표시를 확인한다. Listen은 P11의 공통 재생 제어기로 연결할 자리를 유지한다.
- [x] 커밋: `feat: 학습 기록 필터와 표현 상세 및 출처 구현`. 실제 RED/GREEN·기기·결정은 [Phase 9 보고서](../../../android/docs/phase-reports/phase-09.md)에 기록한다. 장면 출처는 카탈로그 `scenes`의 `fictional`·`modification`(photo-credits.json과 같은 값)으로 읽고, 하단 탭 Learn·My words·Settings를 이번에 넣었다.

**완료:** 기록 목록·상세·확대·Learn 탭 왕복이 완성된다.

## Phase 10 (~3 man-day) — 설정·초기화·오류·빈 상태

**작업량:** 설정/reset 0.9 + 실패 UI 1.0 + 장애 TDD 1.1. **선행:** P9.

**Files:** Create `A/ui/settings/{SettingsViewModel,SettingsScreen}.kt`, `A/ui/navigation/ConfirmationDialogs.kt`, `A/ui/format/{UiText,FailureMapper}.kt`, `AI/recovery/{ReadRecoveryTest,FailurePreservationTest}.kt`, `AT/settings/SettingsViewModelTest.kt`; Modify 기존 각 화면의 공통 오류 영역·사진 오류 상태.

**Interfaces:** `retryFailedCommand()`, `cancelFailure()`, `retryRead()`, `requestReset()`·`confirmReset()`는 실패 명령/명시적 확인을 구분한다. 재시도 envelope는 P3에서 재사용한다.

- [x] RED: `readRetryRestoresPendingThenNext`, `resetKeepsOnboardingAndVoice`, `skipAllDoesNotCountAsLearning`, `cancelErrorDoesNotConfirmAnswer`를 작성한다. DB-11/12·GST-11·UND-10·UI-07을 포함한다.
- [x] RED 실행: 분류/확인/Undo/start/skip/reset 저장 실패와 read 손상을 실제 UI 경계에 주입한다.
- [x] 구현: How swiping works 재보기→Done→설정, Data on this device, Reset 활성 조건·DG-03, 읽기 오류 DG-04·제한 홈, Retry/Cancel, 사진 Try again/Skip, 전부 skip·후보/복습/기록/필터 빈 상태를 완성한다. 에러 종류별 원래 데이터를 보존한다.
- [x] GREEN: ER-01~06/09·EM-01~05 전부 시연. 답 확인 저장 실패는 팝업을 남기고, 읽기 재시도 후 확인은 다음 사진/결과로 이어져야 한다.
- [x] 커밋: `feat: 설정과 기록 초기화 및 실패 복구 구현`. 실제 RED/GREEN·기기·결정은 [Phase 10 보고서](../../../android/docs/phase-reports/phase-10.md)에 기록한다. 읽기 손상 상태의 명시적 초기화를 위해 `LearningStore.replaceUnreadable()`을 추가했고, 파일 자체가 열리지 않는 손상은 지우지 않는다.

**완료:** UI의 임시 준비 상태는 음성/언어 외에는 남기지 않는다. Reset으로 콘텐츠·안내·음성을 지우지 않는다.

## Phase 10B (~3 man-day) — 연속 학습·하루 목표·학습 달력

**작업량:** 학습일 모델·연속 계산 0.9 + 홈·결과·연속 화면·3탭 1.3 + TDD/기기 0.8. **선행:** P10. **배경:** 2026-10-24 SRS FR-27·5.4절 추가.

**Files:** Create `D/model/StudyDays.kt`, `D/policy/StreakPolicy.kt`, `D/port/LocalDateProvider.kt`, `R/time/SystemLocalDateAdapter.kt`, `DT/policy/StreakPolicyTest.kt`, `A/ui/streak/{StreakViewModel,StreakScreen,WeekStrip,MonthCalendar}.kt`, `AT/streak/StreakViewModelTest.kt`, `AI/streak/StreakFlowTest.kt`; Modify `D/model/LearningState.kt`, `D/policy/LearningReducer.kt`, `R/storage/LearningStateCodec.kt`, `A/ui/home/{HomeViewModel,HomeScreen}.kt`, `A/ui/learning/SessionSummaryScreen.kt`, `A/ui/navigation/{Route,AppCoordinator}.kt`, `RES/values/strings.xml`, `A/bootstrap/InjectionModules.kt`.

**Interfaces:** `LearningState.studyDays: Map<LocalDateKey, Int>`. Classify 전이가 처리 시각의 현지 날짜 수를 1 늘리며 Undo snapshot·Reset 상태에 포함된다. `LocalDateProvider.dateOf(epochMs): LocalDateKey`(기기 시간대, 테스트 대역 교체 가능). `StreakPolicy.summarize(studyDays, today, goal = 10): StreakSummary(current, best, todayCount, goalMet, week: List<DayMark>)`, `StreakPolicy.month(studyDays, yearMonth, today): List<DayMark>`. Room은 aggregate 한 행의 codec 필드만 늘리며 테이블을 추가하지 않는다. 필드가 없는 기존 행은 빈 학습일로 읽고, 형식이 잘못된 값은 읽기 보호 오류다.

- [x] RED: STK-01~08로 `firstClassificationOfDayStartsStudyDay`, `yesterdayKeepsStreakUntilTodayEnds`, `twoDayGapResetsToZero`, `undoToZeroRemovesStudyDay`, `correctionKeepsDayCount`, `resetClearsStudyDays`, `localMidnightSplitsDays`, `bestStreakAcrossHistory`를 작성한다. UI는 `homeShowsWeekAndTodayGoal`, `summaryShowsStreakAndGoal`, `calendarMarksGoalStudiedTodayFuture`, `settingsTabKeepsBackBehavior`(AC-27/28).
- [x] RED 실행: 고정 시각·시간대 fixture(자정 직전/직후, 시간대 변경)와 실제 Room commit으로 실행한다.
- [x] 구현: 홈을 확정 디자인으로 다시 구성한다(인사·연속 카드·이번 주 7칸·오늘 x/10·Continue 또는 Start learning 카테고리 선택·Review·All signs). 결과 화면에 연속·목표·이번 주를 추가하고 SC-10 연속 학습 화면(현재·최고·이번 달 학습일/분류 수·월 달력·이전 달 이동)과 Learn / My words / Settings 3탭을 만든다. 알림·배지·자동 세션은 만들지 않는다.
- [x] GREEN: `U+I`, 실제 기기에서 오늘 첫 분류→연속 증가, Undo→감소, Reset→0, 시스템 날짜·시간대를 바꾼 뒤 새 분류의 날짜를 확인한다. HTML의 같은 화면과 시각을 비교한다.
- [x] 커밋: `feat: 연속 학습과 하루 목표 및 학습 달력 구현`. 실제 RED/GREEN·기기·결정은 [Phase 10B 보고서](../../../android/docs/phase-reports/phase-10b.md)에 기록한다. 확정 디자인처럼 진행 중 세션이 있으면 홈은 Continue learning만 보이고, 세션 교체(DG-02)는 Review·All signs에서 열린다.

**완료:** 연속 학습이 저장 기록에서 계산되며 Undo·정정·Reset·재실행 후에도 일치한다. 홈·결과·연속 화면이 확정 디자인과 같다.

## Phase 10C (~3 man-day) — 4지선다 어휘 퀴즈

**작업량:** 문제 은행·출제 엔진 1.0 + 퀴즈 화면·설정 1.1 + TDD/기기 0.9. **선행:** P10B. **배경:** 2026-10-25 SRS FR-29/30·5.6절 추가.

**Files:** Create `D/model/{QuizQuestion,QuizItem,QuizMode}.kt`, `D/policy/{QuizSelectionPolicy,DistractorPolicy,QuizGrader}.kt`, `D/port/QuizBankPort.kt`, `R/catalog/{BundledQuizBankAdapter,QuizBankValidator}.kt`, `ASSET/quiz/questions.json`, `DT/policy/{QuizSelectionPolicyTest,DistractorPolicyTest,QuizGraderTest}.kt`, `RT/catalog/QuizBankValidatorTest.kt`, `A/ui/quiz/{QuizViewModel,QuizStartScreen,QuizQuestionScreen,QuizResultScreen}.kt`, `AT/quiz/QuizViewModelTest.kt`, `AI/quiz/QuizFlowTest.kt`; Modify `A/ui/home/HomeScreen.kt`(Quiz 카드), `A/ui/settings/SettingsScreen.kt`(채점 방식), `R/storage/RoomPreferencesStore.kt`, `D/application/ExecuteLearningCommand.kt`(AnswerQuiz 명령), `RES/values/strings.xml`.

**Interfaces:** `QuizSelectionPolicy.candidates(mode, cards, records, category): List<CardId>`(Random=문제 있는 전체, Mistake=1~2단계∧everMissed, Category=카테고리), `DistractorPolicy.pick(answer, cards, confusablePairs, random): List<CardId>?`(같은 카테고리 우선, 부족하면 다른 카테고리, 4개 불가 시 null), `QuizGrader`는 채점만 하고 단계 변경은 `LearningCommand.AnswerQuiz(cardId, chosenId, itemId)`가 P6B MemoryPolicy(QUIZ)로 처리한다. 같은 itemId는 receipt로 한 번만 반영한다. 채점 방식은 PreferencesStore의 `quizGrading = INSTANT|CHECK`이며 Reset에서 유지한다. 문제 은행은 영어 en 문장과 검수 상태를 가지며 ja는 P17에서 추가한다.

- [x] RED: MCQ-01~12로 `randomIncludesUnlearned`, `mistakeNeedsLevelOneTwoAndMissedBefore`, `categoryCountsPerCategory`, `optionsAreFourDistinctWithOneAnswer`, `confusablePairsNeverShareOptions`, `oneQuestionPerCardPerQuiz`, `shortPoolReportsAvailableCount`, `noValidOptionsSkipsQuestion`, `answerCommitsOnceEvenOnDoubleTap`, `leavingMidQuizKeepsAnswered`, `quizAnswerCountsTowardStudyDay`, `checkModeSubmitsOnlyOnConfirm`, 문제 은행 검증(정답 한국어 미노출·ID 연결·유형)을 작성한다(AC-31/32).
- [x] RED 실행: 고정 seed 난수와 실제 Room commit으로 실행한다.
- [x] 구현: 홈 Quiz 카드→SC-11 시작(모드·카테고리·가능 수)→SC-12 문제(진행률·유형·영어 문제·보기 4개·즉시/확인 후 채점·정답 단어와 뜻·다음)→SC-13 결과(정답 수·정답률·틀린 단어·Review wrong words·Play again). 퀴즈 답은 스와이프 Undo를 만료시킨다. 퀴즈에는 Undo가 없다.
- [x] GREEN: `U+I`, 기기에서 세 모드·두 채점 방식·중도 이탈·학습일 반영을 확인하고 HTML의 같은 화면과 비교한다.
- [x] 커밋: `feat: 기억 단계와 연동된 4지선다 어휘 퀴즈 구현`. 실제 RED/GREEN·기기·결정은 [Phase 10C 보고서](../../../android/docs/phase-reports/phase-10c.md)에 기록한다. Review wrong words는 세션 복습 범위를 "quiz" 이름으로 재사용하고, 채점 방식 열은 schema v1에 추가했다.

**완료:** 퀴즈와 스와이프가 같은 기억 단계를 쓰며 퀴즈 결과가 Review·Mistake·학습일에 일관되게 반영된다.

## Phase 11 (~3 man-day) — 40개 음원의 실제 로컬 재생

**작업량:** 자산/검증 0.6 + player/어댑터 1.2 + TDD/디코딩 1.2. **선행:** P10.

**Files:** Create `R/audio/{AudioManifestAdapter,Media3SpeechAdapter,PlaybackGeneration}.kt`, `D/application/{PlayKorean,StopKorean}.kt`, `ASSET/audio/typecast/g01.mp3~g20.mp3`, `ASSET/audio/gemini/g01.wav~g20.wav`, `RT/audio/PlaybackGenerationTest.kt`, `RI/audio/AudioDecodeTest.kt`; Modify `A/bootstrap/InjectionModules.kt`, 답/상세 공통 SpeechControl.

**Interfaces:** 설계서 KoreanSpeechPort의 `state`, `play(AudioAssetRef, requestId)`, `stop(StopReason)`를 실제 구현한다. `AudioAvailability`는 Available/Missing/Invalid이며 반대 음성 대체가 없다.

- [x] RED: `missingVoiceClipDoesNotBorrowOtherVoice`, `cancelLoadingInvalidatesCallback`, `replayStartsAtZero`, `allFortyClipsDecodeOffline`를 작성한다. AUD-07/08/14 및 ER-07/08을 기대한다.
- [x] RED 실행: 제어 가능한 준비 callback과 실제 MP3/WAV decoder를 각각 실행한다.
- [x] 구현: 현재 40개 파일·manifest를 그대로 옮기고 ID/원문/hash/헤더를 검사한다. Idle/Loading/Playing/Failed·Listen/Cancel/Stop/Retry·unavailable을 연결한다. 답/상세에는 선택 언어 해설 아닌 한국어 원문만 읽는다.
- [x] GREEN: 부끄/Kore 각 20개 duration·시간 진행·종료·반복·실패를 실제 기기에서 확인한다. API 키·TTS 호출·자동 재생이 없어야 한다.
- [x] 커밋: `feat: 두 목소리의 오프라인 한국어 음원 재생 구현`.

**완료:** fake Audio가 아니라 실제 로컬 파일을 듣는다. 기존 설정 attribution·생성 이력도 자산 인계에 유지한다.

## Phase 12 (~3 man-day) — 음성 선택·미리듣기·선호 저장

**작업량:** 선택/설정 0.9 + 저장 순서/격리 1.0 + TDD/복원 1.1. **선행:** P11.

**Files:** Create `D/application/{ChangeVoice,PreferencesCoordinator}.kt`, `A/ui/settings/VoicePicker.kt`, `AT/settings/VoiceSelectionTest.kt`, `AI/settings/VoiceSettingsTest.kt`; Modify PreferencesStore 구현·Settings/Detail/Answer 공통 음성 표시.

**Interfaces:** `ChangeVoice.execute(VoiceId): VoiceChangeResult`, `retryVoicePreference(generation: Long)`; PreferencesCoordinator는 선호 쓰기를 직렬화하고 current voice generation을 확인한다.

- [x] RED: `defaultIsBooqoo`, `voiceSwitchStopsWithoutAutoplay`, `sampleUsesCoffeeInSelectedVoice`, `oldVoiceRetryCannotOverwriteNewChoice`, `onboardingWriteDoesNotOverwriteVoice`를 작성한다. AUD-01~06/09를 검증한다.
- [x] RED 실행: 부끄→Kore→부끄 빠른 선택·쓰기 실패·callback 역전·cold restart fixture를 실행한다.
- [x] 구현: SC-08 Korean voice 두 선택·선택 표시·현재 음성 샘플 커피·provider/voice 라벨·부분 가용 안내를 완성한다. 답/상세/설정이 같은 선택을 쓰고 새 선택은 자동 재생하지 않는다. 선호 실패는 실행 선택 유지·비차단 재시도다.
- [x] GREEN: 실제 Kore 선택→샘플→학습 답→상세→프로세스 재실행에서 같은 목소리를 확인한다. 같은 음성 재선택은 재생/저장을 새로 하지 않는다.
- [x] 커밋: `feat: 목소리 선택과 미리듣기 및 선호 유지 구현`.

**완료:** HTML의 Settings 두 목소리 선택이 모두 실제로 동작하며 ER-10도 보완한다.

## Phase 13 (~3 man-day) — Android 뒤로·복원·재생 중단

**작업량:** Back/수명주기 0.9 + 실제 프로세스 복구 0.9 + 기기 TDD 1.2. **선행:** P12.

**Files:** Create `A/ui/navigation/BackPolicy.kt`, `A/platform/lifecycle/AppInterruptionAdapter.kt`, `AT/navigation/BackPolicyTest.kt`, `AI/lifecycle/{RecreationTest,InterruptionTest}.kt`, `android/test-fixtures/process-death-scenarios.json`, `android/tools/verify-process-death.ps1`; Modify AppCoordinator/Voice engine의 중단 연결.

**Interfaces:** `BackPolicy.resolve(AppNavigationState): BackDecision`, `AppInterruptionAdapter`가 OnStop/잠금/focus loss/noisy를 StopReason으로 전달한다. 학습 상태는 Room, 화면 상태는 ViewModel/복원 가능 UI 값, Undo는 프로세스 Coordinator다.

- [x] RED: `pendingBackDoesNotAcknowledge`, `recreateKeepsUndoAndFilter`, `processDeathRestoresPendingWithoutUndo`, `focusLossNeverAutoResumes`를 작성한다. UND-06/07·AUD-10/11·UI-02~06/10을 검증한다.
- [x] RED 실행: Back table 단위 테스트와 실제 Activity 재생성·중단을 실행한다. `ActivityScenario.recreate`만으로 process death를 통과 처리하지 않는다.
- [x] 구현: SC-01~09·DG-01~04 Back 우선순위·저장 중 잠금·미확인 답 우선·홈 Continue·필터/스크롤·Undo 수명을 연결한다. 백그라운드/잠금/포커스 상실/이어폰 분리를 stop에 연결한다.
- [x] GREEN: 외부 host script로 시나리오 저장→앱 종료/force-stop→재실행→새 검증을 수행한다. 저장 직후 UI 전 종료·정답 대기·일반 ACTIVE 각각 DB 결과만 복구하고 재생을 재개하지 않아야 한다.
- [x] 커밋: `feat: Android 뒤로가기와 프로세스 복원 및 재생 중단 구현`.

**완료:** 웹 Esc를 Android Back의 확인으로 옮기지 않는다. 첫 안내 종료·모달 취소·상세 목록 복귀도 검증한다.

## Phase 14 (~3 man-day) — 저장 장애·경쟁·복원 통합

**작업량:** 장애 도구 0.7 + 경쟁/스키마/생성 테스트 1.2 + 재현 수정 1.1. **선행:** P13.

**Files:** Create `RI/storage/{CommitCancellationTest,ConcurrentWriteTest,SchemaRetentionTest,CorruptDatabaseTest}.kt`, `DT/policy/GeneratedCommandSequenceTest.kt`, `android/test-fixtures/failing-seeds.json`; Modify P3의 codec/command와 P10 복구 중 재현된 결함 파일만.

**Interfaces:** LearningStore와 CommandEnvelope는 유지한다. 테스트 전용 FaultPoint는 BeforeWrite/AfterStateWrite/AfterCommitBeforeResponse이며 production에서 외부 조작할 수 없게 한다.

- [x] RED: `resetThenOldRetryNeverResurrects`, `staleUndoCannotOverwriteNewState`, `cancelAfterCommitReadsPersistedResult`, `corruptOpenPreservesOriginalFile`를 작성한다. UND-11/12·DB-13~16·QLT-05를 포함한다.
- [x] RED 실행: 실제 DB의 동시 coroutine·응답 소실·파일 손상·고정 seed 명령열을 실행한다. fake와 실제 어댑터 계약도 재실행한다.
- [x] 구현: 원자성·receipt 정리·오래된 Undo·취소·재조회·손상 보호의 결함을 회귀 테스트로 수정한다. Room/SQLite의 자동 손상 삭제까지 막고 원본 파일이 보존되는지 검사한다.
- [x] GREEN: `U+I`, 수천 단계 seed에서 cursor/results/pending/ID/revision 불변식. 최초 DB v1의 schema export·동일 schema 앱 업그레이드 보존을 검사한다. 실제 과거 schema가 생긴 경우에만 모든 migration 경로를 추가하며 가짜 v2를 제품에 만들지 않는다. 미지원 버전은 보호 오류다.
- [x] 커밋: `test: 저장 경쟁과 손상 및 복원 회귀 검증 강화`.

**완료:** 읽기 실패를 빈 학습으로 덮지 않으며 unresolved 중요 결함을 최종 QA로 떠넘기지 않는다.

## Phase 15 (~3 man-day) — HTML 전체 동등성 1차 완성

**작업량:** 화면/카피 대조 0.9 + 이미지/음성/메모리 0.8 + 접근성 1차·수정 1.3. **선행:** P14.

**Files:** Create `AI/parity/HtmlParityTest.kt`, `android/docs/html-parity-checklist.md`, `android/docs/performance-baseline.md`, `AI/stability/RepeatedUsageTest.kt`; Modify 기존 theme/layout·이미지 캐시·Player 해제 파일 중 실제 차이만.

**Interfaces:** 기존 기능/포트 변경 없이 `SC/DG/FR → 화면 증거 → 검증 결과`를 출력하는 인수 checklist를 만든다. 미구현 placeholder/debug fake를 production wiring에서 제거한다.

- [x] RED: `allPrototypeActionsHaveWorkingRoutes`, `repeatPhotoVoiceCyclesReleaseResources`, `questionSemanticsNeverContainMeaning`를 작성한다. GST-12·AUD-12·QLT-06/07과 기존 HTML FR-01~23을 대조한다.
- [x] RED 실행: 9화면·4대화상자·설정 2음성·20카드 전체의 버튼/드래그를 실제 APK에서 확인한다. 영어를 baseline으로 390dp 스크린샷과 현재 HTML을 비교한다.
- [x] 구현: 색상·정보 순서·여백·사진 crop·겹친 덱·버튼·pop-up 위치·전환·disabled/empty/error 차이를 수정한다. 320/430dp·짧은 화면·큰 글자·TalkBack 1차 문제도 고친다.
- [x] GREEN: HTML checklist 누락 0, 주요 기능 dummy 0. 기준 기기의 cold start/프레임/peak memory·100회 카드/확대/음성 반복을 기록하고 OOM/ANR/player 누수/중복 저장을 제거한다. 움직임 감소·48dp 터치·OS inset을 확인한다.
- [x] 커밋: `fix: HTML 전체 화면 동등성과 모바일 사용성 보완`. 실제 검증·결정·차이는 [Phase 15 보고서](../../../android/docs/phase-reports/phase-15.md)와 [HTML 동등성 체크리스트](../../../android/docs/html-parity-checklist.md)에 기록한다.

**완료:** **기존 HTML의 모든 기능이 Android에서 실제 동작하는 첫 기준점**. 일본어는 후속 필수 범위이고 이를 최종 완료로 선언하지 않는다.

## Phase 16 (~3 man-day) — 영어·일본어 앱 언어

**작업량:** 플랫폼/리소스 1.0 + 상태/순서 보존 1.0 + locale TDD 1.0. **선행:** P15.

**Files:** Create `A/platform/locale/{AppLanguagePort,AppCompatLanguageAdapter,LanguageSelectionPolicy}.kt`, `A/ui/settings/LanguagePicker.kt`, `RES/values-ja/strings.xml`, `RES/xml/locales_config.xml`, `AT/locale/LanguageSelectionPolicyTest.kt`, `AI/locale/LocaleRecreationTest.kt`; Modify manifest·Settings·UiText·각 화면의 resource 매핑.

**Interfaces:** `current(): AppLanguageState`, `choose(LanguageChoice): LanguageApplyResult`; LanguageChoice=System/Explicit(tag). 기기 목록 우선·en/ja 정규화·미지원 en을 구현하며 DB에 locale 선호를 추가하지 않는다.

- [x] RED: `systemLocaleListSelectsSupportedLanguage`, `explicitJapaneseOverridesEnglishDevice`, `localeChangeKeepsInFlightCommandAndPending`, `slowJapaneseResponseCannotReplaceEnglish`, `undoDoesNotResetLocaleOrVoice`를 작성한다. LOC-01~08·AUD-13·UND-08이다.
- [x] RED 실행: 가짜 locale·지연 해설과 API 26/32/33/target의 실제 앱 언어 재생성을 실행한다. (2026-10-27: API 26·32·33·37 완료. API 37의 사진 확대 재생성 테스트는 Espresso 유휴 확인 멈춤이 간헐적으로 있다 — [Phase 16 보고서](../../../android/docs/phase-reports/phase-16.md))
- [x] 구현: System default/English/日本語 선택·플랫폼 저장/시스템 설정 동기화·AppCompat 호스트·autoStoreLocales·수동 locale 목록을 연결한다. 모든 UI·오류·접근성·날짜/숫자를 리소스화하고 일본어 UI 초안을 채운다. 해설 조회에 cardId+locale+revision 키/generation을 적용한다. (해설 조회는 ViewModel 단위 `mapLatest`로 같은 결과를 냈다. 차이는 Phase 16 보고서)
- [x] GREEN: 학습/답/결과/확대/기록/저장 중 외부 언어 변경에도 동일 상태·Undo·음성을 유지하고 소리/drag만 멈춰야 한다. StartSession/Classify의 재실행이 없어야 한다.
- [x] 커밋: `feat: 영어와 일본어 앱 언어 및 상태 보존 구현`. (실제 커밋: `38caa47` 1차, `40cd2f9` 마무리)

**완료:** 설정 언어 선택과 플랫폼 언어가 같은 값을 쓰며 UI 하드코딩이 남지 않는다. 해설·감수 완료는 P17이다.

## Phase 17 (~3 man-day) — 문화 해설·감수·확장

**작업량:** 20개 ja/기존 en 편집 1.1 + 감수 대응 0.8 + fallback/검증 1.1. **선행:** P16, 독립 문안 감수 가용성.

**Files:** Create `ASSET/explanations/ja.json`, `R/catalog/{ExplanationResolver,EditorialValidator}.kt`, `RT/catalog/{ExplanationResolverTest,EditorialValidatorTest}.kt`, `android/docs/localization-review.csv`; Modify en.json·languages.json·UI 리소스·지역/분류 문안·서식 검증 task.

**Interfaces:** `readExplanation(CardId, LearnerLocale): ExplanationResult`의 요청/실제 언어/fallback을 완성한다. 의미·맥락은 항목 전체 fallback, sourceMeaningRevision·review metadata·승인 상태를 검증한다.

- [x] RED: `missingJapaneseContextFallsBackWholeItem`, `bothPacksMissingKeepsPendingAndShowsError`, `draftCannotShip`, `newLanguageDoesNotChangeLearningSchema`를 작성한다. LOC-09~15/17/18/20·UI-12·QLT-04다.
- [x] RED 실행: ja 한 필드만 누락·en까지 손상·미감수·인자 뒤바뀜·가상 새 언어 fixture를 실행한다.
- [x] 코드·초안 구현: 일본어 20해설·40퀴즈, 분류·지역, fallback 안내·pending 보호·재조회, 감수 검증 task를 구현했다. 상세 TDD·실행 증거는 [Phase 17 보고서](../../../android/docs/phase-reports/phase-17.md).
- [ ] 구현·독립 감수 완료: 20개씩 en/ja 의미·맥락·분류·지역과 UI 문구, P10C 퀴즈 문제 문장(ja)을 문화에 맞게 편집한다. 김밥/국수/소품샵/한복대여 등을 단어별로 오역하지 않는다. 원문 의미·현지 자연스러움을 독립 검토하고 승인/날짜/reviewer/source revision을 남긴다. 두 팩 모두 없으면 답을 확인한 것으로 만들지 않고 오류·재시도·가능 Undo를 제공한다.
- [ ] GREEN: en/ja 각 20/20 승인·UI 키/인자/숫자/날짜·두 언어 오프라인·Reset 선택 유지·새 언어 fixture. 독립 감수가 미완료면 draft를 승인으로 바꾸지 않고 Phase 미완료/대기로 기록한다.
- [ ] 커밋: `feat: 문화에 맞춘 영어 일본어 해설과 현지화 검증 구현`.

**현재:** Phase 미완료/감수 대기. en/ja 해설 승인 각 0/20, 파일 감수 0/6. draft release gate 차단은 정상이다. 커밋은 사용자 요청 전 보류한다.

**완료:** 영어·일본어가 모두 정식 지원 범위다. 기계 생성 초안이나 영어 fallback만으로 일본어 완료를 주장하지 않는다. 외부 대기일은 1인 man-day와 분리한다.

## Phase 17B·17C·17D — 현장 미션 확장 (각 ~3 man-day)

상세 Files/Interfaces/RED/GREEN/증거는 [현장 미션 구현 계획](2026-10-27-field-mission-plan.md) T1~T6을 따른다. P17B 완료([보고서](../../../android/docs/phase-reports/phase-17b.md)), P17C Android 구현·자동 검증은 [보고서](../../../android/docs/phase-reports/phase-17c.md) 참조. 수동 TalkBack 확인 대기, P17D 미착수. 기존 HTML 수정·이미지 50표현 확장은 포함하지 않는다.

- [x] P17B: T1 입력·판정 계약, T2 Secret·접근·quota·idempotency·배포 검증.
- [ ] P17C: T3/T4/T5 구현·자동 검증 완료. 수동 TalkBack 음성 탐색 확인은 남아 있다.
- [ ] P17D: T6 새 실제 사진 홀드아웃·임계값 검증·실기기→Worker→JEV·운영 인계.
- [ ] 독립 감수 대상에 신규 상황/화면 en/ja 추가. P17 감수와 P17B~D 결과를 모두 확인한 뒤 P18 진입.

## Phase 18 (~3 man-day) — SRS 전체 인수·접근성

**작업량:** 자동/기기 전체 인수 1.1 + 문화/접근성 0.9 + 사용자 관찰/기록 1.0. **선행:** P17 독립 감수 및 P17B/C/D 완료.

**Files:** Create `AI/acceptance/{FullAcceptanceTest,OfflineLanguageTest,AccessibilityTest}.kt`, `android/docs/acceptance-matrix.md`, `android/docs/user-observation.md`; Modify 재현된 결함과 대응 회귀 테스트만.

**Interfaces:** 새 제품 기능 없음. FR/SC/DG/ER/EM/NFR/AC/AP와 기존 설계 150개 및 현장 미션 T1~T6 테스트의 증거 위치를 매핑한다. 결과는 Passed/Failed/Blocked와 재현 조건을 갖는다.

- [x] RED: `fullPrototypeJourneyInEnglishAndJapanese`, `questionTalkBackDoesNotLeakAnswers`, `largeTextKeepsConfirmationReachable`, `offlineInstallNeedsNoLanguageDownload` 및 이전 web golden 비교를 작성한다. LOC-16/19·UI-08/09/11/13을 검증한다.
- [x] RED 실행(2026-10-28 API 26·33, API 37은 Espresso 멈춤으로 제외, 430dp 전용 확인 없음 — [Phase 18 보고서](../../../android/docs/phase-reports/phase-18.md)): 320/390/430dp·짧은 높이·200%·TalkBack·en-XA/ar-XB·en/ja·API 26/32/33/target 매트릭스를 실행한다. reduced motion·OS Back·오디오 focus도 포함한다.
- [ ] 구현/보정(2026-10-28: 실제 실패 1건 `EncryptedMissionAccess` 메인 스레드 디스크 접근을 고치고 재실행. 시험자 관찰은 참여자 미확보로 미수행): 실제 실패만 회귀로 고치고 전체 인수 재실행한다. SRS 관찰 목표를 위해 한글을 대략 읽는 시험자 5명(영어/일본어 각 최소 2명)에게 첫 카드·방향·10개 완주를 관찰한다. 표현 5개의 의미 회상도 기록하되 점수 기능을 추가하지 않는다. SC-14~17 촬영 안내 이해·재촬영·O/X/보류 이해와 기존 오프라인 기능을 추가 관찰한다.
- [ ] GREEN: AC-01~40·기존 150개 설계 및 현장 미션 T1~T6 케이스·오류/빈 상태 체크리스트 통과. 사용자 목표 4/5 이상 달성 여부를 기록하고 실패/참여자 미확보는 숨기지 않는다. 관찰을 확보하지 못한 경우 시험 목표 완료를 주장하지 않는다.
- [x] 커밋: `test: Android 전체 요구사항과 두 언어 인수 검증`(`458d81a`, 본문에 Phase 미완료 명시).

**완료:** HTML 동등성뿐 아니라 SRS 추가 요구가 모두 증거를 가진다. 중요 결함/감수 미완료/인수 실패가 있으면 P19의 보정 대상으로 넘기되 완료 표시하지 않는다.

## Phase 19 (~3 man-day) — 보정 여유·최종 설치본·인계

**작업량:** 확인된 보정 최대 1.5 + 설치/패키지 검사 0.8 + 인계/전체 회귀 0.7. **선행:** P18. 보정이 적으면 조기 종료 가능.

**Files:** Create `android/docs/{release-checklist,handover,known-issues}.md`, `android/tools/verify-package.ps1`; Modify 실제 발견한 결함의 소유 파일/테스트·`android/app/build.gradle.kts` 패키징/검증 task. 산출 APK·스크린샷·로그는 Git 제외 artifacts에 둔다.

**Interfaces:** 새 기능 없음. 패키지 검사는 merged manifest·설치 APK·실제 언어 가용성·자산/키/권한을 검사하고 보고서와 SHA-256을 출력한다.

- [x] RED(2026-10-28, [Phase 19 보고서](../../../android/docs/phase-reports/phase-19.md)): 남은 버그별 최소 재현을 먼저 추가한다. `installedApkContainsBothLocalesAndFortyAudioClips`, `releaseWiringContainsNoFakeOrSecret`, `appBundleLanguageSplitIsDisabled`도 검증한다. UI-14·QLT-08과 Review Focus 5를 실제 설치에서 확인한다.
- [x] RED 실행: 실제 설치 APK와 bundle 산출물의 언어/자산·선택 변경을 검사한다. Gradle 설정 문자열만 보고 통과시키지 않는다.
- [x] 구현/보정(언어 split 끔, Media3 권한 2개 제거): 불필요한 언어 split을 끄고 두 리소스/해설/음원을 최초 설치에 포함한다. 중요 결함을 회귀로 고치며 기간 초과면 추가 ~3 man-day 블록으로 재산정하고 기능을 빼지 않는다.
- [x] GREEN(debug QA 설치본 기준. release는 일본어 draft로 차단되어 감수 뒤 재실행): `U+I+B`, 배포 후보 빌드와 API 26/target 새 설치·같은 schema 재설치·비행기 모드 전 흐름을 검증한다. 새 수정이 있으면 관련 suite와 전체 인수를 다시 실행한다.
- [x] 커밋: 사람 gate가 열려 있어 "전체 인수 완료" 대신 `chore: Android 설치본 검사와 인계 정리`로 커밋했다.

**완료:** 검증한 소스 commit·설치 가능한 QA APK·SHA-256·문서·증거·실행법을 인계한다. production 서명/Play 업로드는 수행하지 않는다. 실패가 남으면 남은 기능/원인/다음 작업을 명시하고 완료나 버그 0을 선언하지 않는다.

## 5. 모든 기능의 구현·인수 추적

### 5.1 기능 요구사항 전체

구현 Phase가 여러 개면 기능 분할 소유이고, 최종 전체 회귀는 P18/P19다. HTML에 보이는 기능을 다국어에 밀려 생략하지 않는다.

| SRS ID | 기능 | 구현 Phase |
| --- | --- | --- |
| FR-01 | 최초 안내·다시 보기·완료 저장 | P4, P10 |
| FR-02 | 카테고리·총수·ready·최대 10개 | P2, P4, P8, P10B |
| FR-03 | 현재 사진·순번·지역·실제 뒷카드 | P5, P6 |
| FR-04 | 왼쪽 정답·듣기·확인·마지막 결과 | P5, P11 |
| FR-05 | 전체 원본·확대·축소·이동·Reset | P7 |
| FR-06 | 오른쪽 KNOWN·7일·해제 시 저장·답 팝업 없이 다음 | P2, P5, P6 |
| FR-07 | 왼쪽 REVIEW·24시간·pending | P2, P3, P5, P6 |
| FR-08 | 터치/클릭/접근성 분류 버튼 | P5, P6, P18 |
| FR-09 | 스와이프·경계·pointer·취소 | P6 |
| FR-10 | 상단/팝업/결과 Undo·수명 | P7, P13, P14 |
| FR-11 | 합계·상태 수·skip·마지막 답 우선 | P5, P8 |
| FR-12 | 전체 REVIEW와 세션 REVIEW | P8 |
| FR-13 | 고정 순서·Continue·미확인 답 복원 | P4, P10, P13 |
| FR-14 | 전체 보기·카테고리·Set·날짜 무관 | P8 |
| FR-15 | 기록 필터·상세·출처·시점·음성 | P9, P11 |
| FR-16 | 확인/취소 초기화·선호 보존 | P10, P17 |
| FR-17 | 설치 후 모든 자산 오프라인 | P11, P17, P19 |
| FR-18 | 실제 재생·중지·반복·실패·중단 | P11, P13 |
| FR-19 | 저장·읽기·사진·음원 실패 보호 | P3, P10, P11, P14 |
| FR-20 | 부끄/Kore 선택·기본·재실행 | P12 |
| FR-21 | 선택 음성의 커피 미리듣기 | P12 |
| FR-22 | 음성 교체 중지·누락 대체 금지 | P11, P12 |
| FR-23 | Android Back·재생성·종료·중단 | P13 |
| FR-24 | 기기/English/日本語·상태 유지 | P16 |
| FR-25 | 사용자 언어의 자연스러운 문화 해설 | P17 |
| FR-26 | 누름 유지 뜻 미리보기·버튼 뒤 확인·원자적 정정 | P6, P7 |
| FR-27 | 연속 학습·하루 목표·학습 달력 | P10B, P10C |
| FR-28 | 기억 단계·학습 이력·마이그레이션 | P6B, P7 |
| FR-29 | 4지선다 어휘 퀴즈 | P10C |
| FR-30 | 채점 방식 설정 | P10C |

### 5.2 화면·대화상자·오류·빈 상태 전체

| ID | 인수할 화면·조건 | 소유 Phase |
| --- | --- | --- |
| SC-01 | 최초 Let’s explore·재보기 Done | P4, P10 |
| SC-02 | 카테고리·Review·Continue·탭·설정 | P4, P8 |
| SC-03 | Browse·분류 칩·한국어 목록·묶음 | P8 |
| SC-04 | 사진 덱·질문·판단·Undo·진행 | P5~7 |
| SC-05 | 결과·세션 복습·홈·Undo | P5, P7, P8 |
| SC-06 | 기록·필터·정렬·빈 화면 | P9 |
| SC-07 | 상세·시점·출처·사진·Listen | P9, P11 |
| SC-08 | 안내·음성·샘플·언어·초기화 | P10, P12, P16 |
| SC-09 | 전체 원본·핀치·버튼·닫기 | P7 |
| DG-01 | REVIEW 뒤 정답·확인·Undo | P5, P7 |
| DG-02 | 활성 세션 계속/교체/취소 | P4 |
| DG-03 | 초기화 확인/취소 | P10 |
| DG-04 | 읽기 오류·재시도·초기화·취소 | P10, P14 |
| ER-01 | 분류 저장 실패·Retry/Cancel | P3, P5, P10 |
| ER-02 | 답 확인 실패·팝업 유지 | P5, P10 |
| ER-03 | Undo 실패·기존 상태 유지 | P7, P10 |
| ER-04 | 새 세션 저장 실패 | P4, P10 |
| ER-05 | 읽기 실패·손상 보호 | P10, P14 |
| ER-06 | 사진 오류·Try again/Skip | P10 |
| ER-07 | 음원 실패·Retry audio | P11 |
| ER-08 | 선택 음원 누락·비활성 | P11 |
| ER-09 | 초기화 실패·기존 기록 유지 | P10 |
| ER-10 | 음성 선호 실패·현재 선택 유지 | P12 |
| EM-01 | 후보 0·Browse this category | P4, P8, P10 |
| EM-02 | 복습 0·Nothing to review yet | P8, P10 |
| EM-03 | 기록 0·Start learning | P9, P10 |
| EM-04 | 필터 0·Show all | P9, P10 |
| EM-05 | 모든 사진 제외·홈 | P10 |

### 5.3 비기능·원칙 전체

| ID | 충족 조건 | 소유 Phase |
| --- | --- | --- |
| NFR-01 | 오프라인 전체 흐름 | P11, P17~19 |
| NFR-02 | 상태 원자성·중복/복원 | P3, P13, P14 |
| NFR-03 | 320/390/430dp·작은 높이·inset | P1, P15, P18 |
| NFR-04 | 48dp·200%·TalkBack·대체 입력 | P6, P15, P18 |
| NFR-05 | UI/접근성 사전 답 노출 없음 | P5, P15, P18 |
| NFR-06 | 단일 음성·교체/중단·늦은 이벤트 | P11~13 |
| NFR-07 | 계정·키·전송·런타임 TTS 없음 | P11, P19 |
| NFR-08 | 응답·decode·메모리·player 해제 | P15, P18 |
| NFR-09 | 20사진/40음원·ID/원문/hash | P2, P11, P19 |
| NFR-10 | en/ja 승인·확장·서식·fallback | P16~19 |
| NFR-11 | 경계·DI·TDD·계약/기기 테스트 | 전 Phase, P18/P19 최종 |
| AP-01 | 코어 방향 의존·Android 배제 | P1부터 U에서 지속 |
| AP-02 | 생성자 주입·시간/ID/어댑터 대역 | P1~3, P11~13 |
| AP-03 | RED/GREEN/리팩터 증거 | 전 Phase |
| AP-04 | 저장 성공 기반·원자성 | P3~5, P14 |
| AP-05 | 문자열 키·인자·조각 조립 금지 | P1, P16, P17 |
| AP-06 | 문화·의미·문안 감수 | P2 준비, P17 승인 |
| AP-07 | 언어·ID·학습 분리 | P2, P16, P17 |
| AP-08 | 취소·실패·늦은 응답 | P3, P11~14, P16~18 |

### 5.4 SRS 인수 시나리오 전체

| ID | 인수 내용 | 선행 구현·최종 검증 |
| --- | --- | --- |
| AC-01 | 최초·기본 부끄·10/7/3 | P4/P12 → P18 |
| AC-02 | 10개·답 비공개·뒷카드 | P5 → P18 |
| AC-03 | 오른쪽 해제·짧은/세로/다른 pointer | P6 → P18 |
| AC-04 | 왼쪽·답·확인·24시간 | P2/P5 → P18 |
| AC-05 | 마지막 왼쪽 답 우선 | P5 → P18 |
| AC-06 | 세 위치 Undo·선호 불변 | P7/P16 → P18 |
| AC-07 | process death·pending | P13 → P18 |
| AC-08 | 읽기 재시도·답→다음 | P10/P14 → P18 |
| AC-09 | 전체/세션 복습·날짜 전 | P8 → P18 |
| AC-10 | 기록·필터·상세·확대 | P7/P9 → P18 |
| AC-11 | 설정 교체·중지·샘플 | P12 → P18 |
| AC-12 | Kore 일관·재실행 | P12/P13 → P18 |
| AC-13 | 누락/파손·자동 대체 없음 | P11 → P18 |
| AC-14 | Reset 범위·콘텐츠/선호 보존 | P10/P17 → P18 |
| AC-15 | 사진/저장/초기화 실패 | P10/P14 → P18 |
| AC-16 | 모든 Back | P13 → P18 |
| AC-17 | 홈키/잠금/focus·재생성 | P13 → P18 |
| AC-18 | 오프라인 40음원·전 기능 | P11/P17 → P18/P19 |
| AC-19 | TalkBack/200%/화면 크기 | P15 → P18 |
| AC-20 | 기기/앱/OS en/ja | P16 → P18 |
| AC-21 | locale·상태·늦은 응답 | P16 → P18 |
| AC-22 | 두 언어 UI/20해설·감수 | P17 → P18 |
| AC-23 | 오프라인 ja·Reset·언어 확장 | P17 → P18/P19 |
| AC-24 | 경계/DI/TDD·경쟁·실기기 | 전 Phase → P18/P19 |
| AC-25 | 누름 유지 미리보기·해제/되돌림/왼쪽 전환 | P6 → P18 |
| AC-26 | 버튼 뒤 4초 확인·정정·Undo | P7 → P18 |
| AC-27 | 학습일·연속 규칙·Undo/정정/Reset·자정 | P10B → P18 |
| AC-28 | 홈·결과·연속 화면 표시 일치 | P10B → P18 |
| AC-29 | 단계 규칙·간격·Undo 복구 | P6B/P7 → P18 |
| AC-30 | 버전 1 기록 마이그레이션 | P6B → P18 |
| AC-31 | 퀴즈 3모드·2유형·보기 검증·제출 1회 | P10C → P18 |
| AC-32 | 채점 방식·학습일·Undo 만료 | P10C → P18 |

## 6. 설계 테스트 150개의 완료 소유

각 케이스의 입력·기대 결과는 구현 설계서 10절을 읽는다. 아래 소유는 해당 케이스를 끝까지 완성할 Phase이며 코어 단위 검증이 먼저 시작될 수 있다. 이후 변경은 관련 케이스를 회귀 실행한다. 소유 Phase가 없는 케이스는 허용하지 않는다.

| Phase | Test IDs |
| --- | --- |
| P1 | QLT-01~02 |
| P2 | SEL-01~09, QUIZ-08~09 |
| P3 | DB-01~10, QLT-03 |
| P4 | UND-09, UI-01 |
| P5 | QUIZ-01~07 |
| P6 | GST-01~09, QUIZ-10, QUIZ-13 |
| P6B | MEM-01~10 |
| P7 | UND-01~05, GST-10, QUIZ-14 |
| P8 | SEL-10, QUIZ-12 |
| P9 | QUIZ-11 |
| P10 | DB-11~12, GST-11, UND-10, UI-07 |
| P10B | STK-01~08 |
| P10C | MCQ-01~12 |
| P11 | AUD-07~08, AUD-14 |
| P12 | AUD-01~06, AUD-09 |
| P13 | UND-06~07, AUD-10~11, UI-02~06, UI-10 |
| P14 | UND-11~12, DB-13~16, QLT-05 |
| P15 | GST-12, AUD-12, QLT-06~07 |
| P16 | UND-08, AUD-13, LOC-01~08 |
| P17 | LOC-09~15, LOC-17~18, LOC-20, UI-12, QLT-04 |
| P18 | LOC-16, LOC-19, UI-08~09, UI-11, UI-13 |
| P19 | UI-14, QLT-08 |

### 6.1 RED 단계의 핵심 assertion 기준

아래는 각 Phase RED 테스트에서 고정할 핵심 assertion이다. 전체 테스트는 위 ID의 세부 입력·실패 경로도 포함한다. 변수는 각 테스트 fixture/관찰 결과이며 예시를 제품 코드에 복사해 하드코딩하지 않는다.

| Phase | 핵심 assertion 코드 |
| --- | --- |
| P1 | `assertFalse(domainImports.any { it.startsWith("android.") || it.startsWith("androidx.") })` |
| P2 | `assertEquals(86_401_000L, after.records[g01]?.nextReviewAtMs)` |
| P3 | `assertEquals(1L, afterTwoIdenticalCommands.revision)` |
| P4 | `compose.onNodeWithText("10 ready · 10 signs").assertIsDisplayed()` |
| P5 | `assertEquals(g01, saved.pendingAnswer)`; `assertEquals(2, previews.size)` |
| P6 | `assertEquals(1, boundaryCommitEvents.size)` |
| P7 | `assertEquals(before.state, afterUndo.state)`; `assertTrue(afterUndo.revision > before.revision)` |
| P8 | `assertEquals(setOf(g01), sessionReviewIds.toSet())`(fixture의 g02는 현재 KNOWN) |
| P9 | `assertEquals(beforeRead, afterDetailRead)` |
| P10 | `assertEquals("learn", recovered.route)`; `assertEquals(g01, recovered.pendingAnswer)` |
| P6B | `assertEquals(3, afterFirstSwipeKnown.level)`; `assertEquals(1, migratedReview.level)`; `assertTrue(migratedReview.everMissed)` |
| P10B | `assertEquals(5, summary.current)`; `assertEquals(0, afterUndo.studyDays[today] ?: 0)` |
| P10C | `assertEquals(4, item.options.distinct().size)`; `assertEquals(1, historyAfterDoubleTap.size)` |
| P11 | `assertEquals(40, successfullyDecodedClips.size)` |
| P12 | `assertEquals(VoiceId("typecast"), savedAfterRapidChoices.selectedVoiceId)` |
| P13 | `assertNull(afterProcessRestart.undoToken)`; `assertEquals(g01, afterProcessRestart.pendingAnswer)` |
| P14 | `assertEquals(originalFileSha256, failedOpenFileSha256)` |
| P15 | `assertTrue(parityChecklist.all { it.passed })` |
| P16 | `assertEquals(beforeLanguageChange.learning, afterLanguageChange.learning)` |
| P17 | `assertEquals(20, approvedJapaneseExplanations.size)`; `assertFalse(draftReleaseValidation.passed)` |
| P18 | `assertEquals(24, passedSrsAcceptanceCases.size)` |
| P19 | `assertEquals(setOf("en", "ja"), installedSupportedLocales)` |

P3의 fixture는 ACTIVE 세션이 있는 revision 0·동일 분류 2회다. P12는 부끄→Kore→부끄·느린 저장/old Retry fixture다. P15의 checklist는 5절의 HTML 기능/화면 전체로 자동 생성해 빈 목록의 all=true를 금지한다. P18은 case ID 고유 24개를 함께 검사한다.

## 7. 완료·변경 통제

### 7.1 전체 완료 조건

- HTML의 모든 모바일 기능·9화면·4대화상자·20카드·40음원이 실제 Android에서 동작한다.
- FR-01~30, NFR-01~11, AC-01~32, ER-01~10, EM-01~05와 AP-01~08의 소유/증거가 빠지지 않는다.
- 150개 설계 케이스는 실제 구현 테스트/감수/기기 인수로 연결된다. 웹의 기존 43개 통과로 Android 통과를 대신하지 않는다.
- en/ja UI·카드 해설·지역·분류·오류·접근성·서식이 준비되고 문화/원문 감수가 승인된다.
- 설치본 오프라인 검증·Back·process 복원·음성 중단·누락/저장/읽기 오류에서 데이터 손실·중복 분류가 없다.
- CI·아키텍처 검사·기기/locale 결과·코어 분기 커버리지 90% 보조 기준을 만족하고 중요 결함이 없다. 수치만으로 미검증을 숨기지 않는다.
- QA APK·SHA-256·source commit·실행법·제약·증거가 같은 버전을 가리킨다.

### 7.2 범위와 외부 의존

스토어 심사·production 인증서·배포 계정·독립 감수자/시험자 대기·기능 추가는 개발 작업량과 별도다. 영어/일본어 자체는 제외 범위가 아니다. 감수자 미확보는 P17 gate, 시험자 미확보는 P18 관찰 gate로 기록한다. 1명이 여러 Phase를 병렬 개발한 것으로 시간을 줄이지 않는다.

각 Phase 종료 시 다음 Phase의 계약이 실제 산출물과 일치하는지 자체 리뷰한다. interface 변경·원본 HTML 변경·SRS 추가가 생기면 관련 Phase/coverage/공수를 함께 갱신한다. 버그를 숨기거나 UI 기능을 빼서 57 man-day에 맞추지 않는다.

### 7.3 이번 계획 작성의 확인 범위

기준 commit은 `2485df9`, HTML SHA-256은 `1535c506cc894c2ac211f0e6cf6594f53a56c27fa9e46cfa5375340aaae2bec3`다. HTML 내부 6개 코드가 src 원본과 같고 사진 20개·표현 20개·Typecast/Gemini 음원 각 20개를 포함함을 재확인했다.

이 문서는 계획이며 Android 프로젝트·Phase·RED/GREEN·앱 인수가 실행됐다는 뜻이 아니다. 이번 변경은 계획서와 연결 문서에 한정하고 HTML·코드·사진·음원을 변경하지 않는다.
