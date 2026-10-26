# Phase 16 — 영어·일본어 앱 언어

기준일: 2026-10-26(1차), 2026-10-27(마무리). 범위는 [구현 계획](../../../docs/superpowers/plans/2026-10-20-android-implementation-plan.md)의 **Phase 16만**이다. 1차 작업은 사용량 한도로 중간에 멈췄고, 마무리 작업에서 남은 검증(API 32·33, OS 설정 변경, AUD-13, 저장 중·확대·결과 화면, 일본어 좁은 화면·큰 글자)을 끝냈다. 일본어 문구 감수는 계획대로 P17 gate다.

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
| 설치 직후 OS 언어 유지(LOC-05) | 설치 뒤 앱을 열기 전에 OS 설정에서 日本語를 고르면, 첫 실행에서 언어가 지워지고 영어로 열렸다. AppCompat 1.7.1의 Android 13+ 1회 동기화(`syncLocalesToFramework`)가 Activity context가 생기기 전에 플랫폼 목록을 빈 것으로 읽고, 자기 저장소의 빈 값을 플랫폼에 써서다. `AppCompatLanguageAdapter.keepOsLanguageOnFirstLaunch`를 `Application.onCreate`에서 불러, 플랫폼에 선택이 있으면 동기화를 끝난 것으로 표시한다(AppCompat 자신이 동기화 뒤에 하는 것과 같은 component 설정). 선택이 없으면 AppCompat의 기존 이전 동작을 그대로 둔다 |
| 일본어 줄바꿈(LOC-13 일부) | 테마의 모든 글자 스타일에 `LineBreak.WordBreak.Phrase`를 넣어 일본어가 문절 사이에서만 줄을 바꾼다("ホーム\|に戻る", "このスワイプを元に戻\|す" 같은 단어 중간 끊김 제거). 영어 등 다른 언어에는 영향이 없고 Android 13 미만은 기존처럼 글자 단위다. 초안 `undo_this_swipe`·`undo_last_swipe`를 "スワイプを取り消す"·"最後のスワイプを取り消す"로 줄였다 |
| 설정 칩 줄넘김 | 목소리·퀴즈 채점 칩 줄을 언어 칩과 같은 `FlowRow`로 바꿨다. 320dp·200%에서 "Kore · Gemini"가 "Kore"로, "確認してから"가 "確認して"로 잘리던 것이 다음 줄로 넘어간다 |
| 문구 조각 조립 제거(AP-05) | 홈 인사말이 "Good" + "morning!"을 이어 붙이던 것을 문장 하나로 바꾸고 강조 부분을 `<annotation type="accent">`로 표시했다(일본어는 "おはようございます！" 전체 강조). 연속 학습 달력의 "October 2026"도 `calendar_month`(en "%1$s %2$d", ja "%2$d年%1$s")와 화면 locale로 바꿨다 |

## 요구 ID와 테스트

| 요구 | 테스트 | 실행 위치 |
| --- | --- | --- |
| LOC-01/02 | LanguageSelectionPolicyTest › `systemLocaleListSelectsSupportedLanguage`(en-US/en-GB/ja-JP, [fr, ja, en]→ja, 지원 없음→en) | JVM |
| LOC-03 | LanguageSelectionPolicyTest › `explicitJapaneseOverridesEnglishDevice`, `unsupportedAppChoiceFallsBackToTheDevice` | JVM |
| LOC-04 | LanguageSelectionPolicyTest › `systemDefaultClearsTheAppChoice` | JVM |
| FR-24·AP-07 | SettingsViewModelTest › `languageChoiceGoesToThePlatformOnly`(학습 DB·선호 쓰기 0), `resetKeepsTheLanguage` | JVM |
| LOC-05 | LocaleRecreationTest › `osLanguageSettingIsFollowed`(설정 화면에서 `cmd locale set-app-locales`로 ja → 일본어로 다시 그려지고 앱 선택이 ja, 인자 없이 다시 실행해 System, 학습 쓰기 0. Android 13 미만은 OS 설정이 없어 건너뜀); 설치 직후 첫 실행 수동 재현([로그](../../../artifacts/phase-16/loc05-first-launch.log)) | API 33·37 |
| LOC-07 | LearningViewModelTest › `languageChangeKeepsTheAnswerAndRereadsItsMeaning`, `slowJapaneseResponseCannotReplaceEnglish`, `languageChangeWhileSavingKeepsOneWrite`(저장 대기 중 언어 변경: 저장은 그대로 1번, 정답은 새 언어로 열림); LocaleRecreationTest › `localeChangeKeepsInFlightCommandAndPending`(정답 화면에서 ja→System 두 번 재생성, 같은 카드, 쓰기 0, 확인 1회), `photoViewerAndSummaryUndoSurviveTheChange`(사진 확대가 열린 채 재생성, Back으로 확대만 닫힘, 결과 화면 재생성 뒤 쓰기 0, "最後のスワイプを取り消す"로 Undo 동작) | JVM, API 26·32·33·37 |
| LOC-08 | LocaleRecreationTest › `settingsChoiceSurvivesAndRecordsFilterStays`(My words Known 필터가 재생성 뒤에도 유지, 설정에서 English 선택) | API 26 |
| AUD-13 | LocaleRecreationTest › `languageChangeKeepsTheVoiceAndTheKoreanClip`(Kore 선택 뒤 ja로 바꿔도 선택·저장값 Kore, "커피を聞く"가 Kore의 g01 한국어 음원을 재생, System으로 되돌려도 Kore) | API 26·32·33·37 |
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
| RED 설치 직후 OS 언어 | 수정 전 APK로 재설치 → OS에서 ja → 첫 실행 → `get-app-locales`가 `[]`(영어로 열림) — `loc05-first-launch.log`. 수정 뒤 같은 절차에서 `[ja]` |
| RED 일본어 화면 | 320dp(밀도 540)·글자 200%의 API 37에서 정답·결과 화면의 단어 중간 줄바꿈, 설정 칩 잘림을 화면으로 확인한 뒤 고쳤다. 자동 테스트는 P18의 320dp·200% 매트릭스가 맡는다 |
| RED 없음(마무리) | `languageChangeWhileSavingKeepsOneWrite`, `photoViewerAndSummaryUndoSurviveTheChange`, `languageChangeKeepsTheVoiceAndTheKoreanClip`, `osLanguageSettingIsFollowed`는 처음부터 통과한 회귀 방지 테스트다 |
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

### 마무리 실행 (2026-10-27)

| 결과 | 테스트 수 · 실패 |
| --- | --- |
| JVM `:domain:check :data:check :app:check :app:assembleDebug` | 275 · 0 (domain 110 / data 31 / app 134), lint 포함 BUILD SUCCESSFUL |
| API 26 `SignSwipe_API26` 전체 | data 32 · 0, app 72 · 0 (건너뜀 2: StrictMode는 API 28 미만, `osLanguageSettingIsFollowed`는 Android 13 미만) |
| API 32 `pixelApi32` LocaleRecreationTest | 5 · 0 (건너뜀 1: `osLanguageSettingIsFollowed`) |
| API 33 `pixelApi33` LocaleRecreationTest | 5 · 0 |
| API 37 `SignSwipe_API37` | 전체 72개 중 71 통과, 실패 1개는 `osLanguageSettingIsFollowed`의 테스트 결함(아래 2번)이라 고친 뒤 LocaleRecreationTest를 다시 돌렸다. 아래 3번의 Espresso 멈춤이 섞여 반복 실행이 안정적이지 않다 |
| 일본어 320dp·200% 수동 점검 | API 37 첫 안내·홈·학습·정답·결과·설정. 수정 뒤 단어 중간 끊김·칩 잘림 없음 |

API 37 관련 기록:

1. **AUD-13의 선택 표시 확인**: Room 변경 알림이 화면에 닿기 전에 확인해 가끔 실패했다. 선택될 때까지 기다리게 고쳤다(앱 결함 아님. `SettingsViewModel`은 `Eagerly`로 상태를 유지한다).
2. **OS 언어 되돌리기**: 처음에는 `--locales ''`로 되돌렸는데, 셸 없이 실행되는 `executeShellCommand`에서는 `''`가 글자 그대로 전달되어 `[und]`가 됐다. 인자 없이 실행해 빈 목록으로 되돌리고, OS가 Activity를 다시 만드는 사이 Compose 트리가 잠깐 없는 것도 기다리게 고쳤다.
3. **사진 확대 재생성 테스트의 멈춤**: API 37에서 `photoViewerAndSummaryUndoSurviveTheChange`가 5번 중 2번 정도 끝나지 않는다. 테스트 안에서 뜬 스택([로그](../../../artifacts/phase-16/photo-hang-stack.txt))을 보면 메인 스레드가 Espresso의 유휴 확인(`Interrogator.loopAndInterrogate` → `TestLooperManager.getMessageQueue`, Android 17의 `MessageQueue.nextDeliQueue`)을 계속 돌고, 테스트 스레드는 `waitForDescription`에서 그 결과를 기다린다. 같은 동작을 실제 앱에서 OS 언어 변경으로 8번 반복하면 확대가 매번 열린 채 유지되고 CPU 0%였다. API 26·32·33에서는 통과했다. Espresso 3.7.0과 API 37 메시지 큐의 조합 문제로 보고 앱은 바꾸지 않았다. P18 전체 매트릭스에서 Espresso 갱신 또는 API 37 전용 우회를 다시 확인한다.

## 결정·계획과의 차이

1. **해설 조회 키**: 계획은 cardId+locale+revision 키·generation이다. 이번에는 ViewModel 단위 `mapLatest`로 이전 언어 응답을 버린다. 결과(늦은 일본어 응답이 영어를 덮지 못함)는 같고 테스트로 확인했다.
2. **카테고리·지역 이름**: 일본어 팩(`explanations/ja.json`)은 P17 소유라, 일본어 UI에서도 카테고리·지역·뜻은 영어 전체 항목 fallback으로 보인다.
3. **퀴즈 진행 중 언어 변경**: 퀴즈 문항 목록은 시작할 때의 언어로 남는다(새 퀴즈부터 새 언어). 진행·답은 유지된다. 문항 문장 일본어는 P17이다.

## 남은 일

| 항목 | 내용 |
| --- | --- |
| 일본어 감수 | 초안 237개(이번에 2개 수정)의 독립 감수·승인은 P17 gate다. 일본어 UI는 그때까지 초안이다 |
| 카테고리·지역·뜻의 일본어 | `explanations/ja.json`은 P17 소유다. 지금은 영어 전체 항목 fallback이다 |
| API 37 Espresso 멈춤 | 위 3번. 앱 결함은 아니지만 API 37 계측 실행이 가끔 끝나지 않는다. P18에서 다룬다 |
| 설치 직후 OS 언어 유지 | 수정은 API 37에서 수동으로 재현해 확인했다. 재설치가 필요해 계측 테스트로는 만들지 않았고, P19 설치본 검사에서 API 33으로 다시 확인한다 |
