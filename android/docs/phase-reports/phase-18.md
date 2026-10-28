# Phase 18 — SRS 전체 인수·접근성

기준일: 2026-10-28. 범위는 [구현 계획](../../../docs/superpowers/plans/2026-10-20-android-implementation-plan.md)의 **Phase 18 자동·기기 부분**이다. 사용자가 2026-10-28 "사람이 해야 할 것은 빼고 18과 19를 진행"하도록 요청해 진입했다. 계획의 선행 조건 중 P17 독립 감수와 17D 실기기 통합은 끝나지 않았고, P18 자체의 gate인 시험자 5명 관찰도 수행하지 않았다. **그래서 Phase 18은 완료가 아니다(사람 gate Blocked).**

- 기준은 SRS AC-01~40, 설계서 LOC-16/19·UI-08/09/11/13, 계획 5절의 FR/SC/NFR/AC 추적표다.
- 결과는 [인수 매트릭스](../acceptance-matrix.md)에 AC별로 적었다: Passed 35, Blocked 5, Failed 0.

## 완료한 것

| 영역 | 내용 |
| --- | --- |
| `AI/acceptance/FullAcceptanceTest.kt` | `fullPrototypeJourneyInEnglishAndJapanese`: 빈 DB에서 버튼만으로 첫 안내 → Food & cafés 10장(왼쪽 5·오른쪽 5) → 결과 → 홈 Review 5 → 앱 언어 日本語 → 같은 기록이 "復習 5" → 文化体験・宿泊 3장(일본어 뜻 "韓服（ハンボク）のレンタル") → 결과 → 単語帳 → System으로 복귀. 저장 기록 13개·REVIEW 7·세션 완료·pending 없음, 언어는 플랫폼에만 있음을 확인 |
| `AI/acceptance/AccessibilityTest.kt` | `questionTalkBackDoesNotLeakAnswers`: 질문 화면에서 접근성 서비스가 읽을 수 있는 모든 텍스트·설명·상태(병합·비병합 트리)에 현재 카드와 뒤 카드 2장의 한국어·영어·일본어 뜻·맥락이 없다. 영어·일본어, KNOWN 다음 카드까지. `largeTextKeepsConfirmationReachable`: 글자 200%·폭 320dp·높이 569dp에서 모름·듣기·다음·알아요·닫기·설정 언어가 영어와 일본어 모두 닿는다. `pseudoLocalesKeepTheAnswerReachable`: 같은 조건에서 en-XA(긴 악센트 문자열)와 ar-XB(RTL)로 같은 흐름이 닿고, RTL에서 닫기 버튼이 오른쪽으로 옮겨진다 |
| `AI/acceptance/OfflineLanguageTest.kt` | `offlineInstallNeedsNoLanguageDownload`: 네트워크가 끊긴 상태에서 설치된 APK에 split이 없고, 일본어 리소스·해설 두 언어·음원 40·사진 20이 있으며, 처음으로 日本語로 바꿔 뜻 "コーヒー"와 일본어 맥락, 커피 음원 재생까지 된다. Android 11 이상은 테스트가 비행기 모드를 켜고, API 26은 호스트가 `adb root` 뒤 `svc wifi/data disable`로 끈다(shell 사용자 권한 한계). 끊기지 않으면 건너뛴다 |
| `LargeTextNarrowScreen` 규칙 | Activity 시작 전에 `wm density`(실제 패널 폭 기준 320dp)와 `font_scale 2.0`을 설정하고 끝나면 되돌린 뒤 3초 기다린다 |
| QA 빌드 | `app/build.gradle.kts`의 debug에 `isPseudoLocalesEnabled = true`. 앱 언어 목록(en/ja)과 release에는 영향 없음 |
| 결함 수정 | `EncryptedMissionAccess`가 생성자에서 SharedPreferences를 열어, Hilt가 홈 첫 그리기에서 만들 때 메인 스레드 디스크 읽기·쓰기가 났다(QLT-07, 17C에서 들어옴). 처음 쓸 때(IO 디스패처 안) 열도록 `lazy`로 바꿨다 |
| 문서 | [인수 매트릭스](../acceptance-matrix.md), [시험자 관찰 기록](../user-observation.md)(미수행·참여자 0명으로 명시) |

## 요구 ID와 테스트

| 요구 | 테스트 | 실행 위치 |
| --- | --- | --- |
| LOC-16·NFR-05 | AccessibilityTest › `questionTalkBackDoesNotLeakAnswers`; 기존 LearningScreenDesignTest › `questionSemanticsNeverContainMeaning` | API 26·33 |
| LOC-19·UI-08·LOC-13 | AccessibilityTest › `largeTextKeepsConfirmationReachable`, `pseudoLocalesKeepTheAnswerReachable` | API 26·33 |
| UI-09 | 위 두 테스트의 이름·클릭 동작 확인, 기존 MissionLayoutTest(live region), StartSessionTest › `heldPreviewIsShownButNotInTheAccessibilityTree` | API 26·33 |
| UI-11·LOC-17·AC-18/23 | OfflineLanguageTest › `offlineInstallNeedsNoLanguageDownload`, API 26 전체 계측을 네트워크 끈 상태로 실행 | API 26·33 |
| UI-13 | 기존 HtmlParityTest(4)·HtmlParityChecklistTest·LearningGoldenReplayTest(웹 행동 fixture ↔ Kotlin) 회귀 | JVM·API 26·33 |
| AC-01~12·FR-24 | FullAcceptanceTest › `fullPrototypeJourneyInEnglishAndJapanese` | API 26·33 |
| QLT-07 | 기존 RepeatedUsageTest › `firstEntryAndSwipesKeepDiskOffTheMainThread`(이번에 결함 발견) | API 33 |

## TDD 증거

로그는 git 제외 저장소 루트 `artifacts/phase-18/`에 있다.

| 단계 | 결과 |
| --- | --- |
| RED 실행 1 | 새 인수 테스트 4개 모두 실패 — `red.log`. 원인은 모두 **테스트 결함**이었다: (1) 스크롤 영역이 없는 첫 안내 "Start"에 `performScrollTo`를 요구(화면에는 보임, 320dp·200% 화면 확인), (2) 화면 밀도를 되돌린 직후 다음 테스트의 Activity 실행이 45초 제한에 걸림 |
| RED 실행 2 | `red-journey.log`: 스크롤 없는 버튼에 스크롤 요구(테스트 결함), API 26에서 shell이 네트워크를 끄지 못함(환경 한계) |
| RED 없음, 회귀 방지 | 위를 고친 뒤 `fullPrototypeJourneyInEnglishAndJapanese`, `questionTalkBackDoesNotLeakAnswers`, `largeTextKeepsConfirmationReachable`, `offlineInstallNeedsNoLanguageDownload`는 제품 수정 없이 통과했다(`api26-acceptance-1.log`, `api33-acceptance.log`). 앱의 답 비노출·큰 글자·오프라인 동작은 이미 P5·P15·P16·P17에서 맞춰져 있었다 |
| `pseudoLocalesKeepTheAnswerReachable` | 처음 실패 2회(`api26-pseudo-debug.log`): en-XA에서 길어진 연속 학습 카드 때문에 카테고리 칩이 세로로 화면 아래(y≈4337px)에 있었는데, Compose `performScrollTo`는 가장 가까운 스크롤 부모(칩 가로 줄)만 움직이고 `performScrollToNode`는 일반 세로 스크롤을 움직이지 않았다. 사람은 세로로 스크롤하면 닿는 위치라 앱 결함이 아니다. 도우미가 바깥 스크롤 안의 칩 줄을 먼저 화면으로 끌어오게 고친 뒤 통과. 제품 RED 없음 |
| RED 제품 결함 | API 33 앱 계측 전체 83개 중 `RepeatedUsageTest.firstEntryAndSwipesKeepDiskOffTheMainThread` 실패(`api33-app-full.log`): `EncryptedMissionAccess.<init>`의 DiskRead/DiskWriteViolation. StrictMode 테스트는 API 28 미만에서 건너뛰어 17C 이후 API 26 회귀만으로는 보이지 않았다 |
| GREEN | `lazy` 수정 뒤 API 33 RepeatedUsageTest 4·0(`green-strictmode-api33.log`), API 26 전체(아래) |

## 실행 결과

`android/`에서 실행했다. 에뮬레이터는 한 번에 하나씩 띄웠다.

| 결과 | 테스트 수 · 실패 |
| --- | --- |
| JVM `:domain:check :data:check :app:check :app:assembleDebug` | 309 · 0 (domain 110 / data 50 / app 149), lint 포함 BUILD SUCCESSFUL — `jvm-check.log` |
| API 26 `SignSwipe_API26` 전체(수정 뒤, 호스트에서 Wi-Fi·데이터 끈 상태) | data 41 · 0, app 83 · 0 (건너뜀 2: StrictMode는 API 28 미만, `osLanguageSettingIsFollowed`는 Android 13 미만) — `api26-full.log` |
| API 26 AccessibilityTest(의사 언어 포함) | 3 · 0 — `api26-pseudo.log` |
| API 33 `pixelApi33` app 전체(수정 전) | 83 중 82 통과, 1 실패(위 결함) — `api33-app-full.log` |
| API 33 RepeatedUsageTest(수정 뒤) | 4 · 0 |
| API 33 acceptance 묶음(최종) | 5 · 0(비행기 모드 실제 사용) — `api33-acceptance-final.log` |

API 37은 이번에 돌리지 않았다. 알려진 Espresso 멈춤([알려진 문제](../known-issues.md)) 때문에 target 확인은 API 33 관리 기기로 했다. P19 전체 회귀에서 API 33 전체를 다시 돌린다.

## 결정·계획과의 차이

1. **사람 gate 없이 진입**: 계획은 P17 감수와 P17B~D 완료 뒤 진입이다. 사용자 요청으로 자동·기기 부분만 먼저 했고, gate는 완화하지 않았다. 매트릭스에서 사람 확인이 필요한 AC는 Blocked다.
2. **390/430dp**: P18에서는 320dp만 자동화했다. 2026-10-28 P19 보정에서 `widerPhoneWidthsKeepTheAnswerReachable`(200%에서 390dp·430dp)을 추가했다([Phase 19 보고서](phase-19.md) 보정 2).
3. **TalkBack**: 실제 음성 탐색은 자동화할 수 없어 semantics 트리 검사로 대신했다. 실제 TalkBack 확인은 실기기 gate에 남는다.
4. **reduced motion·OS Back·오디오 focus**: 이번에 새 테스트를 만들지 않았고 기존 RecreationTest·InterruptionTest·BackPolicyTest 회귀로 확인했다.

## 남은 일

| 항목 | 내용 |
| --- | --- |
| 시험자 5명 관찰 | 미수행, 참여자 0명. [관찰 기록](../user-observation.md)의 절차·양식으로 진행해야 P18이 완료된다 |
| 실제 TalkBack·실기기 | 휴대폰 필요. AC-19/24/33/40 |
| 일본어 독립 감수 | P17 gate. AC-22 |
| API 37 | Espresso 멈춤 우회 미해결 |
