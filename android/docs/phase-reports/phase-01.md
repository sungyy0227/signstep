# Phase 1 — 실행 기반과 HTML 시각 기준

기준일: 2026-10-20. 범위는 사용자가 확인한 **Phase 1만**이다. [구현 계획](../../../docs/superpowers/plans/2026-10-20-android-implementation-plan.md)의 Phase 2 이후 기능은 구현하지 않았다.

## 구현 결과

- `app → domain`, `app → data`, `data → domain`의 3개 모듈. domain은 Kotlin/JVM이며 Android/Hilt 어노테이션이 없다.
- `EpochClock` 포트와 `SystemClockAdapter`. Hilt 조립은 `app/bootstrap`에만 둔다. 실제 바인딩과 test 전용 바인딩 교체를 기기에서 검증했다.
- AppCompatActivity가 Compose를 호스트한다. HTML 첫 안내의 paper `#faf8f2`, green `#244f40`, 제목/본문 위계, 회전 사진 프레임, 방향 문구, 버튼 모양을 이식했다.
- 기기 상태바·내비게이션 영역은 `safeDrawing`으로 피하고 본문은 스크롤한다. 웹 목업 테두리와 가짜 시계는 넣지 않았다.
- `assets/scenes/g01.jpg`를 data assets에 원본 그대로 포함했다. 원본/복사본 SHA-256은 모두 `350a8523ef8f8e7a34de5dd268cd89eae71085fd65a8ff1002400db1eeda0e50`이다.
- 학습 시작 버튼은 비활성 상태다. 안내 완료 저장·홈 이동은 Phase 4에 구현한다. APK에 아직 없는 20개 콘텐츠를 있다고 표시하지 않도록 하단 문구는 `One sign at a time.`으로 제한했다.
- API 키, 네트워크 호출, 새 음원/사진 생성은 추가하지 않았다. 기존 HTML은 수정하지 않았다.

## 버전·재현 환경

| 항목 | 고정·검증 값 |
| --- | --- |
| namespace / applicationId | `com.koreansignswipe` |
| SDK | min 26 / compile 37 / target 37 |
| JVM | JDK 17.0.12, Java/Kotlin bytecode 17 |
| Gradle / AGP | 9.5.0 / 9.3.2 |
| Kotlin / Compose compiler | 2.2.10 / 2.2.10 |
| Compose BOM | 2026.02.01 (UI 1.10.4) |
| Hilt / KSP | 2.60.1 / 2.3.9 |
| AppCompat / Activity / Lifecycle | 1.7.1 / 1.12.1 / 2.9.4 |
| AndroidX Test runner / ext.junit / Espresso | 1.7.0 / 1.3.0 / 3.7.0 |
| 향후 저장·음성용 catalog 좌표 | Room 2.8.4 / Media3 1.9.2; 현재 runtime에는 추가하지 않음 |
| 실제 기기 시험 | Windows WHPX, Android Emulator 37.1.11, Pixel 2 프로필 x86_64 |
| API 26 | Android 8.0.0 Google APIs 이미지, `SignSwipe_API26` |
| API 37 | Android 17 Google Play 16 KB 페이지 이미지, `SignSwipe_API37` |
| locale | en-US, 기기 기본 글자 크기 |

AGP 9의 Android 내장 Kotlin을 사용하므로 Android 모듈에 별도 Kotlin Android 플러그인을 중복 적용하지 않는다. [AGP 9.3 호환 표](https://developer.android.com/build/releases/agp-9-3-0-release-notes), [내장 Kotlin](https://developer.android.com/build/migrate-to-built-in-kotlin), [Hilt 설정](https://dagger.dev/hilt/gradle-setup.html), [KSP 지원](https://dagger.dev/dev-guide/ksp.html)을 확인했고 실제 빌드로 조합을 검증했다. 최신 버전 전체를 사용한다는 뜻은 아니다.

공식 Gradle Wrapper의 배포 URL과 SHA-256을 고정했다. `local.properties`, SDK 절대 경로, 빌드 캐시는 git에서 제외한다.

## TDD 증거

로그는 저장소의 git-ignored `artifacts/phase-1/`에 있다. 아래 실패는 컴파일/SDK 오류가 아닌 **기대 행동 assertion 실패**를 확인한 것이다.

| 요구·테스트 | RED | GREEN |
| --- | --- | --- |
| epoch ms: `returnsEpochMillisecondsInsteadOfSecondsOrUptime` | Clock stub의 `0`이 실제 epoch 구간 밖이라 실패 (`red-build.log`) | data JVM 1/1 통과 |
| QLT-01: `domainDoesNotDependOnAndroid`, `rejectsFrameworkImportsInDomain` | 검사 stub이 Android/Room/Hilt/JSON/R fixture를 허용해 실패 (`red-assertions.log`) | 실제 domain 소스·해결된 runtime 그래프와 거부 fixture 모두 통과 |
| QLT-02: `uiDoesNotImportDataAdapters`, `rejectsDataImportsAndFullyQualifiedUsageInUi` | import alias/FQN fixture를 허용해 실패 (`red-assertions.log`) | UI 소스와 잘못된 fixture 검사 통과 |
| QLT-02: `uiCannotBypassInjectedExternalEffects` | UI의 `System.currentTimeMillis()` 직접 사용을 허용해 실패 (`red-external-effects.log`) | 시각·GlobalScope·Player·Room fixture 거부 |
| 첫 화면: `launchShowsPrototypeThemeAndFirstScene` | 실행되는 빈 Compose 화면에 제목이 없어 assertion 실패 (`red-assertions.log`) | API 26/37에서 제목·실제 사진·paper RGB·사진 픽셀 다양성 확인 |
| 실제 DI: `productionGraphProvidesEpochClock` | 기기에 주입된 stub `0`이 epoch 구간 밖이라 실패 | API 26/37 모두 통과 |
| 교체 DI: `replacesExternalClockWithoutChangingDomain` | test 전용 `@UninstallModules` 계약 검증 | API 26/37에서 `42L` 대역 주입 확인; 실제 바인딩 시험에는 영향 없음 |
| 리뷰 회귀: `fixedLightScreenKeepsDarkSystemIconsInNightMode` | API 37 야간 리소스에서 상태바 아이콘 가독성 assertion 실패 (`review-red-system-bars.log`) | 명시적 light 스타일 적용 후 API 26/37 모두 상태바·내비게이션 아이콘 검사 통과 |

실제 소스/그래프가 유효한 초기 상태에서 해당 검사가 통과하는 것은 정상이다. 경계 검사 자체의 RED는 별도 잘못된 fixture로 증명했다. 아직 유스케이스/VM이 없으므로 그 행동 검증을 완료했다고 주장하지 않는다. source 경계 검사는 정적 보호 장치이며 모든 가능한 우회 구문을 증명하는 컴파일러는 아니다.

## 최종 검증

`android/`에서 JDK 17로 실행했다.

```powershell
.\gradlew.bat clean :domain:check :data:check :app:check :app:assembleDebug :app:connectedDebugAndroidTest
# 초기 구현 clean 검증, ANDROID_SERIAL=emulator-5556 (API 37)

.\gradlew.bat :domain:check :data:check :app:check :app:assembleDebug :app:connectedDebugAndroidTest
# 리뷰 수정 후 최종 검증, ANDROID_SERIAL=emulator-5556 (API 37)

.\gradlew.bat :app:connectedDebugAndroidTest
# ANDROID_SERIAL=emulator-5554 (API 26)
```

| 검증 | 결과·증거 |
| --- | --- |
| 초기 clean 전체 검사·APK·API 37 | exit 0, `clean-green-api37.log`, 147 tasks |
| 리뷰 수정 후 전체 검사·APK·API 37 | exit 0, `review-green-api37.log`, 144 tasks |
| JVM | app 6개 + data 1개, 실패 0; domain 코어는 포트만 존재 |
| API 26 instrumented | 최종 4개, 실패 0, `review-green-api26.log` / `api26-tests.xml` |
| API 37 instrumented | 최종 4개, 실패 0, `review-green-api37.log` / `api37-tests.xml` |
| Lint | 오류 0. 최종 경고 16개: 고정 라이브러리의 새 버전 알림 14개, 추후 backup 규칙·앱 아이콘 2개. 검사 비활성화/기준선으로 숨기지 않음 |
| 일반 APK 실행 | 두 기기 모두 `adb install -r` Success, `am start -W` Status ok. test runner 없이 실제 Application으로 실행 |
| 기존 웹 회귀 | `node --test tests/*.test.cjs`: 43/43 통과 |
| HTML 보존 | SHA-256 `1535c506cc894c2ac211f0e6cf6594f53a56c27fa9e46cfa5375340aaae2bec3`, 변경 없음 |

설치 파일: `app/build/outputs/apk/debug/app-debug.apk` (debug 서명). Android Studio에서 열고 실행하는 방법은 [README](../../README.md)를 따른다. 스토어 제출용 release 검증은 수행하지 않았다.

### 화면 증거

시작 애니메이션이 끝난 일반 APK 화면을 ADB로 캡처하고 직접 확인했다. API 26에서는 아래 방향 설명을 본문 스크롤로 읽는다. 실제 OS 영역을 제외한 본문의 배경과 사진을 확인했다. 디바이스별 글리프·렌더링을 HTML과 픽셀 단위로 동일하다고 판정하지는 않았다.

| API 26 | API 37 |
| --- | --- |
| ![API 26](images/phase-01-api26.png) | ![API 37](images/phase-01-api37.png) |

## 결정·환경 문제와 해결

1. 깨끗한 현재 폴더에 `codex/android-phase-1` 브랜치를 만들었다. main은 변경하지 않았다. 별도 물리 worktree를 사용했다고 주장하지 않는다.
2. domain/data package에 각각 `.domain`/`.data`를 명시하고 계획서 경로 약어를 갱신했다. 계층 경계 검사를 명확히 하기 위한 변경이다.
3. 한글 Windows 경로에 대한 AGP 기본 검사를 `android.overridePathCheck=true`로 해제했다. 현재 Java/Kotlin 빌드와 기기 실행은 검증했으며 향후 NDK 추가 시 경로 지원을 다시 확인해야 한다.
4. Lint가 API 27 전용 `windowLightNavigationBar` 속성을 검출하여 제거했다. 시스템 바는 Activity의 `enableEdgeToEdge()`가 처리한다. 로컬 SDK 경로도 properties 문법에 맞게 escape했다.
5. API 37 첫 시험은 Compose가 전이 의존한 Espresso 3.5.0의 `InputManager.getInstance` reflection 때문에 실패했다. 실제 dependencyInsight로 원인을 확인하고 [해당 reflection 수정이 포함된 Espresso 3.7.0](https://developer.android.com/jetpack/androidx/releases/test#espresso-3.7.0)을 test 의존에 명시했다. 앱 동작의 RED로 계산하지 않았다.
6. `check + connected test`에서 Lint가 KSP 재생성 중인 Hilt test Java 파일을 읽어 내부 오류가 났다. debug lint 분석이 debug KSP 세 작업을 선행하도록 연결한 뒤 clean 통합 명령으로 재검증했다. Lint 오류를 무시하지 않았다.
7. [build-managed device의 API 27 이상 조건](https://developer.android.com/studio/test/managed-devices)에 따라 API 26은 [별도 AVD 등록 스크립트](../../scripts/create-api26-device.ps1), API 32/33/37은 Gradle `localDevices`로 등록했다. **API 32/33은 설정 등록만 했으며 실행하지 않았다.**
8. Room/Media3 좌표는 version catalog에서 준비하고 실제 runtime/시험 의존은 저장·음성 Phase에서 도입한다. 사용하지 않는 DB/Player를 Phase 1에서 만들지 않는다.

## 다음 단계 의존·최종 잔존 검사 등록

| 등록 항목 | 소유 Phase·완료 조건 |
| --- | --- |
| 독립 언어 편집·감수자 확보 | Phase 17 이전. 영어 의미 브리프와 일본어 문화 설명의 독립 감수 담당자 확정·검수 기록. 현재 섭외 완료 아님 |
| 사용자 관찰 참여자 확보 | Phase 18 이전. 한글을 대략 읽는 영어/일본어 사용자 모집·관찰 동의. 현재 확보 완료 아님 |
| production의 대역 잔존 검사 | Phase 15/19 인수 체크. `assembleRelease` 후 APK Analyzer의 정의된 앱 클래스/production Hilt 조립을 검사. `ClockReplacementTest`, `HiltTestRunner`, `TestClockModule` 등 test 전용 클래스 부재와 실제 어댑터 연결 확인. 현재 fake는 androidTest에만 존재 |
| 출시 메타데이터·backup | Phase 19에서 아이콘·데이터 이전/백업 정책·release manifest 확인. 현재 학습 데이터 저장 기능 없음 |
| 미구현 기능 | 20개 카탈로그·학습·저장·스와이프·음성·설정·일본어는 계획의 다음 Phase에서 구현 |

## 커밋 후 리뷰

구현 커밋 `7a2d82d` 후 별도 문맥의 리뷰어가 `3e0be10..7a2d82d`를 읽기 전용으로 검토했다. Phase 1 범위에서 명백한 결함 **1건(P2)**을 찾았다.

- **문제:** `enableEdgeToEdge()` 기본값은 기기 야간 모드에서 흰색 아이콘을 고르지만 앱은 항상 밝은 Paper를 표시해 상태바가 읽기 어려워진다.
- **재현:** 실제 Activity의 `uiMode=UI_MODE_NIGHT_YES`를 확인한 뒤 `isAppearanceLightStatusBars`가 false여서 assertion 실패했다. SDK/테스트 인프라 실패가 아니다.
- **수정:** `MainActivity`에서 두 시스템 바에 `SystemBarStyle.light`를 명시했다. 사진·레이아웃·다음 Phase 기능은 바꾸지 않았다.
- **회귀:** 새 `SystemBarThemeTest`를 포함해 API 26/37 각각 4/4, JVM 7/7, 전체 check와 APK 빌드 통과. test의 임시 AppCompat 야간 설정은 `finally`에서 원래 정책으로 복원한다. 초기 `MODE_NIGHT_UNSPECIFIED`는 setter가 허용하는 동일 의미의 `MODE_NIGHT_FOLLOW_SYSTEM`으로 복원한다.
- **실제 화면:** 일반 APK를 설치하고 `cmd uimode night yes`로 전환해 아래 화면을 직접 확인했다. 검은 시계·배터리·내비게이션 표시가 읽히며 확인 후 기기 모드를 복원했다.

![수정 후 API 37 기기 다크 모드](images/phase-01-api37-night.png)

추가로 확인된 명백한 실행 결함은 없었다. 이는 앱 전체 무결함 보증이나 후속 Phase의 완료 판정이 아니다. 이번 범위의 구현·사후 리뷰·수정·검증을 마쳤으며 결과는 로컬 `codex/android-phase-1` 브랜치에 보존한다.
