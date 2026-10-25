# Phase 9 — 기록·필터·상세·출처

기준일: 2026-10-25. 범위는 [구현 계획](../../../docs/superpowers/plans/2026-10-20-android-implementation-plan.md)의 **Phase 9만**이다.

- 기준은 SRS QUIZ-11·AC-10과 HTML 프로토타입 `src/app.js`(`records`, `detail`, `levelChip`, `levelDots`, `dueText`)와 `assets/photo-credits.json`이다.
- 듣기(Listen)는 P11의 공통 재생 제어기에 연결할 자리만 둔다. 지금은 음원이 없어 "Audio unavailable"을 표시한다.

## 구현 결과

| 영역 | 내용 |
| --- | --- |
| `D/model/CatalogResult.kt`, `ASSET/catalog/cards.json`, `R/catalog/BundledCatalogAdapter.kt` | `Catalog.scenes: Map<AssetId, SceneSource(fictional, modification)>`. 20개 장면의 값은 `assets/photo-credits.json`에서 그대로 옮겼다. 출처 정보가 빠진 장면은 빈 출처가 아니라 카탈로그 손상(MALFORMED/INVALID)이다 |
| `A/ui/catalog/RecordsViewModel.kt`, `RecordsScreen.kt` | SC-06 My words. 필터 All·To review(1~2단계)·Known(3~5단계)과 개수, 최근 선택 순(같은 시각은 ID 순), 단계 칩·한국어·단계 점·"카테고리 · 남은 시간"(Due now / In n h / In n days). 뜻은 보이지 않는다. 비어 있을 때 Start learning, 필터만 비었을 때 Show all. 필터와 스크롤 위치는 Activity 범위 ViewModel에 있어 상세에서 돌아와도 유지된다 |
| `A/ui/catalog/DetailViewModel.kt`, `DetailScreen.kt` | SC-07. 사진(탭·Expand로 SC-09), 지역·한국어·뜻·맥락, 기억 단계(이름·n of 5·점), 정답·오답 수, 최근 학습·다음 복습(기기 시간대), 도래했으면 Ready to revisit, About this scene(AI 가상 가게·영감을 준 지역·변환 내역·실제 업체 아님). 읽기 전용이며 기록이 없는 카드는 상세가 없다 |
| `A/ui/format/DateTimeFormatter.kt` | `format(epochMs, locale, zone)` = "25 Oct 2026, 14:20"(HTML en-GB 형식) |
| `A/ui/components/{BottomTabs,Level}.kt` | 하단 탭 Learn·My words·Settings(아이콘+이름)를 홈과 My words가 함께 쓴다. 단계 칩·단계 점 공용 컴포넌트 |
| `A/ui/navigation` | `Route.Records`, `Route.Detail(cardId)`, `openTab`, `backFromDetail`. My words에서 Back은 홈, 상세에서 Back은 My words |

## 요구 ID와 테스트

| 요구 | 테스트 | 실행 위치 |
| --- | --- | --- |
| QUIZ-11 | RecordsViewModelTest › `recordsSortByLatestChoice`(같은 시각 ID 순), `dueLabelsCountHoursThenDays` | JVM |
| AC-10 | `filtersDoNotMutateRecords`(필터 전환 뒤 snapshot·commit 수 그대로); RecordDetailTest › `filterDetailAndBackWithoutWriting`(실제 Room 저장값 전후 동일) | JVM, API 26/37 |
| 빈 상태 | `emptyListsSayWhy`; RecordDetailTest › `emptyCollectionLeadsToLearning` | JVM, API 26/37 |
| 상세 왕복 | `detailBackRestoresFilterAndScroll`; RecordDetailTest(To review 필터가 돌아온 뒤에도 선택됨, 사진 확대 열고 닫기) | JVM, API 26/37 |
| 출처 | `sourceExplainsFictionalScene`; BundledCatalogAdapterTest › `everySceneSaysItIsAFictionalGeneratedScene`(photo-credits.json과 20개 일치, 빠지면 MALFORMED) | JVM |
| 시간대 | `datesUseTheDeviceZone`(같은 시각이 서울 14:20, UTC 05:20) | JVM |

## TDD 증거

로그는 git에서 제외되는 저장소 루트 `artifacts/phase-9/`에 있다.

| 단계 | 명령 | 결과 |
| --- | --- | --- |
| RED JVM | `.\gradlew.bat :domain:test :data:testDebugUnitTest :app:testDebugUnitTest --continue` | 어댑터는 장면 출처를 읽지 않고, Records/Detail ViewModel은 빈 상태, 날짜 형식은 빈 문자열인 상태. data 21개 중 1개, app 69개 중 7개 실패. 예: `expected:<20> but was:<0>`, `expected:<[g01, g11, g03, g15]> but was:<[]>` — `red-jvm-messages.txt` |
| GREEN | 위 구현 | 아래 최종 결과 |

**최종 GREEN.** `android/`에서 실행했다. 에뮬레이터는 한 번에 하나씩 띄웠다.

```text
.\gradlew.bat :domain:check :data:check :app:check :app:assembleDebug → BUILD SUCCESSFUL (green-check.log)
ANDROID_SERIAL=emulator-5556 … :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest → data 18/18, app 43/43 (green-api37.log)
ANDROID_SERIAL=emulator-5554 … 같은 명령 → data 18/18, app 43/43, exit 0 (green-api26.log)
```

| 결과 | 테스트 수 · 실패 |
| --- | --- |
| JVM 합계 | 164 · 0 (domain 74 / data 21 / app 69) |
| data instrumented | API 26 18 · 0, API 37 18 · 0 |
| app instrumented | API 26 43 · 0, API 37 43 · 0 (RecordDetail 2 추가) |

## 기기·버전

`SignSwipe_API26`(Android 8.0.0, emulator-5554), `SignSwipe_API37`(Android 17, emulator-5556), 헤드리스. 새 의존은 없다.

## 결정·계획과의 차이

1. **출처 데이터 위치**: 계획은 "AI 가상 장면과 지역 참고·변환 내역 표시"만 정했다. 문구를 코드에 고정하지 않고 카탈로그 장면 항목에 `fictional`·`modification`을 넣어 HTML의 photo-credits.json과 같은 값을 쓰게 했다. 지역은 언어 팩의 지역 이름이다.
2. **하단 탭**: HTML처럼 Learn·My words·Settings 세 탭을 이번에 넣었다(탭 이름 "My signs"→"My words"). 확정 디자인 홈 자체는 P10B다.
3. **기기 시간대**: 기기 설정 시간대(`ZoneId.systemDefault()`)와 언어(`Locale.getDefault()`)를 쓰고, 테스트는 서울·UTC를 주입해 확인했다.

## 잔여 이슈·다음 Phase 인계

| 항목 | 소유·조건 |
| --- | --- |
| 상세의 Listen 재생 | P11 |
| 기록 읽기 실패 시 Try again·Reset | P10 |
| 날짜·숫자 현지화(일본어) | P16 |
