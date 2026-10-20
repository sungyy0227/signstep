# Korean Sign Swipe Android

Kotlin Android 앱. 현재 구현 범위는 **Phase 1: 실행·DI·첫 안내 화면의 시각 기반**이다. 학습 시작 버튼은 다음 단계 구현 전까지 비활성 상태다.

## 실행

1. Android Studio에서 이 `android/` 폴더를 연다.
2. JDK 17, Android SDK Platform 37, Build Tools 36.0.0을 준비한다. `ANDROID_HOME` 또는 git에 포함되지 않는 `local.properties`의 `sdk.dir`로 SDK 위치를 지정한다.
3. Windows에서는 아래 명령을 이 폴더에서 실행한다. macOS/Linux에서는 `./gradlew`를 사용한다.

```powershell
.\gradlew.bat :domain:check :data:check :app:check :app:assembleDebug
.\gradlew.bat :app:connectedDebugAndroidTest
```

설치본: `app/build/outputs/apk/debug/app-debug.apk`. 기기가 여럿이면 `ANDROID_SERIAL`로 선택한다. 테스트 앱은 test 전용 Hilt Application을 사용하며 release에 포함되지 않는다.

## 구조·시험 장치

- `domain`: Android 의존이 없는 Kotlin/JVM 포트·향후 정책.
- `data`: 외부 시스템 어댑터. `domain`만 참조한다.
- `app`: Compose·AppCompat, `bootstrap`의 Hilt 조립. UI는 data 어댑터를 참조하지 않는다.
- domain 의존 그래프와 source 경계는 JVM 검사로 보호한다. 실제 Hilt 연결·교체와 화면 렌더링은 instrumented test로 검증한다.
- API 32/33/37 시험 장치는 Gradle `pixelApi32/33/37`로 등록되어 있다. 예: `.\gradlew.bat :app:pixelApi33DebugAndroidTest`. 이는 실행 완료를 뜻하지 않는다.
- API 26은 build-managed device의 API 27 이상 제약 때문에 `scripts/create-api26-device.ps1`로 별도 등록한다. `SignSwipe_API26`을 실행한 뒤 connected test를 사용한다.

버전·TDD·기기별 실제 검증 결과와 미구현 범위는 [Phase 1 보고서](docs/phase-reports/phase-01.md)에 기록한다.
