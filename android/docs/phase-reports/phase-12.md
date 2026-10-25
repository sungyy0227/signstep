# Phase 12 — 음성 선택·미리듣기·선호 저장

기준일: 2026-10-25. 범위는 [구현 계획](../../../docs/superpowers/plans/2026-10-20-android-implementation-plan.md)의 **Phase 12만**이다.

- 기준은 SRS FR-20~22·6.1절·SC-08, 설계서 AUD-01~06/09·ER-10과 HTML 프로토타입 `src/app.js`(`chooseVoice`, `voiceSettings`)다.
- 홈키·잠금·포커스 상실의 정지는 P13, 앱 언어 변경 중 재생은 P16이다.

## 구현 결과

| 영역 | 내용 |
| --- | --- |
| `D/application/PreferencesCoordinator.kt` | 프로세스의 유일한 선호 경로(`PreferencesStore` 구현). 모든 쓰기를 Mutex로 한 번에 하나씩 처리한다. 이 프로세스에서 고른 목소리를 저장 성공 여부와 관계없이 `observe()`에 덮어 보여준다(저장 실패 중에도 이전 DB 값으로 되돌아가지 않음). `select`가 generation을 올리고, 오래된 generation의 저장·Retry는 버린다. `voiceSaveFailure`로 실패한 generation을 알린다 |
| `D/application/ChangeVoice.kt` | `execute(VoiceId)`: 같은 목소리면 `Unchanged`(정지·쓰기 없음), 아니면 새 generation → 기존 재생 `stop(VOICE_CHANGED)` → 저장. `retryVoicePreference(generation)`은 현재 선택의 실패한 저장만 다시 한다. 결과는 `Saved`/`SaveFailed(generation, reason)`/`Superseded`/`Unchanged` |
| `A/bootstrap/InjectionModules.kt` | `PreferencesCoordinator(RoomPreferencesStore)` 싱글턴을 `PreferencesStore`로도 내보낸다. 그래서 정답·상세·퀴즈·Listen·첫 안내·퀴즈 채점이 모두 같은 선택을 보고 같은 순서로 쓴다. `ChangeVoice` 제공 |
| `A/ui/settings/{SettingsViewModel,SettingsScreen}.kt` | SC-08 맨 위 Korean voice: `부끄 · Typecast` / `Kore · Gemini` 칩(선택 표시), "Choose who reads the Korean words aloud.", 목소리에 빠진 음원이 있으면 `{covered} of {total} signs have audio in this voice.`, 선택 목소리의 첫 사용 가능 카드(현 번들은 둘 다 g01 커피) Listen. 저장 실패 시 "Couldn’t save your voice choice. It is used until the app closes." + Retry(비차단) |

계획의 `A/ui/settings/VoicePicker.kt`는 따로 만들지 않고 `SettingsScreen`의 `VoiceSection`으로 두었다(칩은 기존 `Chip` 재사용). 답·상세의 목소리 표시는 Phase 11의 `ListenControl` 대기 문구(`부끄 · Typecast`/`Kore · Gemini`)가 이미 같은 선택을 보여 준다.

## 요구 ID와 테스트

| 요구 | 테스트 | 실행 위치 |
| --- | --- | --- |
| AUD-01 | ChangeVoiceTest › `defaultIsBooqoo`(알 수 없는 id도 부끄); VoiceSelectionTest › `defaultIsBooqooWithCoffeeSample`; VoiceSettingsTest(첫 화면 부끄 선택) | JVM, API 26/37 |
| AUD-02 | ChangeVoiceTest › `voiceSwitchStopsWithoutAutoplay`; VoiceSelectionTest › `voiceSwitchStopsWithoutAutoplay`; VoiceSettingsTest(Kore 재생 중 부끄 선택 → Idle) | JVM, API 26/37 |
| AUD-03 | ChangeVoiceTest › `sameVoiceAgainDoesNothing`; VoiceSelectionTest › `sameVoiceAgainKeepsPlaying` | JVM |
| AUD-04 | VoiceSelectionTest › `sampleUsesCoffeeInSelectedVoice`; VoiceSettingsTest(설정 샘플 = Kore g01, 학습 정답 시트도 Kore로 재생) | JVM, API 26/37 |
| AUD-05 | VoiceSettingsTest(Room에 gemini 저장 확인); API 37 설치본에서 Kore 선택 → `am force-stop` → 재실행 → 설정에 Kore 선택 유지(`settings-after-restart.png`) | API 26/37, API 37 수동 |
| AUD-06·ER-10 | ChangeVoiceTest › `failedSaveKeepsTheChoiceAndRetrySaves`, `oldVoiceRetryCannotOverwriteNewChoice`, `fastSwitchesSaveTheLastChoice`(느린 쓰기 중 부끄→Kore→부끄), `onboardingWriteDoesNotOverwriteVoice`; VoiceSelectionTest › `failedSaveKeepsChoiceWithRetry` | JVM |
| 부분 음원 안내 | VoiceSelectionTest › `partialVoiceShowsCoverageAndFirstAvailableSample` | JVM |
| 배선 | StorageWiringTest(`PreferencesStore`가 `PreferencesCoordinator`) | API 26/37 |

## TDD 증거

로그는 git에서 제외되는 저장소 루트 `artifacts/phase-12/`에 있다.

| 단계 | 명령 | 결과 |
| --- | --- | --- |
| RED domain | `./gradlew :domain:test --tests '*ChangeVoiceTest*'` | 빈 Coordinator·ChangeVoice. 7개 중 5개 실패(`red-domain.log`). `defaultIsBooqoo`와 `fastSwitchesSaveTheLastChoice`는 스텁에서도 통과했다. 후자는 저장이 아예 안 돼도 원래 값(부끄)이 남아 통과하므로 RED로 쓸 수 없었다 — GREEN에서 실제 쓰기 순서로만 의미가 있다 |
| RED app | `./gradlew :app:testDebugUnitTest --tests '*VoiceSelectionTest*'` | 빈 `chooseVoice/retryVoice`. 6개 중 5개 실패(`red-app.log`). 첫 시도는 Hilt 바인딩 누락으로 컴파일 실패 → DI 연결 후 재실행 |
| GREEN | 구현 후 | 아래 |

**최종 GREEN.** `android/`에서 실행했다. 에뮬레이터는 한 번에 하나씩, 오디오를 켠 헤드리스로 띄웠다.

```text
./gradlew :domain:check :data:check :app:check :app:assembleDebug → BUILD SUCCESSFUL (green-check.log)
ANDROID_SERIAL=emulator-5556 … :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest → data 22/22, app 54/54 (green-api37.log)
ANDROID_SERIAL=emulator-5554 … 같은 명령 → data 22/22, app 53/54 (green-api26.log) → 아래 참고 → app 재실행 54/54 (green-api26-app-rerun.log)
```

| 결과 | 테스트 수 · 실패 |
| --- | --- |
| JVM 합계 | 248 · 0 (domain 108 / data 31 / app 109) |
| data instrumented | API 26 22 · 0, API 37 22 · 0 |
| app instrumented | API 26 54 · 0, API 37 54 · 0 (VoiceSettingsTest 1 추가) |

**API 26 첫 실행의 실패 1건.** 막 부팅한 에뮬레이터의 첫 테스트였던 `LaunchTest › launchShowsPrototypeThemeAndFirstScene`이 첫 안내 사진을 제시간에 찾지 못했다. 이번 Phase가 건드리지 않은 화면이고, 같은 테스트 단독 재실행 2회(`rerun-launch-api26-1/2.log`)와 앱 전체 재실행에서 모두 통과했다. 콜드 부팅 직후의 시간 초과로 보고, 코드는 고치지 않았다. 재발하면 P15 안정성 점검에서 대기 시간을 다시 본다.

`VoiceSettingsTest` 첫 실행은 목소리 이름이 칩과 Listen 상태 문구 두 곳에 있어 테스트의 노드 찾기가 모호해 실패했다(제품 결함 아님). 클릭 가능한 칩만 찾도록 테스트를 고쳤다.

## 기기·버전

`SignSwipe_API26`(Android 8.0.0, emulator-5554), `SignSwipe_API37`(Android 17, emulator-5556). 새 의존은 없다.

## 결정·계획과의 차이

1. **Coordinator를 `PreferencesStore`로 주입**: 계획은 PreferencesCoordinator가 쓰기를 직렬화한다고만 했다. 읽기도 같은 객체를 지나게 해서, 저장 실패 중에도 모든 화면이 메모리의 현재 선택을 보도록 했다. 기존 ViewModel 생성자는 그대로다.
2. **단계 순서**: 설계서 순서는 generation 무효화 → 정지 → 새 선택 적용 → 저장이다. 구현은 `select`가 generation 증가와 메모리 적용을 한 번에 하고 그 뒤에 정지 → 저장한다. 두 단계 사이에 사용자 입력이 끼어들 수 없는 같은 코루틴 안이라 결과는 같다.
3. **`VoicePicker.kt` 미생성**: 위 구현 결과 참고.
4. **프로세스 재실행 확인**: 계획의 GREEN은 "프로세스 재실행에서 같은 목소리"다. 자동 테스트는 Room 저장값까지 확인하고, 실제 force-stop 후 재실행은 API 37 설치본에서 수동으로 확인했다. 외부 스크립트로 하는 process death 자동화는 P13이다.

## 잔여 이슈·다음 Phase 인계

| 항목 | 소유·조건 |
| --- | --- |
| 정답 확인 중 설정 진입 차단(SRS 6.1-7) 회귀 | P13 Back/진입 정책과 함께 |
| 홈키·잠금·포커스 상실·이어폰 분리 정지 회귀 | P13 |
| 앱 언어 변경 중 재생·선택 불변(AUD-13) | P16 |
| LaunchTest 콜드 부팅 시간 초과 재발 여부 | P15 |
