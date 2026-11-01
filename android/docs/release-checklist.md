# QA 설치본 점검표 (Phase 19)

이 점검표는 **QA용 debug 설치본**을 만들고 확인하는 절차다. production 서명, Play 업로드, 스토어 등록은 이 프로젝트 범위 밖이며 하지 않는다. release 빌드는 일본어 감수 전에는 `:data:verifyEditorialRelease`가 의도대로 막는다.

모든 명령은 `android/`에서 Windows PowerShell로 실행한다. 에뮬레이터는 한 번에 하나만 띄운다.

## 1. 소스와 자동 검사

- [ ] 작업 트리를 확인하고 검증할 커밋 해시를 적는다: `git rev-parse --short HEAD`, `git status --short`.
- [ ] JVM·lint·빌드: `.\gradlew.bat :domain:check :data:check :app:check :app:assembleDebug`
- [ ] 서버: `server/`에서 `npm.cmd test`, `npm.cmd run typecheck`
- [ ] 계측(API 26 AVD `SignSwipe_API26`): `.\gradlew.bat :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest`
- [ ] 계측(API 33 관리 기기): `.\gradlew.bat :app:pixelApi33DebugAndroidTest`
- [ ] API 26에서 `OfflineLanguageTest`는 shell이 네트워크를 끌 수 없어 건너뛴다. 호스트에서 끈 뒤 돌린다: `adb root`, `adb shell svc wifi disable`, `adb shell svc data disable`, 실행 후 `enable`로 되돌린다.

## 2. 설치본 만들기

- [ ] `.\gradlew.bat :app:assembleDebug :app:bundleDebug :app:makeApkFromBundleForDebug`
- [ ] 산출물: `app/build/outputs/apk/debug/app-debug.apk`, `app/build/outputs/bundle/debug/app-debug.aab`, 그리고 AGP가 bundletool로 bundle을 나눈 APK 묶음 `app/build/intermediates/apks_from_bundle/debug/makeApkFromBundleForDebug/bundle.apks`. 저장소에는 넣지 않고 저장소 루트 `artifacts/phase-19/`에 복사해 SHA-256과 함께 보관한다.

## 3. 패키지 검사 (실제 산출물)

- [ ] 새로 설치: `adb uninstall com.koreansignswipe` 후 `adb install app\build\outputs\apk\debug\app-debug.apk`
- [ ] `.\tools\verify-package.ps1 -Serial emulator-5554 -Bundle app\build\outputs\bundle\debug\app-debug.aab`
  - `installedApkContainsFourLocalesAndThirtyWordBundles`: 기기에 설치된 APK에 split이 없고, en·ja·zh-CN·zh-TW 리소스(모든 번역 키), 해설·미션·퀴즈 네 언어, 30단어·사진 30장, 매니페스트 SHA-256과 일치하는 물리 음원 30개(일반/느림 공유)가 있다.
  - `releaseWiringContainsNoFakeOrSecret`: dex에 테스트 대역 클래스·런타임 TTS가 없고, 로컬 비밀 값(`.env`, `server/.dev.vars`, `server/demo-token.secret`)과 JWT 형태 토큰이 어느 파일에도 없으며, 권한은 INTERNET과 AndroidX 내부 권한뿐이다.
  - `appBundleLanguageSplitIsDisabled`: bundletool이 bundle을 Play처럼 나눈 `bundle.apks`에 언어 split APK가 없고 base-master에 en·ja·zh-CN·zh-TW가 모두 있다. `app/build.gradle.kts`의 `bundle { language { enableSplit = false } }`가 이것을 만든다.
- [ ] 보고서 `artifacts/phase-19/package-report.md`에 APK·AAB SHA-256과 결과가 남는다. 하나라도 FAIL이면 배포 후보가 아니다.

## 4. 설치 상황별 흐름

- [ ] API 26과 target(API 33 이상)에 **새 설치** → 첫 안내 → 10개 세션 → 결과.
- [ ] **같은 schema 재설치**: 학습 기록이 있는 상태에서 같은 버전을 `adb install -r`로 덮어 설치 → 기록·연속 학습·음성 선택·앱 언어 유지.
- [ ] **비행기 모드**: 네트워크를 끈 채 앱 언어를 日本語로 처음 바꾼다 → 일본어 UI·해설, 사진, 일반/느림 두 속도 재생, 복습, 초기화가 모두 된다. 현장 미션은 제출 대신 안내만 나온다.
- [ ] 큰 글자 200%·좁은 화면(320dp)에서 답 확인·다음·설정 언어가 닿는다.

## 5. 사람이 해야 하는 항목 (자동으로 대신하지 않음)

- [ ] 4언어 UI·각 30해설·60문제·미션 문안 독립 감수 → `localization-review.csv` 승인 기록(reviewer·날짜·source revision). 그 전에는 release 빌드가 막힌다.
- [ ] 실제 휴대폰: 촬영 → 배포 Worker → JEV 판정, 임시 사진 삭제, TalkBack 음성 탐색.
- [ ] 시험자 5명 관찰([관찰 기록](user-observation.md)).
