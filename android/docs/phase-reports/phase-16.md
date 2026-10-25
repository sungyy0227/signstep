# Phase 16 — 영어·일본어 앱 언어 (진행 중)

기준일: 2026-10-26. 범위는 [구현 계획](../../../docs/superpowers/plans/2026-10-20-android-implementation-plan.md)의 **Phase 16만**이다. **이 Phase는 아직 완료가 아니다.** 사용량 한도 때문에 이번 작업은 아래 "완료한 것"까지에서 멈추고, 남은 일은 마지막 표에 넘긴다.

- 기준은 SRS FR-24·AC-20/21, 설계서 8.2(언어 선택)·8.3(UI와 해설 분리), LOC-01~08·UND-08·AUD-13이다.
- 앱 언어는 플랫폼(앱별 언어)만이 보관한다. 학습 DB와 선호 테이블에 언어를 저장하지 않는다.

## 완료한 것

| 영역 | 내용 |
| --- | --- |
| `A/platform/locale/LanguageSelectionPolicy.kt` | `LanguageChoice`(System / Explicit), `AppLanguageState(choice, shown)`. 앱 선택 → 기기 목록 순으로 첫 지원 언어, 없으면 en. `en-GB`→en, `ja-JP`→ja. 앱 목록이 비면 System default, 지원하지 않는 태그도 System으로 읽는다 |
| `A/platform/locale/AppLanguagePort.kt` | `state: StateFlow<AppLanguageState>`, `current()`, `choose(choice): LanguageApplyResult`(Applied / Unchanged), `refresh()`. `learnerLocales()`는 해설·지역·퀴즈 언어를 지금 한 번, 바뀔 때마다 다시 낸다 |
| `A/platform/locale/AppCompatLanguageAdapter.kt` | `AppCompatDelegate.setApplicationLocales/getApplicationLocales`, 기기 목록은 `LocaleManagerCompat.getSystemLocales`. Activity를 들고 있지 않다. Hilt 싱글턴 |
| 매니페스트·`res/xml/locales_config.xml` | `android:localeConfig`(en, ja 수동 명시), Android 13 미만은 `AppLocalesMetadataHolderService`의 `autoStoreLocales=true`. `MainActivity`가 생성될 때마다 `refresh()`(앱 안·시스템 설정 어느 쪽에서 바꿔도 다시 읽음) |
| 설정 › Language | System default / English / 日本語(언어 이름은 자기 언어로). 저장 버튼 없이 바로 적용, Reset과 무관 |
| 화면이 언어를 따라감 | 학습·퀴즈·홈·전체 보기·My words·상세의 ViewModel이 `Locale.getDefault()`를 한 번 읽던 것을 `learnerLocales().mapLatest`로 바꿨다. ViewModel은 Activity 재생성에도 살아 있으므로, 이전에는 언어를 바꿔도 뜻·지역이 옛 언어로 남았다. `mapLatest`라 느린 이전 언어 응답은 버려진다. 상세의 날짜도 앱 언어로 쓴다 |
| `RES/values-ja/strings.xml` | 일본어 UI **초안** 237개(문자열·복수형 전부). 직역이 아닌 자연스러운 일본어로 썼지만 **미감수**다. 감수·승인은 P17 |
| 문구 조각 조립 제거(AP-05) | 홈 인사말이 "Good" + "morning!"을 이어 붙이던 것을 문장 하나로 바꾸고 강조 부분을 `<annotation type="accent">`로 표시했다(일본어는 "おはようございます！" 전체 강조). 연속 학습 달력의 "October 2026"도 `calendar_month`(en "%1$s %2$d", ja "%2$d年%1$s")와 화면 locale로 바꿨다 |

## 요구 ID와 테스트

| 요구 | 테스트 | 실행 위치 |
| --- | --- | --- |
| LOC-01/02 | LanguageSelectionPolicyTest › `systemLocaleListSelectsSupportedLanguage`(en-US/en-GB/ja-JP, [fr, ja, en]→ja, 지원 없음→en) | JVM |
| LOC-03 | LanguageSelectionPolicyTest › `explicitJapaneseOverridesEnglishDevice`, `unsupportedAppChoiceFallsBackToTheDevice` | JVM |
| LOC-04 | LanguageSelectionPolicyTest › `systemDefaultClearsTheAppChoice` | JVM |
| FR-24·AP-07 | SettingsViewModelTest › `languageChoiceGoesToThePlatformOnly`(학습 DB·선호 쓰기 0), `resetKeepsTheLanguage` | JVM |
| LOC-07 | LearningViewModelTest › `languageChangeKeepsTheAnswerAndRereadsItsMeaning`, `slowJapaneseResponseCannotReplaceEnglish`; LocaleRecreationTest › `localeChangeKeepsInFlightCommandAndPending`(정답 화면에서 ja→System 두 번 재생성, 같은 카드, 쓰기 0, 확인 1회) | JVM, API 26 |
| LOC-08 | LocaleRecreationTest › `settingsChoiceSurvivesAndRecordsFilterStays`(My words Known 필터가 재생성 뒤에도 유지, 설정에서 English 선택) | API 26 |
| UND-08 | LearningViewModelTest › `undoDoesNotResetLocaleOrVoice` | JVM |
| UI 키·인자 | JapaneseResourcesTest › `everyStringHasAJapaneseDraftWithTheSameArguments`(모든 키 존재, `%n$x` 인자 동일), `localeConfigListsTheSupportedLanguages` | JVM |

## TDD 증거

로그는 git에서 제외되는 저장소 루트 `artifacts/phase-16/`에 있다.

| 단계 | 결과 |
| --- | --- |
| RED 정책 | 계약 stub(TODO)으로 4/4 실패 — `red-policy.log`. 컴파일 가능한 stub의 미구현 예외로 본 RED다 |
| RED 설정 | 아무것도 하지 않는 `chooseLanguage`로 2개 assertion 실패 — `red-settings.log` |
| RED 학습 화면 | `languageChangeKeepsTheAnswerAndRereadsItsMeaning` 실패(언어를 바꿔도 영어 뜻 유지) — `red-learning-language.log` |
| RED 없음 | `slowJapaneseResponseCannotReplaceEnglish`·`undoDoesNotResetLocaleOrVoice`는 수정 전에도 통과하는 회귀 방지 테스트다. `JapaneseResourcesTest`는 일본어 파일과 함께 처음 실행해 통과했다. LocaleRecreationTest는 구현 뒤에 써서 RED가 없다. 첫 실행에서 이전 수동 확인이 남긴 일본어 설정 때문에 실패해, 테스트 시작에도 System default로 되돌리게 고쳤다 |
| GREEN | 아래 |

## 실행 결과

`android/`에서 실행했다. 에뮬레이터는 한 번에 하나씩 띄웠다.

| 결과 | 테스트 수 · 실패 |
| --- | --- |
| JVM `:domain:check :data:check :app:check :app:assembleDebug` | 274 · 0 (domain 110 / data 31 / app 133), lint 포함 BUILD SUCCESSFUL |
| data instrumented | API 26 32 · 0, API 37 32 · 0 |
| app instrumented | API 26 69 · 0 (StrictMode 1개는 API 28 미만이라 건너뜀), API 37 69 · 0 |
| LOC-05 수동 확인 | API 37에서 `adb shell cmd locale set-app-locales com.koreansignswipe --locales ja` → 앱이 일본어로 다시 그려지고 설정의 日本語가 선택됨, 설정 화면 유지([화면](images/phase-16-api37-ja-settings-from-os.png)). 되돌린 뒤 `[]` 확인 |
| 일본어 화면 | API 26 홈([화면](images/phase-16-api26-ja-home.png)): 진행 중 세션·오늘 수 유지, 카테고리 이름은 영어 fallback(P17) |

API 26 전체 실행은 연속 학습 달력의 월 표기 수정(`calendar_month`) 직전 빌드로 돌았다. 그 수정은 API 37 전체 실행과 JVM 검사에 포함됐다.

## 결정·계획과의 차이

1. **해설 조회 키**: 계획은 cardId+locale+revision 키·generation이다. 이번에는 ViewModel 단위 `mapLatest`로 이전 언어 응답을 버린다. 결과(늦은 일본어 응답이 영어를 덮지 못함)는 같고 테스트로 확인했다.
2. **카테고리·지역 이름**: 일본어 팩(`explanations/ja.json`)은 P17 소유라, 일본어 UI에서도 카테고리·지역·뜻은 영어 전체 항목 fallback으로 보인다.
3. **퀴즈 진행 중 언어 변경**: 퀴즈 문항 목록은 시작할 때의 언어로 남는다(새 퀴즈부터 새 언어). 진행·답은 유지된다. 문항 문장 일본어는 P17이다.

## 남은 일 (다음 작업에서 이어서)

| 항목 | 내용 |
| --- | --- |
| API 32·33 재생성 검증(LOC-06) | 계획은 API 26/32/33/target이다. 이번에는 API 26·37만 했다. 32/33 시험 장치(`pixelApi32/33`)의 이미지 내려받기·실행이 남았다 |
| OS 설정에서의 변경(LOC-05) | API 37 수동 확인은 했다. 자동 계측 테스트로 남기는 일과 API 33 확인이 남았다 |
| AUD-13 | en↔ja 전환 뒤에도 한국어 음원·선택 음성이 그대로인지 계측 확인 |
| 저장 중·확대·결과 화면에서의 외부 언어 변경 | LOC-07/08의 나머지 상태(저장 대기, 사진 확대, 결과의 Undo) 재생성 검증 |
| 일본어 화면 점검 | 320dp·200%에서 일본어 줄바꿈·잘림(LOC-13·LOC-19 일부) |
| 일본어 감수 | 초안 237개의 독립 감수·승인은 P17 gate |
