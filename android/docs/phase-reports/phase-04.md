# Phase 4 — 첫 안내·홈·세션 진입

기준일: 2026-10-21. 범위는 [구현 계획](../../../docs/superpowers/plans/2026-10-20-android-implementation-plan.md)의 **Phase 4만**이다. 화면 기준은 사용자가 확정한 Warm 디자인을 적용한 HTML 프로토타입(commit `98b5114`, `src/styles.css`·`src/app.js`)이다. Phase 5 이후 화면(덱·분류·정답·전체 보기·기록·설정 본문)은 만들지 않았다. 브랜치는 `codex/android-phase-1`을 이어서 사용했다.

## 디자인 기준 변경 (회귀 아님)

Phase 1의 시각 기준(paper `#faf8f2`, green `#244f40`, serif 제목, "A street. A sign. A little Korean.")은 이전 HTML을 따른 것이다. HTML이 Warm 디자인으로 바뀌었으므로 기준을 함께 바꿨다.

| 항목 | Phase 1 | Phase 4 (HTML 98b5114) |
| --- | --- | --- |
| 색 토큰 | paper/green/ink/muted 4개 | `:root` 전체: bg #fbf7f0, surface #ffffff, ink #23201b, text2 #4a453e, muted #625c53, line #e8e1d6, line-soft, border, back, known #1f6b55(+soft/ink), review #c9471f, review-ink #a63a17(+soft) |
| 모양·크기 | 버튼 15dp 모서리 | 카드 22dp + 부드러운 그림자, 68dp 둥근 동작 버튼과 아래 라벨, pill 버튼·칩, 8dp 태그 |
| 글꼴 | serif 제목 | 전부 sans (제목 28sp ExtraBold) |
| 첫 안내 | 회전된 사진 액자·비활성 "Let’s explore" | "Read the sign. Swipe your answer.", Example 사진 카드, Don’t know(주황)·I know it(초록) 안내, 전체 폭 Start / 재보기 Done |
| `LaunchTest` 기대값 | 배경 RGB 250/248/242, 이전 문구 | 배경 RGB 251/247/240, 새 문구·예시 사진 설명 |

색·모양·크기·글꼴은 모두 `ui/theme/Theme.kt`(`SignSwipeColors`, `SignSwipeShapes`, `SignSwipeSizes`, Typography)와 `SignIcons.kt`(HTML과 같은 SVG path)에 두었고 화면 코드에는 색 값이 없다. `themes.xml`의 창 배경·강조색도 Warm 값으로 맞췄다. Phase 1의 `IntroScreen.kt`는 `OnboardingScreen.kt`로 대체되어 삭제했다.

## 구현 결과

| 영역 | 내용 |
| --- | --- |
| `Route`, `AppCoordinator` | Loading/Onboarding(replay)/Home/Learning(sessionId)/Settings. 앱 시작 시 저장된 학습·선호를 읽고 ResumePolicy로 경로 결정: 읽기 오류 → 학습이 막힌 홈, 미확인 답 → 그 세션, 안내 미완료 → 안내, 그 외 → 홈. 경로에는 ID만 담음 |
| SC-01 `OnboardingScreen/ViewModel` | 최초 Start는 안내 완료가 **저장된 뒤에만** 홈으로 이동, 저장 실패 시 안내와 오류(Retry/Cancel) 유지. 설정의 How swiping works 재보기는 Done으로 설정에 돌아가며 아무것도 저장하지 않음. 예시 카드 높이는 화면에 맞게 200~420dp |
| SC-02 `HomeScreen/ViewModel` | 전체 진행 막대와 "N learned · N to review · N new", Continue 배너("Food & cafés · 0 of 10 completed"), "Pick a place to explore", 좌우로 넘기는 카테고리 사진 카드(snap, "1 of 3", 학습 meter, "x of y learned · z ready"), 점 버튼, Review(개수)·Start 둥근 버튼, Browse all signs, Learn/My signs 탭, 설정 아이콘. 사진 높이는 HTML 모바일 규칙 `clamp(170, 30% 화면 높이, 280)` |
| 세션 시작 | Start는 보이는 카테고리로 `LearningCoordinator.startSession` → **저장 성공 후에만** SC-04. 후보 0개면 "No signs are ready…" 안내(EM-01)·세션 없음. 저장 실패면 홈 유지·오류·Retry는 같은 envelope 재전송(ER-04). 시작 중 중복 입력 차단 |
| DG-02 | ACTIVE 세션이 있으면 Continue session / Start new session / Cancel. Cancel·Continue는 아무것도 쓰지 않음, Start new session은 `replaceActive=true`로 새 세션을 저장하고 기존 기록 유지 |
| Continue | 저장된 세션을 그대로 엶(재선정·새 commit 없음) |
| 읽기 오류 | 홈에 "We couldn’t open your progress." + Try again(다시 읽기). 진행 수는 —, Start 비활성 |
| SC-04 진입 `LearningScreen/ViewModel` | 저장된 세션의 현재 사진(미확인 답이 있으면 그 사진), 제목, "1 / 10", 진행 막대, 질문, 지역 태그, 닫기 → 홈(세션 유지). **분류 버튼·덱·정답은 없음** (Phase 5/6) |
| SC-08 진입 `SettingsScreen` | How swiping works 한 줄만 (재보기 연결). 음성·초기화·저장 안내·언어는 P10/P12/P16 |
| 공통 컨트롤 `ui/components/Controls.kt` | RoundAction, PillButton, TextAction, AppBar, IconAction, ProgressBar, Meter, ErrorNotice, InfoNotice, SceneImage(assets 사진을 IO에서 절반 크기로 디코딩) |
| 문자열 | 모든 문구를 `strings.xml`로. 위치 인자 사용, "Review N signs"는 plurals |
| Hilt | `AppCoordinator` Singleton, DB를 별도 `DatabaseModule`로 분리. VM은 `@HiltViewModel` + `hiltViewModel()` |

## 요구 ID와 테스트

| 요구 | 테스트 | 실행 위치 |
| --- | --- | --- |
| UI-01, SC-01 | OnboardingViewModelTest › `firstLaunchRequiresOnboardingSave`(실패 시 안내 유지·성공 시 홈·음성 불변), `replayDoneReturnsToSettingsWithoutWriting`, `cancelHidesTheErrorWithoutSaving`; StartSessionTest › `firstLaunchRequiresOnboardingSave`(실제 Room 선호 저장 확인) | JVM, API 26/37 |
| FR-02, SC-02 10/7/3 | HomeViewModelTest › `homeShowsCountsTenSevenThree`(총수·ready·learned, 기록 섞인 경우 포함); StartSessionTest › `homeShowsCountsTenSevenThree`("0 of 10 learned · 10 ready", 7, 3, "3 of 3") | JVM, API 26/37 |
| 세션 시작 → SC-04 | HomeViewModelTest › `startOpensTheSavedSession`; StartSessionTest › `startOpensTheSavedFirstPhoto`(화면 `scene-g01`·"1 / 10" + DB 세션 확인) | JVM, API 26/37 |
| FR-13 Continue 고정 순서 | HomeViewModelTest › `continueKeepsFixedOrder`(3일 뒤에도 같은 세션, 쓰기 0); StartSessionTest › `continueKeepsFixedOrder` | JVM, API 26/37 |
| DG-02, UND-09 | HomeViewModelTest › `replaceCancelPreservesSession`; StartSessionTest › `replaceCancelPreservesSession`(Cancel·Continue 불변, Start new session은 revision+1·기록 유지·`scene-g11`) | JVM, API 26/37 |
| ER-04 | HomeViewModelTest › `startFailureKeepsHomeAndRetriesTheSameCommand` | JVM |
| EM-01 | HomeViewModelTest › `categoryWithoutReadySignsShowsNoticeAndNoSession` | JVM |
| 읽기 오류 시 학습 차단 | HomeViewModelTest › `readFailureBlocksLearning`; AppCoordinatorTest › `readFailureLandsOnRestrictedHomeAndRetryClearsIt` | JVM |
| PRD 4.2/8.1 재개 경로 | AppCoordinatorTest › `firstInstallOpensOnboardingThenHome`, `unconfirmedAnswerReopensItsSession` | JVM |
| 디자인 기준 | LaunchTest › `launchShowsPrototypeThemeAndFirstScene`(Warm 배경 RGB, 새 문구, 실제 사진 픽셀) | API 26/37 |

## TDD 증거

로그는 git에서 제외되는 저장소 루트 `artifacts/phase-4/`에 있다. 화면·테마는 먼저 구현하고, 동작은 계약 stub(VM의 상태 고정·메서드 무동작, `AppCoordinator.resolve()` 무동작)으로 두고 실행했다.

| 단계 | 명령 | 결과 |
| --- | --- | --- |
| RED JVM | `.\gradlew.bat :app:testDebugUnitTest --tests "...HomeViewModelTest" --tests "...OnboardingViewModelTest" --tests "...AppCoordinatorTest"` | 13개 중 12개 실패 — `red-jvm.log`, `red-jvm-messages.txt`. 예: `expected:<Onboarding(replay=false)> but was:<Loading>`, `expected:<places> but was:<null>`, `expected:<Settings> but was:<Onboarding(replay=true)>`. 통과 1개(`cancelHidesTheErrorWithoutSaving`)는 "저장하지 않음"만 보므로 무동작 stub에서도 성립 |
| RED 기기 | `.\gradlew.bat :app:connectedDebugAndroidTest --continue` | API 26·37 각 10개 중 6개 실패: LaunchTest와 StartSessionTest 5개 모두 첫 화면 대기에서 `ComposeTimeoutException`(경로가 Loading에 머묾). 나머지 4개는 Phase 1/3 테스트 — `red-device.log` |
| GREEN 1차 | 구현 후 같은 기기 실행 | 9/10. `replaceCancelPreservesSession`이 DG-02 대기에서 실패. 기기 화면 캡처로 확인한 원인은 **테스트**: Continue 배너가 있으면 둥근 Start가 스크롤 아래(HTML과 같은 배치)인데 화면 밖 좌표를 눌렀다. `performScrollTo()`를 추가해 해결. 앱 동작 변경 없음 |
| GREEN | 아래 최종 명령 | 전부 통과 |

**최종 GREEN.** `android/`에서:

```text
.\gradlew.bat :domain:check :data:check :app:check :app:assembleDebug        → BUILD SUCCESSFUL, exit 0 (green-check.log)
.\gradlew.bat :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest → BUILD SUCCESSFUL, exit 0 (green-device.log)
node --test tests/*.test.cjs                      → 43/43 (저장소 루트)
node --test android/tools/learning-golden.test.cjs → 19/19
```

| 결과 | 테스트 수 · 실패 |
| --- | --- |
| domain JVM | 44 · 0 |
| data JVM | 17 · 0 |
| app JVM | 24 · 0 (DependencyRule 6, HomeViewModel 7, Onboarding 3, AppCoordinator 3, LearningCoordinator 5) |
| data instrumented | API 26 16 · 0, API 37 16 · 0 |
| app instrumented | API 26 10 · 0, API 37 10 · 0 (Launch 2, SystemBar 1, ClockReplacement 1, StorageWiring 1, StartSession 5) |

- 아키텍처 검사 통과: UI·ViewModel은 data를 import하지 않고 domain 포트만 사용한다.
- Lint 오류 0. data 경고 0. app 경고 27 = 고정 의존의 새 버전 알림 20(AGP/Gradle 3 포함) + backup 규칙·앱 아이콘 2(Phase 1부터) + `PluralsCandidate` 5. 뒤의 5개는 "learned / known / completed"처럼 영어에서 수에 따라 형태가 바뀌지 않고 숫자가 여러 개인 문구다. 실제로 틀린 "Review 1 signs"는 plurals로 고쳤다. 일본어 리소스를 추가하는 P16에서 다시 판단한다. 경고를 끄거나 숨기지 않았다.
- `index.html` SHA-256은 사용자 커밋 `98b5114`의 새 빌드 값이며 이번 Phase에서 HTML·웹 코드를 바꾸지 않았다.

## 실제 APK 확인

debug APK를 두 에뮬레이터에 설치하고(`pm clear` 뒤 첫 설치 상태) adb 입력으로 직접 조작했다. 순서: 첫 안내 → Start → 홈(0/0/20, 10/7/3) → Food & cafés Start → 저장된 첫 사진 g01 "1 / 10" → 닫기 → Continue 배너 → Shops & daily life Start → DG-02 → Cancel → 앱 강제 종료 후 재실행 → 홈에 같은 Continue 배너. 두 기기 모두 같은 결과였다. 원본 캡처는 `artifacts/phase-4/api26|api37/`에 있다.

| API 26 첫 안내 | API 26 홈 | API 37 첫 안내 |
| --- | --- | --- |
| ![](images/phase-04-api26-onboarding.png) | ![](images/phase-04-api26-home.png) | ![](images/phase-04-api37-onboarding.png) |

| API 37 Continue 배너 | API 37 저장된 첫 사진 | API 37 DG-02 |
| --- | --- | --- |
| ![](images/phase-04-api37-home-continue.png) | ![](images/phase-04-api37-learning-entry.png) | ![](images/phase-04-api37-replace-dialog.png) |

수동 확인 중 HTML과 다른 배치 3가지를 찾아 고쳤다: 예시 카드가 고정 높이라 안내 문구가 잘림(→ 화면 맞춤 높이), 카테고리 사진이 고정 240dp(→ HTML 모바일 `clamp`), 카드 그림자가 pager 경계에서 잘림(→ HTML처럼 carousel 좌우 20dp 여유).

## 기기·버전

| 항목 | 값 |
| --- | --- |
| 기기 | Phase 1과 같은 AVD `SignSwipe_API26`(Android 8.0.0, emulator-5554), `SignSwipe_API37`(Android 17, emulator-5556), 1080×1920, 헤드리스 실행. locale en-US |
| 추가 의존 | `androidx.lifecycle:lifecycle-viewmodel-compose` 2.9.4, `androidx.hilt:hilt-lifecycle-viewmodel-compose` 1.3.0, `kotlinx-coroutines-test` 1.10.2(JVM 테스트 전용) |
| 그 외 | Phase 1~3 표와 동일 |

## 결정·계획과의 차이

1. **계획의 P4 예시 assertion `"10 ready · 10 signs"`는 이전 디자인 문구**다. 새 HTML 문구 "0 of 10 learned · 10 ready"를 검증했다.
2. **다른 Phase 소유 동작은 보이되 비활성**: Review(P8), Browse all signs·Browse this category(P8), My signs 탭(P9). Settings는 How swiping works만 연결했다(P10/P12/P16이 나머지). 읽기 오류의 Reset progress·DG-04는 P10이다.
3. **SC-04는 진입 화면만**: 저장된 현재 사진·순번·진행. 분류 버튼·덱·정답·Undo는 P5~7이 같은 `LearningScreen/ViewModel`을 확장한다.
4. **시스템 Back은 아직 OS 기본 동작**: 학습·설정에서 Back을 누르면 앱이 종료된다. Back 정책은 P13 소유다. 화면 안의 닫기·뒤로 버튼은 동작한다.
5. **모든 Hilt 기기 테스트는 빈 Room 파일로 시작**(`FreshDatabaseModule`, `@TestInstallIn`). 설치된 앱의 기록과 무관하게 결과를 재현하기 위해서다. 실제 store·adapter 바인딩은 그대로이며 DB 파일 이름만 다르다.
6. **사진 로딩**: `SceneImage`가 `scenes/<id>.jpg`를 IO 스레드에서 절반 크기로 디코딩한다. data의 cards.json 경로 규칙과 같고 data 테스트가 그 경로를 검증한다. 캐시·다음 2장 제한은 P5/P15.
7. **카테고리·지역 이름**은 기기 기본 locale로 언어 팩을 요청하고 지금은 영어 팩으로 대체된다. 앱 언어 설정은 P16.
8. **계획 목록 외 파일**: `ui/theme/SignIcons.kt`, `ui/components/Controls.kt`, `ui/navigation/AppScreen.kt`, `ui/learning/*`, `ui/settings/SettingsScreen.kt`, `AT/onboarding/OnboardingViewModelTest.kt`, `AT/navigation/AppCoordinatorTest.kt`, `AT/home/MainDispatcherRule.kt`, `F/FakePreferencesStore.kt`, `AI/bootstrap/FreshDatabaseModule.kt`. `FixtureCatalog`에 영어 카테고리 이름을 추가했다.

## 잔여 이슈·다음 Phase 인계

| 항목 | 소유·조건 |
| --- | --- |
| 덱·분류·정답 팝업·결과 | P5 (`LearningScreen/ViewModel` 확장) |
| HTML과의 세부 시각 차이: 글꼴은 Inter가 아닌 기기 sans, API 26은 그림자 색 미지원, 731dp 높이에서 Continue 배너가 있으면 둥근 버튼이 스크롤 아래(HTML 844px 목업과 다름) | P15 전체 시각 동등성 checklist |
| Review·Browse·My signs·Settings 본문 | P8/P9/P10/P12/P16 |
| 시스템 Back, 재생성·process death 복원 | P13 |
| ready 수의 정확한 경계 갱신(onResume·타이머) | P8. 지금은 저장 상태가 바뀌거나 화면을 다시 그릴 때 계산 |
