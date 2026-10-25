# Phase 15 — HTML 전체 동등성 1차 완성

기준일: 2026-10-26. 범위는 [구현 계획](../../../docs/superpowers/plans/2026-10-20-android-implementation-plan.md)의 **Phase 15만**이다.

- 기준은 현재 `index.html`과 원본 `src/app.js`·`src/styles.css`, 설계서 GST-12·AUD-12·QLT-06/07, 계획 5절의 HTML 소유 FR-01~23·SC·DG·ER·EM이다.
- 인수 기준표는 [HTML 동등성 체크리스트](../html-parity-checklist.md), 측정값은 [성능 기준선](../performance-baseline.md)이다.
- 기능·포트 인터페이스는 바꾸지 않았다. 일본어·문화 해설은 P16/P17이며 이 Phase를 최종 완료로 선언하지 않는다.

## 결과 요약

프로토타입의 동작 53개 중 정상 경로 48개가 실제 APK·Room에서 동작함을 한 번의 여정 테스트로 확인했고, 오류가 있어야 나타나는 5개는 오류를 주입하는 테스트로 확인했다. HTML과 390×844dp에서 화면별 글자·위치를 대조해 **결과·전체 보기·My words 세 화면의 구성 차이**를 HTML대로 고쳤고, 좁은 화면·큰 글자·TalkBack·자원 점검에서 **결함 5개**를 찾아 고쳤다.

| 영역 | 내용 |
| --- | --- |
| **결과 화면(SC-05)** | 이전: 카테고리 제목, 원형 숫자(I know it / Review again), 원형 버튼(Review again / Home). HTML: 제목 없는 닫기(Close results), 연한 카드 두 개(I know it / **Review tomorrow**), 고정 하단의 **Review N again**(연한 빨강) + **Back to home**, Undo last swipe. HTML대로 바꿨다(Phase 10B 결정 2에서 남겨둔 차이 해소) |
| **전체 보기(SC-03)** | 이전: 가로 스크롤 칩(Culture & stays가 잘림), 흰 타일 3열. HTML: 줄바꿈되는 칩, 흰 판 위 **2열 목록**(밑줄로 나뉜 단어 + 상태 점). HTML대로 바꿨다 |
| **My words(SC-06)** | 이전: 알약형 필터, 단계 칩이 단어 위. HTML: **밑줄 탭**(All / To review / Known), 단계 칩은 카드 **오른쪽 위**. HTML대로 바꿨다 |
| **결함: 사진 확대 중 TalkBack** | 확대 화면이 덮고 있는 학습·상세 화면의 버튼(I know it, Don’t know, Close learning …)이 접근성 트리에 남아 TalkBack으로 누를 수 있었다. HTML의 모달처럼 아래 화면을 접근성에서 숨긴다(`Modifier.underPhotoViewer`) |
| **결함: 큰 글자에서 연속 카드** | 200%에서 "Best 0"이 한 글자 폭으로 눌려 세로로 찢어졌다. 제목과 Best를 줄바꿈 가능한 한 줄로 묶었다. 같은 크기에서 "간" 표식이 원 밖으로 넘치던 것도 원이 글자와 함께 커지게 했다(장식이라 접근성에서 숨김, 하드코딩 "간"을 리소스로) |
| **결함: 좁은 화면 규칙 누락** | HTML의 `max-width:350px` 규칙(옆 여백 16, 두 원형 버튼 간격 40, 칩 여백 12, 정답 단어 34, 요일 점 28)이 Android에 없었다. 크기 토큰(`SignSwipeSizes`)이 화면 폭에 따라 값을 고르게 했다. 320dp에서 결과 버튼 두 개가 서로 다른 높이가 되던 것도 같은 높이로 맞췄다 |
| **결함: 카드 전환 사진** | 카드가 앞으로 올 때 이전 카드의 사진이 잠깐 남았다가 비고, 그 뒤에 제 사진이 나왔다(덱 사진 3장을 매번 다시 디코딩). 축소 사진을 최대 12 MB까지 기억하는 캐시를 넣고, 사진 상태를 사진별로 분리했다 |
| **결함: 재생기 해제** | ExoPlayer와 재생 스레드가 첫 듣기 뒤 해제되지 않았다(테스트 전체 실행에서 재생 스레드 7개). 앱을 떠날 때(`StopReason.BACKGROUND`) 재생기를 해제하고 다음 듣기에서 새로 만든다 |
| 남은 자리표시자 제거 | 예전 홈 디자인의 문자열 18개(`home_progress`, `category_meter`, `carousel_position` …), 쓰지 않는 `ProgressBar`·`Meter`, 크기 토큰 `ring`·`barHeight`·`categoryPhoto*`를 지웠다. production 연결에 디버그용 대역은 없다(테스트 대역은 androidTest에만 있음) |

## 요구 ID와 테스트

| 요구 | 테스트 | 실행 위치 |
| --- | --- | --- |
| HTML 동작 전체 | HtmlParityTest › `allPrototypeActionsHaveWorkingRoutes`: 실제 APK·Room에서 정상 경로 48개 동작(안내·홈 칩·세션·사진 확대/축소/Reset·탭 확대·Don’t know·듣기/정지·Got it·I know it·I didn’t know·Undo 세 곳·누르고 있기·좌우 스와이프·My words 필터/Show all/상세·All signs/칩/세트·세션 교체 대화상자·Review N again·Browse this category·연속 달력 이전/다음 달·음성·채점·How swiping works·홈 Review·퀴즈 모드/카테고리/시작/보기/Check/다음/떠나기 대화상자/Play again/Review wrong words·Reset 취소/확정)을 한 번씩 실행하고 실행한 집합이 목록과 같은지 확인. 결과·전체 보기·My words 배치도 검사 | API 26/37 |
| 체크리스트 | HtmlParityChecklistTest › `parityTestCoversEveryPrototypeAction`(src/app.js의 처리기·대화상자·확대 버튼·스와이프 콜백 = 테스트 목록), `checklistNamesEveryActionAndRequirement`, `everyRowPassedWithEvidenceThatExists`(증거 메서드가 실제로 있는지, 모든 행 Passed). 증거 이름을 일부러 틀리게 바꾸면 실패함을 확인 | JVM |
| NFR-05·LOC-16 기준(영어) | HtmlParityTest › `questionSemanticsNeverContainMeaning`: 10장 각 질문에서 병합·비병합 접근성 트리의 모든 글·설명에 현재·뒤 2장의 한국어·뜻·맥락이 없음 | API 26/37 |
| NFR-04 | HtmlParityTest › `photoViewerHidesTheScreenUnderneath`(학습·상세), `controlsHaveFortyEightDpTouchTargets`(홈·학습·정답·설정·My words의 모든 누를 수 있는 요소가 48dp 이상) | API 26/37 |
| QLT-06·AUD-12 | RepeatedUsageTest › `repeatPhotoVoiceCyclesReleaseResources`(사진 100회·카드 100장·듣기/정지 100회, 메모리 증가 한도 12 MB, 중복 저장 0, 재생 스레드 1); AudioDecodeTest › `backgroundStopReleasesThePlayer` | API 26/37 |
| QLT-07 | RepeatedUsageTest › `firstEntryAndSwipesKeepDiskOffTheMainThread`(StrictMode, 앱 코드의 메인 스레드 디스크 접근 0. API 28 미만은 리스너가 없어 건너뜀), `nextPhotoIsShownInTheFirstFrame` | API 37(디스크 검사), API 26/37(사진) |
| GST-12 | RepeatedUsageTest › `zoomedPhotoSurvivesRecreationWithoutBitmapState`(150% 확대 중 저장 상태 2,276 bytes, 메모리 trim + 재생성 뒤 같은 카드·같은 배율, 저장 0회) | API 26/37 |
| FR-01~23·SC·DG·ER·EM | 체크리스트의 행별 증거(기존 Phase 테스트 포함) | JVM, API 26/37 |

## 화면 대조 (390×844dp, 영어)

에뮬레이터 화면을 `wm size 1024x2216`(420dpi → 390×844dp)로 맞추고, 같은 상태의 HTML을 390×844 브라우저에서 열어 화면별 글자와 위치(dp)를 비교했다. 학습 화면은 질문 106 vs 112, 사진 142~648 vs 152~655, 원형 버튼 688 vs 695(HTML은 가짜 상태 표시줄 30px 포함)로 여백 차이 10dp 안이다. 첫 안내·홈·정답·상세·설정·연속 학습·퀴즈는 정보 순서·문구가 같았다. 의도한 차이(파란 계열 등)는 체크리스트 5절에 적었다.

| 크기 | 확인 화면 | 결과 |
| --- | --- | --- |
| 390×844dp | 첫 안내·홈·학습·정답·결과·전체 보기·My words·상세·설정·연속·퀴즈·사진 확대·초기화 확인 | 위 세 화면 수정 뒤 일치 |
| 320×568dp (짧은 화면) | 첫 안내·홈·학습·정답·결과·퀴즈 | 첫 안내 두 안내 카드와 정답 카드의 듣기는 스크롤로 닿는다(HTML도 스크롤). 결과 버튼 높이 수정 |
| 430dp | 첫 안내·홈·학습·정답·결과 | 이상 없음 |
| 390dp, 글자 200% | 홈·학습·정답·결과·퀴즈 | 연속 카드·"간" 표식 수정 뒤 이상 없음 |
| 320×568dp, 글자 200% | 홈·학습·정답 | 두 판단 버튼이 첫 화면에 보이고, 정답의 뜻·맥락·듣기·확인은 스크롤로 닿는다 |

화면 증거(API 37): [결과](images/phase-15-api37-390dp-summary.png), [전체 보기](images/phase-15-api37-390dp-browse.png), [My words](images/phase-15-api37-390dp-records.png), [홈 200%](images/phase-15-api37-390dp-font200-home.png), [학습 320dp·200%](images/phase-15-api37-320dp-font200-learning.png).

## TDD 증거

로그는 git에서 제외되는 저장소 루트 `artifacts/phase-15/`에 있다.

| 단계 | 명령 | 결과 |
| --- | --- | --- |
| RED 체크리스트 | `:app:testDebugUnitTest --tests '*HtmlParityChecklistTest*'` | 3개 중 2개 실패(행 없음) — `red-checklist.log` |
| RED 여정 | 기존 코드로 `HtmlParityTest#allPrototypeActionsHaveWorkingRoutes` | 전체 보기 "two columns of words expected:<2> but was:<3>" — `red-parity-api37.log` |
| RED 화면별 | 수정 파일만 되돌려 실행 | 결과: "Close results" 없음(`red-summary-api37.log`), My words: "the stage tag is to the right of the word"(`red-records-api37.log`) |
| RED 접근성 | `photoViewerHidesTheScreenUnderneath` | "TalkBack can reach 'I know it' under the photo" — `red-modal-api37.log` |
| RED 사진 | `nextPhotoIsShownInTheFirstFrame`(사진이 어느 카드의 것인지 태그를 먼저 붙인 뒤) | "sign 2 shows its own photo in the frame it arrives" 실패 — `red-photo-cache-api37.log`. 태그 없이 쓴 첫 판은 이전 사진을 구별하지 못해 통과했으므로 고쳐 다시 실행했다 |
| RED 재생기 | API 37 전체 실행, 이어서 `AudioDecodeTest#backgroundStopReleasesThePlayer` | `repeatPhotoVoiceCyclesReleaseResources` "one player for every Listen expected:<1> but was:<7>", 단독 테스트는 해제를 기다리다 시간 초과 — `red-player-release-api37.log` |
| RED 메인 스레드 | `firstEntryAndSwipesKeepDiskOffTheMainThread` 첫 실행 | 테스트 자신의 빈 DB 준비(FreshDatabaseModule)만 걸렸다. 앱 코드 위반은 없어 판정을 "가장 안쪽 프로젝트 프레임" 기준으로 고쳤다 — `red-strictmode-api37.log` |
| GREEN | 아래 | |

**최종 GREEN.** `android/`에서 실행했다. 에뮬레이터는 한 번에 하나씩 띄웠다.

```text
./gradlew :domain:check :data:check :app:check :app:assembleDebug → BUILD SUCCESSFUL (green-check.log)
node --test android/tools/learning-golden.test.cjs → 22/22
ANDROID_SERIAL=… :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest
  API 37 → data 32/32, app 66/66 (green-api37.log), 이후 추가한 controlsHaveFortyEightDpTouchTargets 단독 1/1 (touch-api37.log)
  API 26(콜드 부팅 직후) → data 32/32, app 66 통과 + 1 건너뜀(StrictMode 테스트, API 28 미만) (green-api26.log)
.	oolserify-process-death.ps1 → API 37 3/3, API 26 3/3
```

| 결과 | 테스트 수 · 실패 |
| --- | --- |
| JVM 합계 | 263 · 0 (domain 110 / data 31 / app 122) |
| data instrumented | API 26 32 · 0, API 37 32 · 0 (`backgroundStopReleasesThePlayer` 추가) |
| app instrumented | API 26 67 · 0 (1 건너뜀), API 37 66 · 0 + 1 · 0 |
| process death | API 26 3/3, API 37 3/3 |

debug APK SHA-256 `162a1ff4af40f2f4e53c22bd71a425d816fcc8d78f202b9987c7ba21159c4c81`(커밋 전 작업 트리 빌드).

`controlsHaveFortyEightDpTouchTargets`는 RED가 없었다. 첫 실행에서 화면 밖으로 스크롤된 Quiz 타일(0×0)만 걸려 화면에 보이는 요소만 검사하게 고쳤고, 보이는 모든 요소는 이미 48dp 이상이었다(Compose가 40dp 칩의 터치 영역을 48dp로 넓힘).

`verify-process-death.ps1`은 API 37에서 앱이 뜨는 중 uiautomator가 "null root node"를 내 두 번 중단됐다. 덤프 실패를 빈 화면으로 보고 다시 찾게 고친 뒤 양쪽 모두 통과했다. P14에서 남긴 LaunchTest 콜드 부팅 문제는 이번 API 26 콜드 부팅 전체 실행에서 재발하지 않았다(한 번의 관찰).

## 기기·버전

`SignSwipe_API26`(Android 8.0.0), `SignSwipe_API37`(Android 17). Gradle 9.5.0, AGP 9.3.2, Kotlin 2.2.10, Compose BOM 2026.02.01, Media3 1.9.2, JDK 17. 새 의존은 없다.

## 결정·계획과의 차이

1. **색 계열은 그대로**: HTML은 검정 버튼·초록 강조지만, 사용자가 `77847f5`에서 파란 계열로 바꾸기로 했다. 이번 Phase는 구성·문구·배치·동작을 HTML에 맞추고 색은 유지했다(체크리스트 5절).
2. **체크리스트 생성 방식**: 계획은 "5절로 자동 생성"이다. 표는 손으로 쓰되, JVM 테스트가 5절의 HTML 소유 ID 전체와 src/app.js의 동작 전체가 행으로 있는지, 증거 메서드가 있는지, 모두 Passed인지를 검사해 빈 표·누락·가짜 증거를 막는다.
3. **오류 전용 동작 5개**(`read-retry`, `retry`, `cancel-error`, `image-retry`, `skip`)는 여정에 넣지 않고 오류를 주입하는 기존 테스트를 증거로 했다. 사진 오류(`image-retry`, `skip`)의 증거는 JVM ViewModel 테스트뿐이다. 설치본의 사진을 실제로 깨뜨려 보는 기기 시험은 P18 인수 매트릭스로 넘긴다.
4. **`meaning` 처리기 제외**: 프로토타입에 처리기만 남아 있고 그 동작을 가진 버튼이 없다. JVM 테스트가 버튼이 없음을 확인한다.
5. **사진 확대 중 재생성**: HTML에는 없는 상황이다. Android는 같은 배율로 다시 연다(GST-12).
6. **좁은 화면 규칙을 크기 토큰에**: `SignSwipeSizes`의 여백·간격·칩 여백·요일 점·정답 단어 크기가 화면 폭 350dp 미만에서 HTML 값으로 바뀐다. 다른 곳은 고치지 않았다.
7. **프레임 목표 미판정**: 에뮬레이터 프레임 시간은 같은 빌드에서도 크게 흔들려(jank 24~44%) 사진 캐시 전후 차이를 가르지 못했다. 캐시는 프레임 수치가 아니라 "앞으로 온 카드가 제 사진을 바로 보임"으로 판정했다. 실기기 측정은 P18이다.

## 잔여 이슈·다음 Phase 인계

| 항목 | 소유·조건 |
| --- | --- |
| 실기기 프레임·콜드 스타트·메모리 측정, 배포(R8) 빌드 기준 | P18(인수 매트릭스), P19(배포 후보) |
| 설치본 사진 손상 시 Try again/Skip의 기기 시험 | P18 |
| TalkBack 실제 낭독 순서·en-XA/ar-XB·RTL | P18(LOC-16/19, UI-09) |
| 일본어 UI·해설 | P16, P17 |
| LaunchTest 콜드 부팅 직후 간헐 실패 관찰(P14 인계) | 이번 콜드 부팅 실행에서는 재발 없음. P18 매트릭스에서 계속 관찰 |
