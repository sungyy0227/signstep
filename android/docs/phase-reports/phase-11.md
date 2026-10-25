# Phase 11 — 40개 음원의 실제 로컬 재생

기준일: 2026-10-25. 범위는 [구현 계획](../../../docs/superpowers/plans/2026-10-20-android-implementation-plan.md)의 **Phase 11만**이다.

- 기준은 설계서 AUD-07/08/14·ER-07/08과 HTML 프로토타입 `src/app.js`(`speechControl`, `syncSpeechUI`, 각 화면의 `speech.stop()`), `assets/audio`·`assets/audio/gemini`의 40개 파일과 생성 manifest다.
- 목소리 선택·미리듣기는 P12, 홈키·잠금·포커스 상실 전체 회귀는 P13이다. 이 Phase의 기본 목소리는 부끄(Typecast)다.

## 구현 결과

| 영역 | 내용 |
| --- | --- |
| `ASSET/audio/{typecast/g01~g20.mp3, gemini/g01~g20.wav, manifest.json}` | 프로토타입 파일을 바이트 그대로 옮겼다. manifest(schemaVersion 1)는 목소리별 provider·voice_name·model·format과 카드별 file·text·sha256·bytes·생성 이력을 그대로 유지한다 |
| `R/audio/AudioManifestAdapter.kt` | 목소리·카드별 `AudioAvailability`. manifest에 없거나 파일이 없으면 Missing, 원문이 카드 한국어와 다르거나 경로·크기·SHA-256·헤더(MP3 ID3/frame sync, WAV RIFF/WAVE)가 어긋나면 Invalid. 결과는 캐시한다. 다른 목소리로 대체하지 않는다 |
| `R/catalog/BundledCatalogAdapter.kt` | `availableAudio`가 경로 존재 확인 대신 위 어댑터를 쓴다 |
| `R/audio/PlaybackGeneration.kt` | Idle/Loading/Playing/Failed 상태 기계. 요청 id가 현재가 아니면 ready/ended/failed callback을 버린다 |
| `R/audio/Media3SpeechAdapter.kt` | 프로세스에 하나인 ExoPlayer(`asset:///audio/…`, 네트워크 없음). media item에 요청 id를 실어 늦은 callback을 무시하고, 매번 처음부터 재생한다. 오디오 포커스·이어폰 분리로 멈추면 stop으로 처리하고 자동 재개하지 않는다. 플레이어 작업은 모두 main thread |
| `D/application/PlayKorean.kt` | `PlayKorean`(선택 목소리의 클립만, 매 탭이 새 요청)과 `StopKorean` |
| `A/bootstrap/InjectionModules.kt` | `KoreanSpeechPort` 싱글턴(Media3), `PlayKorean`·`StopKorean` |
| `A/ui/speech/{ListenViewModel,ListenControl}.kt` | 화면 공통 Listen. 상태 문구는 HTML과 같다: 대기 `부끄 · Typecast`, Loading audio… / Cancel, Playing Korean / Stop audio, Couldn’t play. Tap to retry. / Retry audio, Audio unavailable(비활성). 버튼이 화면에서 사라지면 자기 카드 클립을 멈춘다. `AppScreen`이 활동 단위 ViewModel 하나를 `LocalListen`으로 내려 준다 |
| 정답 시트·표현 상세·퀴즈 피드백 | 세 곳 모두 같은 `ListenControl`로 한국어 원문만 읽는다. 퀴즈는 음원 확인을 문제 내용과 따로 읽어 시작 화면이 음원 검사를 기다리지 않는다 |

## 요구 ID와 테스트

| 요구 | 테스트 | 실행 위치 |
| --- | --- | --- |
| 자산 인계 | AudioManifestTest › `allFortyClipsAreBundledFromThePrototype`(40개 모두 Available, 원본과 해시 일치) | JVM |
| AUD-07·ER-08 | AudioManifestTest › `missingVoiceClipDoesNotBorrowOtherVoice`, `damagedClipIsInvalid`; PlayKoreanTest › `missingVoiceClipDoesNotBorrowOtherVoice` | JVM |
| AUD-08 | PlaybackGenerationTest › `cancelLoadingInvalidatesCallback`, `playReadyEndReturnsToIdle`; PlayKoreanTest › `everyListenIsANewRequestFromTheStart`; ListenViewModelTest › `cancelWhileLoadingAndStopWhilePlaying`, `listenAgainAndRetryStartNewRequests`; AudioDecodeTest › `replayStartsAtZero`, `cancelWhileLoadingStaysSilent` | JVM, API 26/37 |
| AUD-09·12(일부) | PlaybackGenerationTest › `newerRequestWins` | JVM |
| AUD-10(화면 이동) | ListenViewModelTest › `leavingStopsOnlyItsOwnClip`; ListenFlowTest › `stopAndLeavingSilenceTheClip`(Stop audio, 다음 카드로 넘어가면 Idle) | JVM, API 26/37 |
| AUD-14 | AudioDecodeTest › `allFortyClipsDecodeOffline`: 실제 MP3/WAV decoder로 20카드 × 2목소리를 Playing까지 열고 스스로 끝날 때까지 재생 | API 26/37 |
| 자동 재생 없음 | ListenViewModelTest › `nothingPlaysUntilListenIsTapped`; ListenFlowTest(질문·정답 시트가 열려도 Idle) | JVM, API 26/37 |
| 선택 목소리 | ListenViewModelTest › `listenUsesTheSelectedVoice` | JVM |
| ER-07 Retry | `listenAgainAndRetryStartNewRequests`(Failed → Retry가 새 요청) | JVM |
| 실제 앱 재생 | ListenFlowTest › `listenPlaysToTheEndAndAgain`(정답 시트 Listen 두 번, 각각 끝까지) | API 26/37 |

## TDD 증거

| 단계 | 내용 |
| --- | --- |
| RED data | `AudioManifestTest`·`PlaybackGenerationTest`를 먼저 쓰고 빈 어댑터·상태 기계에서 실패를 확인한 뒤 구현했다 |
| RED domain | `PlayKoreanTest`는 구현과 같은 단계에서 작성해 **별도 RED 실행 기록이 없다** |
| RED app | `ListenViewModelTest`는 처음 실행에서 4개가 실패했다. 원인은 구현이 아니라 테스트가 ViewModel을 `MainDispatcherRule` 이전에 만든 것(`by lazy`로 수정)이었다 |
| 기기 회귀 | API 37 첫 실행에서 QuizFlowTest 3개 실패. 퀴즈 내용이 40개 음원 해시 검사를 기다려 시작 화면 문구가 늦게 떴다 → 음원 확인을 별도 flow로 분리해 해결 |

이번 Phase는 이전 Phase처럼 `artifacts/phase-11/`에 로그 파일을 남기지 않았다. 아래 결과는 터미널 출력과 Gradle 결과 XML에서 옮겼다.

**최종 GREEN.** `android/`에서 실행했다. 에뮬레이터는 한 번에 하나씩, 이번에는 오디오 출력을 켠 헤드리스(`-no-audio` 없이)로 띄웠다.

```text
./gradlew :domain:check :data:check :app:check :app:assembleDebug → BUILD SUCCESSFUL
ANDROID_SERIAL=emulator-5556 … :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest → data 22/22, app 53/53
ANDROID_SERIAL=emulator-5554 … 같은 명령 → data 22/22, app 53/53
```

| 결과 | 테스트 수 · 실패 |
| --- | --- |
| JVM 합계 | 235 · 0 (domain 101 / data 31 / app 103) |
| data instrumented | API 26 22 · 0, API 37 22 · 0 (AudioDecode 3 추가, `allFortyClipsDecodeOffline` 약 69~70초) |
| app instrumented | API 26 53 · 0, API 37 53 · 0 (ListenFlow 2 추가) |

## 기기·버전

`SignSwipe_API26`(Android 8.0.0, emulator-5554), `SignSwipe_API37`(Android 17, emulator-5556). 새 의존은 `androidx.media3:media3-exoplayer` 1.9.2와 `kotlinx-coroutines-android`(data 모듈, main dispatcher)다. API 키·TTS 호출·네트워크 권한은 없다.

## 결정·계획과의 차이

1. **공용 컨트롤 위치**: 계획의 "답/상세 공통 SpeechControl"을 `ui/speech/ListenControl`로 만들고 퀴즈 피드백에도 붙였다(HTML과 같음). 화면 테스트처럼 Hilt 없이 그리는 곳에서는 재생하지 않는 `InertListen`이 기본값이다.
2. **화면 이동 정지**: 버튼이 composition에서 사라질 때 자기 카드 클립만 멈춘다(정답 확인·다음 문제·상세 나가기). 분류·Undo·확대·홈키·잠금의 StopReason별 연결과 회귀는 P13 범위로 남긴다.
3. **기존 테스트 제거**: 음원이 없던 시기의 `BundledCatalogAdapterTest › audioStaysMissingUntilClipsAreBundled`는 사실이 바뀌어 삭제했다.

## 잔여 이슈·다음 Phase 인계

| 항목 | 소유·조건 |
| --- | --- |
| 설정의 목소리 선택·커피 샘플·선택 저장 | P12 |
| 목소리 변경 시 정지·자동 재생 없음 | P12 |
| 홈키·잠금·포커스 상실·이어폰 분리의 실제 기기 회귀 | P13 |
| Play/Stop 100회 자원 누수 | P15 |
