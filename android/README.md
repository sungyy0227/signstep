# SignStep Android

2026-11-02: 현장 미션 화면을 아이콘 카드·3단계·하단 고정 동작·결과 사진 카드로, 남은 횟수를 알약으로 정리하고 해석 결과·저장 상세 사진의 회색 여백을 없앴다. 최신 QA APK/AAB는 `../artifacts/phase-27/signstep-debug.{apk,aab}`, [Phase27 보고서](docs/phase-reports/phase-27.md).
2026-11-02: 간판 해석·저장 상세 화면을 사진/원문·의미 요약/단어 카드/문맥으로 정리했다. 최신 QA APK/AAB는 `../artifacts/phase-26/signstep-debug.{apk,aab}`, [Phase26 보고서](docs/phase-reports/phase-26.md). 저장·해석 동작은 유지한다.

2026-11-02: 첫 실행은 스와이프만, 나머지 7개 기능은 첫 진입 때 기능별 아이콘·3단계 카드가 있는 흰색 하단 시트로 안내한다. 설정의 **Feature guides**에서 다시 열 수 있으며 확인/스킵 상태는 별도 로컬 저장소에 보관한다. 제작 방식 문구는 학습 목적/재생 설명으로 정리했다. 최신 APK/AAB는 `../artifacts/phase-25/refined/signstep-debug.{apk,aab}`, 검증은 [Phase25 보고서](docs/phase-reports/phase-25.md).

2026-11-01 사용자 선택 이름 **SignStep**과 카드·간판 통합 2안 아이콘을 적용했다. 패키지 ID는 `com.koreansignswipe`로 유지한다. 최신 QA APK/AAB는 `../artifacts/phase-24/signstep-debug.{apk,aab}`, 검증 결과는 [Phase24 보고서](docs/phase-reports/phase-24.md)에 있다. 이전 이름은 과거 작업 이력이다.

## 최신 기능 — Phase 23 간판 의미 해석기와 Saved Signs

업종 분류 해석기를 **한국어 간판 의미 해석기**로 바꿨다(원문·4언어 의미·표현별 설명·문맥, `sign-meaning-v1`). READ 결과는 사진과 함께 Room v5 `saved_signs`·`files/signs`에 자동 저장되고, My words의 **Learning Words / Saved Signs** 전환에서 AI 호출·크레딧 없이 오프라인으로 다시 본다. 옛 Shops 기록은 v5에서 삭제하고, 학습 초기화는 Saved Signs를 지우지 않는다(사용자 결정). [Phase 23 보고서](docs/phase-reports/phase-23.md).

## 최신 콘텐츠 — Phase 22

사용자 확정 기준은 **30단어·3분류 각10·단어당 실사풍 생성 사진1장·단일 한국어 음성의 일반/느림 재생·4언어 각30해설/60문제**다. HTML 프로토타입은 이전 자료로 보존한다. 2026-10-29 C음원30개 전부 적용과 자동 검증을 완료했다. QA APK/AAB는 `../artifacts/phase-22/`에 있다. C(`ko-kr-concierge-5`, 서울말 여성 화자)를 비교 청취로 선택했으며 [Phase22 보고서](docs/phase-reports/phase-22.md)에 생성·검증 결과를 기록한다. 기존 학습 기록을 보존하며 삭제된 단어의 진행 세션을 정합화한다. 이전 Phase 설명의20단어·두 화자 고정 수치는 과거 구현 이력이다.

원천은 [30단어 목록](../docs/content/2026-10-28-vocabulary-30.json), 최신 요구는 [PRD18절](../PRD_SRS.md)이다. 언어 자료는 en/ja/zh-CN/zh-TW 모두 독립 감수 전 draft이고 실제 휴대폰/TalkBack·사용자 관찰 gate는 남아 있다.


Kotlin Android 앱. 현재 구현 범위는 **Phase 1: 실행·DI·첫 안내 화면의 시각 기반**, **Phase 2: 20개 카탈로그·순수 학습 규칙**, **Phase 3: Room 원자적 저장·중복 명령 보호**, **Phase 4: 첫 안내·홈·세션 진입(Warm 디자인)**, **Phase 5: 사진 덱·정답 확인·세션 결과**, **Phase 6: 모바일 스와이프·누름 유지 뜻 미리보기·확정 디자인 학습 화면**, **Phase 6B: 기억 단계·학습 이력**, **Phase 7: Undo 세 진입점·I know it 뒤 정정·사진 전체 보기와 확대**, **Phase 8: 전체 보기(All signs)·자유 학습·홈 복습·세션 복습·ready 자동 갱신**, **Phase 9: My words 기록·필터·표현 상세·장면 출처·하단 탭**, **Phase 10: 설정·초기화(읽기 손상 포함)·사진 오류·실패 복구**, **Phase 10B: 연속 학습·하루 목표·학습 달력·확정 디자인 홈**, **Phase 10C: 기억 단계와 연동된 4지선다 퀴즈(Random·Mistakes·Category, Instant·Check first)**, **Phase 11: 부끄·Kore 40개 음원의 오프라인 재생(Listen·Cancel·Stop·Retry)**, **Phase 12: 설정의 목소리 선택·커피 미리듣기·선호 저장과 실패 재시도**, **Phase 13: Android 뒤로가기 정책·재생성/프로세스 종료 복원·백그라운드와 포커스 상실 시 재생 중단**, **Phase 14: 저장 취소·동시 쓰기·스키마 보존·손상 파일 보호 회귀와 오래된 Undo 차단, 생성 명령열 불변식**, **Phase 15: HTML 전체 동등성 1차 완성(모든 프로토타입 동작의 실제 경로·결과/전체 보기/My words 화면 정렬·좁은 화면과 큰 글자·사진 확대 중 접근성·사진 캐시·재생기 해제·성능 기준선)**, **Phase 16: 영어·일본어 앱 언어(설정·OS 설정 어느 쪽에서 바꿔도 학습·정답·확대·Undo·필터·목소리 유지, 일본어 UI 초안)**, **Phase 17 기술 구현: 일본어 해설 20개·퀴즈 40문장 초안, 항목 fallback·오류 시 pending 보호, 감수 출시 검사(독립 감수 대기로 Phase 미완료)**, **Phase 18 자동·기기 부분: 영어·일본어 전체 여정, TalkBack 답 비노출, 200%·320dp·의사 언어(en-XA·ar-XB) 도달, 오프라인 첫 일본어 전환, AC-01~40 인수 매트릭스(사람 gate로 Phase 미완료)**, **Phase 19 기술 부분: 설치본 패키지 검사(`tools/verify-package.ps1`), AAB 언어 분할 끔, 불필요 권한 제거, QA 설치본·인계 문서**, **Phase 20 AI 간판 의미 해석기: 외관 사진 → Worker → OpenAI Terra로 큰 업종·상세 설명 ID를 받아 번들 en/ja 문구로 표시, 결과는 My words › Shops에 사진과 함께 보관(실기기·일본어 감수 대기)**이다.

## 현장 미션 서버·Android 연결

2026-10-27 문서 확장: [SRS 1.4](../PRD_SRS.md), [설계](../docs/superpowers/specs/2026-10-27-field-mission-design.md), [17B~D 계획](../docs/superpowers/plans/2026-10-27-field-mission-plan.md). Phase 17B Worker 서버는 구현·배포했고 로컬 51테스트와 서버 실호출 검증을 통과했다([17B 보고서](docs/phase-reports/phase-17b.md), [서버 운영법](../server/README.md)). 17C Android 미션 목록·촬영/전처리·Worker HTTP·결과/재시도·Room v2/달력 연결을 구현했다([17C 보고서](docs/phase-reports/phase-17c.md)). 17D는 판정 평가 runner를 구현했다([17D 보고서](docs/phase-reports/phase-17d.md), [판정 검증 절차](docs/field-mission-validation.md)). 수동 TalkBack 확인, 새 사진 30장 평가, 실기기 통합 검증은 아직 수행하지 않았다.

홈의 **Field missions**에서 미션을 선택한다. **Demo access**에 운영자가 발급한 유효 토큰을 입력한 뒤 사진을 촬영·확인하고 외부 전송에 동의한다. JEV 키를 앱에 넣지 않는다. 데모 토큰은 만료되므로 필요 시 서버 운영 절차로 재발급한다. 결과 저장에 성공한 MATCH/NO_MATCH만 학습 달력에 반영되며 보류·오류는 반영하지 않는다.

## 실행

1. Android Studio에서 이 `android/` 폴더를 연다.
2. JDK 17, Android SDK Platform 37, Build Tools 36.0.0을 준비한다. `ANDROID_HOME` 또는 git에 포함되지 않는 `local.properties`의 `sdk.dir`로 SDK 위치를 지정한다.
3. Windows에서는 아래 명령을 이 폴더에서 실행한다. macOS/Linux에서는 `./gradlew`를 사용한다.

```powershell
.\gradlew.bat :domain:check :data:check :app:check :app:assembleDebug
.\gradlew.bat :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest
```

학습 규칙 golden(`test-fixtures/learning-golden.json`)은 Kotlin(`:data:check`)과 기존 JavaScript 규칙 양쪽에서 확인한다. 저장소 루트에서 실행한다.

```powershell
node --test android/tools/learning-golden.test.cjs
```

설치본: `app/build/outputs/apk/debug/app-debug.apk`. 기기가 여럿이면 `ANDROID_SERIAL`로 선택한다. 테스트 앱은 test 전용 Hilt Application을 사용하며 release에 포함되지 않는다.

## 구조·시험 장치

- `domain`: Android 의존이 없는 Kotlin/JVM 모델·포트·선정/전이/재개 정책. 공유 테스트 대역은 `src/testFixtures`이며 production에 포함하지 않는다.
- `data`: 외부 시스템 어댑터. `domain`만 참조한다. Room schema는 `data/schemas`에 버전별로 보관하며 destructive migration을 쓰지 않는다. `assets/catalog`·`assets/explanations`·`assets/scenes`가 언어 독립 카드·영어/일본어 초안 팩·사진 20장이다.
- `app`: Compose·AppCompat, `bootstrap`의 Hilt 조립. UI는 data 어댑터를 참조하지 않는다.
- domain 의존 그래프와 source 경계는 JVM 검사로 보호한다. 실제 Hilt 연결·교체와 화면 렌더링은 instrumented test로 검증한다.
- API 32/33/37 시험 장치는 Gradle `pixelApi32/33/37`로 등록되어 있다. 예: `.\gradlew.bat :app:pixelApi33DebugAndroidTest`. 이는 실행 완료를 뜻하지 않는다.
- API 26은 build-managed device의 API 27 이상 제약 때문에 `scripts/create-api26-device.ps1`로 별도 등록한다. `SignSwipe_API26`을 실행한 뒤 connected test를 사용한다.

버전·TDD·기기별 실제 검증 결과와 미구현 범위는 [Phase 1 보고서](docs/phase-reports/phase-01.md), [Phase 2 보고서](docs/phase-reports/phase-02.md), [Phase 3 보고서](docs/phase-reports/phase-03.md), [Phase 4 보고서](docs/phase-reports/phase-04.md), [Phase 5 보고서](docs/phase-reports/phase-05.md), [Phase 6 보고서](docs/phase-reports/phase-06.md), [Phase 6B 보고서](docs/phase-reports/phase-06b.md), [Phase 7 보고서](docs/phase-reports/phase-07.md), [Phase 8 보고서](docs/phase-reports/phase-08.md), [Phase 9 보고서](docs/phase-reports/phase-09.md), [Phase 10 보고서](docs/phase-reports/phase-10.md), [Phase 10B 보고서](docs/phase-reports/phase-10b.md), [Phase 10C 보고서](docs/phase-reports/phase-10c.md), [Phase 11 보고서](docs/phase-reports/phase-11.md), [Phase 12 보고서](docs/phase-reports/phase-12.md), [Phase 13 보고서](docs/phase-reports/phase-13.md), [Phase 14 보고서](docs/phase-reports/phase-14.md), [Phase 15 보고서](docs/phase-reports/phase-15.md), [Phase 16 보고서](docs/phase-reports/phase-16.md), [Phase 17 보고서](docs/phase-reports/phase-17.md), [Phase 17B 보고서](docs/phase-reports/phase-17b.md), [Phase 17C 보고서](docs/phase-reports/phase-17c.md), [Phase 17D 보고서](docs/phase-reports/phase-17d.md), [Phase 18 보고서](docs/phase-reports/phase-18.md), [Phase 19 보고서](docs/phase-reports/phase-19.md), [Phase 20 보고서](docs/phase-reports/phase-20.md), [Phase 21 보고서](docs/phase-reports/phase-21.md), [Phase 22 보고서](docs/phase-reports/phase-22.md), [Phase 23 보고서](docs/phase-reports/phase-23.md)에 기록한다. 인계는 [인계 문서](docs/handover.md), [QA 설치본 점검표](docs/release-checklist.md), [알려진 문제](docs/known-issues.md)부터 읽는다. SRS 전체 인수 결과는 [인수 매트릭스](docs/acceptance-matrix.md), 시험자 관찰은 [관찰 기록](docs/user-observation.md)이다. HTML 동등성 인수 기준은 [체크리스트](docs/html-parity-checklist.md), 측정값은 [성능 기준선](docs/performance-baseline.md)이다.

## 현지화 감수 gate

[감수 인계](docs/localization-review.md)와 [감수 기록](docs/localization-review.csv)을 따른다. 두 언어 모두 승인 0/20 상태다. `:data:verifyEditorialRelease` 및 release 빌드는 실제 독립 감수 기록이 없으면 실패한다. debug APK는 문안 검토용이며 출시 완료본이 아니다. Phase 18은 P17 및 신규 문안 감수와 P17B~D 완료 후 진행한다.

## Phase 21 진행 상태

21A~H 기술 구현·배포를 완료했다. 일일무료3회·보상횟수 공유, 설치ID, 5초 데모 광고, Room v4 미션 셔플 덱/재시작 복원, 중국어 간체·번체 초안(총4언어)을 지원한다. 서버171·0, 최신 JVM370·0·lint·디버그 APK/AAB·4언어 패키지 검사가 통과했다. API26 data48·0, app95·0(조건부skip2). 실제24HTTP/AI6호출로 서버 장부와 분석 경로를 검증했다. Worker는 ADS_MODE=demo로 배포했다.

QA APK/AAB·12장 캡처·로그는 `artifacts/phase-21/21H/`. 사람 감수·실기기·TalkBack·시험자 관찰은 계속 남아 있고, 실제 광고SDK·결제는 구현하지 않는다. [Phase21 보고서](docs/phase-reports/phase-21.md), [구현 계획](../docs/superpowers/plans/2026-10-28-ai-scan-credits-plan.md).
