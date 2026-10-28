# Phase 19 — 보정 여유·최종 설치본·인계

기준일: 2026-10-28. 범위는 [구현 계획](../../../docs/superpowers/plans/2026-10-20-android-implementation-plan.md)의 **Phase 19 기술 부분**이다. 사용자 요청("사람이 해야 할 것은 빼고 18·19 진행")으로 P18 자동 부분에 이어 진행했다. 설치본 검사·보정·전체 회귀·인계 문서는 끝냈다. 다만 P18의 사람 gate(시험자 관찰), P17 일본어 감수, 실기기 통합이 남아 있어 **"전체 인수 완료"는 선언하지 않는다.**

- 기준은 UI-14·QLT-08, Review Focus 5(AAB 언어 분할로 오프라인 일본어 전환 실패), LOC-17, 계획의 설치·재설치·비행기 모드 흐름이다.

## 완료한 것

| 영역 | 내용 |
| --- | --- |
| `android/tools/verify-package.ps1` | 실제 산출물만 본다(Gradle 설정 문자열은 읽지 않음). ① 기기에 **설치된** APK를 `pm path`로 받아 split 유무, `aapt2`로 리소스 locale과 `values-ja`의 모든 문자열·복수형(280개)이 들어 있는지, 해설·미션·퀴즈 두 언어 자산, 사진 20, 음원 40의 SHA-256이 음원 매니페스트와 같은지 확인. ② dex에 테스트 대역 클래스·런타임 TTS가 없고, 로컬 비밀 값 5개(`.env`, `server/.dev.vars`, `server/demo-token.secret`, 값은 출력하지 않음)와 JWT 형태 토큰이 어느 파일에도 없으며, 권한이 허용 목록뿐인지 확인. ③ AGP가 bundletool로 bundle을 Play처럼 나눈 `bundle.apks`에 언어 split이 없고 base-master에 en·ja가 있는지 확인. 결과와 APK·AAB·APK 묶음의 SHA-256을 보고서로 남긴다 |
| AAB 언어 분할 끔 | `app/build.gradle.kts`에 `bundle { language { enableSplit = false } }`. 이전에는 bundle이 언어 split 222개로 나뉘고 base-master에 일본어가 없었다. Play로 배포했다면 기기 언어가 영어인 사용자는 일본어 리소스를 받지 못해, 오프라인에서 앱 언어를 日本語로 처음 바꿀 때 UI가 영어로 남았을 것이다 |
| 불필요 권한 제거 | Media3가 매니페스트에 넣는 `ACCESS_NETWORK_STATE`·`WAKE_LOCK`을 `tools:node="remove"`로 뺐다. 앱은 로컬 음원만 재생하고 wake mode를 쓰지 않는다. 남은 권한은 INTERNET(현장 미션)과 AndroidX 내부 `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`. 계측 테스트의 네트워크 확인은 `dumpsys connectivity`로 바꿨다 |
| QA 설치본 | `artifacts/phase-19/korean-sign-swipe-qa-debug.apk`(SHA-256 `b839b897b232cb72eecedccf34f2e93844ce230738e64df9692b244b3383d1b3`), `korean-sign-swipe-qa-debug.aab`(`5e06b0a7ef8e952b3b8162e78b40288b2c966f37e360cccbd665d8125ce52d4b`), `SHA256SUMS.txt`, `package-report.md`. git에는 넣지 않는다. debug 서명이며 production 서명·업로드는 하지 않았다 |
| 인계 문서 | [인계](../handover.md), [QA 설치본 점검표](../release-checklist.md), [알려진 문제](../known-issues.md) |

## 요구 ID와 검증

| 요구 | 검증 | 실행 위치 |
| --- | --- | --- |
| UI-14·LOC-17 | `installedApkContainsBothLocalesAndFortyAudioClips` | API 26에 새로 설치한 APK |
| UI-14·QLT-08·NFR-07 | `releaseWiringContainsNoFakeOrSecret`. draft 문안 차단은 기존 `:data:verifyEditorialRelease`(release 빌드 전 실행, P17) | 설치된 APK |
| Review Focus 5 | `appBundleLanguageSplitIsDisabled` | AGP `makeApkFromBundleForDebug` 산출물 |
| 새 설치·OS 언어(LOC-05 P16 이월) | API 37에 QA APK 새 설치 → 열기 전 `cmd locale set-app-locales … --locales ja` → 비행기 모드 → 첫 실행 후 `[ja]` 유지, 일본어 첫 안내 → グルメ・カフェ → わからない → "コーヒー"와 일본어 맥락, 한국어 재생 중 표시([화면](images/phase-19-api37-offline-ja.png), `api37-installed-qa.log`) | API 37 |
| 같은 schema 재설치 | API 26에서 첫 안내 → 커피 I know it(KNOWN) → 빵집 Don’t know(정답 열림) → 같은 APK `adb install -r` → 재실행 시 첫 안내 없이 빵집 정답이 그대로 열림 | API 26 |
| 비행기 모드 전 흐름 | OfflineLanguageTest(API 26 호스트 차단, API 33 비행기 모드), API 26 전체 계측을 네트워크 끈 상태로 실행, 위 API 37 수동 흐름 | API 26·33·37 |

## TDD 증거

로그는 git 제외 `artifacts/phase-19/`에 있다.

| 단계 | 결과 |
| --- | --- |
| RED 실행 | 수정 전 산출물로 `verify-package.ps1` 실행 — `red.log`, `package-report-red.md`. 실패 2: `releaseWiringContainsNoFakeOrSecret`(ACCESS_NETWORK_STATE, WAKE_LOCK), `appBundleLanguageSplitIsDisabled`(언어 split 222개, base-master에 ja 없음) |
| 검사 자체의 보정 | 첫 실행에서 (1) 일본어 문자열을 "모든 문자열"과 비교해 언어 중립 이름 4개(`androidx_startup`, `brand_mark`, `language_english`, `language_japanese`)로 403/407이 나왔다. 앱의 `values-ja` 파일 키와 비교하게 고쳤다(280/280, 제품 문제 아님). (2) Gradle 캐시의 bundletool jar는 의존성이 없는 라이브러리 jar라 실행되지 않아, AGP의 `makeApkFromBundleForDebug` 산출물을 보게 바꿨다. (3) Windows PowerShell 5.1에서 adb의 stderr 진행 메시지가 종료 오류가 되어 감쌌다 |
| GREEN | 수정 뒤 새로 설치한 APK로 3개 모두 PASS — `green.log`, `package-report.md` |

## 실행 결과 (전체 회귀)

| 결과 | 테스트 수 · 실패 |
| --- | --- |
| JVM `:domain:check :data:check :app:check :app:assembleDebug` | 309 · 0 (domain 110 / data 50 / app 149), lint 포함 BUILD SUCCESSFUL — `jvm-check.log` |
| API 26 `SignSwipe_API26` 전체(Wi-Fi·데이터 끈 상태) | data 41 · 0, app 84 · 0 (건너뜀 2: StrictMode는 API 28 미만, OS 앱 언어는 Android 13 미만) — `api26-full.log` |
| API 33 `pixelApi33` app 전체 | 84 · 0 (건너뜀 0) — `api33-app-full.log` |
| 패키지 검사 | 3 · 0 |
| 서버 | 이번 Phase에서 서버 코드 변경 없음. 17D 기준 87 · 0 |

## 결정·계획과의 차이

1. **커밋 문구**: 계획의 `chore: 전체 인수 완료와 Android 설치본 인계 정리`는 "전체 인수 완료"를 말하지만 사람 gate가 열려 있어 사실이 아니다. `chore: Android 설치본 검사와 인계 정리`로 바꿨다.
2. **release 빌드**: 일본어 draft 때문에 `:data:verifyEditorialRelease`가 release 빌드를 막는다(의도). 그래서 패키지 검사는 debug 설치본과 debug bundle로 했다. 검사 항목(언어 split, 권한, 자산, 비밀)은 빌드 유형과 무관한 설정에서 나온다. 감수 승인 뒤 release로 같은 스크립트를 다시 돌려야 한다.
3. **API 26 재설치 흐름의 언어**: API 26은 OS 앱별 언어가 없어, 재설치 뒤 앱 언어 유지는 AppCompat 저장소로 P16에서 확인한 것에 기댄다. 이번 재설치 확인은 학습 기록·정답 복원만 봤다.
4. **이월된 확인 정리**: P16의 "설치 직후 OS 언어 유지는 P19 설치본 검사에서 API 33으로 다시 확인" 항목은 대화형 에뮬레이터가 있는 API 37에서 확인했다(관리 기기 API 33은 대화형으로 조작할 수 없음).

## 보정 2 (2026-10-28 사용자 요청: API 37 멈춤과 430dp)

| 항목 | 결과 |
| --- | --- |
| 430dp 확인 | `AccessibilityTest.widerPhoneWidthsKeepTheAnswerReachable`: 글자 200%에서 화면 밀도를 바꿔 390dp → 430dp로 넓히며 모름·듣기·다음·알아요가 닿는지 확인. 처음부터 통과(RED 없음, 회귀 방지). API 26 AccessibilityTest 4·0, API 33 4·0(`artifacts/phase-19b/api26-accessibility.log`, `api33-accessibility.log`). JVM 309·0 |
| API 37 Espresso 멈춤 | **미해결.** 재현(클래스 실행 5회 중 2회)과 프로세스 안 진단으로 Compose·장벽·AsyncTask가 원인이 아님을 확인했고, 우회 4가지(Espresso 3.8.0-alpha01, 이전 뷰 배치 강제, 떨어진 루트 해제, `onIdle` 재알림)가 모두 효과가 없어 되돌렸다. 앱 코드 결함이 아니라 Espresso와 Android 17 `TestLooperManager`의 문제로 판단한다. 상세는 [알려진 문제](../known-issues.md#api-37-멈춤-조사-2026-10-28-미해결) |

## 남은 일

| 항목 | 내용 |
| --- | --- |
| 일본어 독립 감수 | 승인 뒤 release 빌드와 `verify-package.ps1`을 release 산출물로 다시 실행 |
| 실기기 통합·TalkBack | 휴대폰에 QA APK 설치 → 데모 토큰 → 촬영 → 배포 Worker → JEV, 임시 사진 삭제, TalkBack 음성 |
| 시험자 5명 관찰 | [관찰 기록](../user-observation.md) |
| API 37 계측 멈춤 | androidx.test 수정판이 나오면 재확인. 그때까지 API 37 확인은 `timeout`으로 감싸고 API 33 결과를 기준으로 한다 |
| 푸시 | git remote 미설정 |
