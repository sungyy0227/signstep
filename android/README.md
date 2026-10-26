# Korean Sign Swipe Android

Kotlin Android 앱. 현재 구현 범위는 **Phase 1: 실행·DI·첫 안내 화면의 시각 기반**, **Phase 2: 20개 카탈로그·순수 학습 규칙**, **Phase 3: Room 원자적 저장·중복 명령 보호**, **Phase 4: 첫 안내·홈·세션 진입(Warm 디자인)**, **Phase 5: 사진 덱·정답 확인·세션 결과**, **Phase 6: 모바일 스와이프·누름 유지 뜻 미리보기·확정 디자인 학습 화면**, **Phase 6B: 기억 단계·학습 이력**, **Phase 7: Undo 세 진입점·I know it 뒤 정정·사진 전체 보기와 확대**, **Phase 8: 전체 보기(All signs)·자유 학습·홈 복습·세션 복습·ready 자동 갱신**, **Phase 9: My words 기록·필터·표현 상세·장면 출처·하단 탭**, **Phase 10: 설정·초기화(읽기 손상 포함)·사진 오류·실패 복구**, **Phase 10B: 연속 학습·하루 목표·학습 달력·확정 디자인 홈**, **Phase 10C: 기억 단계와 연동된 4지선다 퀴즈(Random·Mistakes·Category, Instant·Check first)**, **Phase 11: 부끄·Kore 40개 음원의 오프라인 재생(Listen·Cancel·Stop·Retry)**, **Phase 12: 설정의 목소리 선택·커피 미리듣기·선호 저장과 실패 재시도**, **Phase 13: Android 뒤로가기 정책·재생성/프로세스 종료 복원·백그라운드와 포커스 상실 시 재생 중단**, **Phase 14: 저장 취소·동시 쓰기·스키마 보존·손상 파일 보호 회귀와 오래된 Undo 차단, 생성 명령열 불변식**, **Phase 15: HTML 전체 동등성 1차 완성(모든 프로토타입 동작의 실제 경로·결과/전체 보기/My words 화면 정렬·좁은 화면과 큰 글자·사진 확대 중 접근성·사진 캐시·재생기 해제·성능 기준선)**, **Phase 16: 영어·일본어 앱 언어(설정·OS 설정 어느 쪽에서 바꿔도 학습·정답·확대·Undo·필터·목소리 유지, 일본어 UI 초안)**이다.

## 실행

1. Android Studio에서 이 `android/` 폴더를 연다.
2. JDK 17, Android SDK Platform 37, Build Tools 36.0.0을 준비한다. `ANDROID_HOME` 또는 git에 포함되지 않는 `local.properties`의 `sdk.dir`로 SDK 위치를 지정한다.
3. Windows에서는 아래 명령을 이 폴더에서 실행한다. macOS/Linux에서는 `./gradlew`를 사용한다.

```powershell
.\gradlew.bat :domain:check :data:check :app:check :app:assembleDebug
.\gradlew.bat :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest
```

학습 규칙 golden(`test-fixtures/learning-golden.json`)은 Kotlin(`:data:check`)과 기존 JavaScript 규칙 양쪽에서 확인한다. 저장소 루트에서 실행한다.

```powershell
node --test android/tools/learning-golden.test.cjs
```

설치본: `app/build/outputs/apk/debug/app-debug.apk`. 기기가 여럿이면 `ANDROID_SERIAL`로 선택한다. 테스트 앱은 test 전용 Hilt Application을 사용하며 release에 포함되지 않는다.

## 구조·시험 장치

- `domain`: Android 의존이 없는 Kotlin/JVM 모델·포트·선정/전이/재개 정책. 공유 테스트 대역은 `src/testFixtures`이며 production에 포함하지 않는다.
- `data`: 외부 시스템 어댑터. `domain`만 참조한다. Room schema는 `data/schemas`에 버전별로 보관하며 destructive migration을 쓰지 않는다. `assets/catalog`·`assets/explanations`·`assets/scenes`가 언어 독립 카드·영어 팩·사진 20장이다.
- `app`: Compose·AppCompat, `bootstrap`의 Hilt 조립. UI는 data 어댑터를 참조하지 않는다.
- domain 의존 그래프와 source 경계는 JVM 검사로 보호한다. 실제 Hilt 연결·교체와 화면 렌더링은 instrumented test로 검증한다.
- API 32/33/37 시험 장치는 Gradle `pixelApi32/33/37`로 등록되어 있다. 예: `.\gradlew.bat :app:pixelApi33DebugAndroidTest`. 이는 실행 완료를 뜻하지 않는다.
- API 26은 build-managed device의 API 27 이상 제약 때문에 `scripts/create-api26-device.ps1`로 별도 등록한다. `SignSwipe_API26`을 실행한 뒤 connected test를 사용한다.

버전·TDD·기기별 실제 검증 결과와 미구현 범위는 [Phase 1 보고서](docs/phase-reports/phase-01.md), [Phase 2 보고서](docs/phase-reports/phase-02.md), [Phase 3 보고서](docs/phase-reports/phase-03.md), [Phase 4 보고서](docs/phase-reports/phase-04.md), [Phase 5 보고서](docs/phase-reports/phase-05.md), [Phase 6 보고서](docs/phase-reports/phase-06.md), [Phase 6B 보고서](docs/phase-reports/phase-06b.md), [Phase 7 보고서](docs/phase-reports/phase-07.md), [Phase 8 보고서](docs/phase-reports/phase-08.md), [Phase 9 보고서](docs/phase-reports/phase-09.md), [Phase 10 보고서](docs/phase-reports/phase-10.md), [Phase 10B 보고서](docs/phase-reports/phase-10b.md), [Phase 10C 보고서](docs/phase-reports/phase-10c.md), [Phase 11 보고서](docs/phase-reports/phase-11.md), [Phase 12 보고서](docs/phase-reports/phase-12.md), [Phase 13 보고서](docs/phase-reports/phase-13.md), [Phase 14 보고서](docs/phase-reports/phase-14.md), [Phase 15 보고서](docs/phase-reports/phase-15.md), [Phase 16 보고서](docs/phase-reports/phase-16.md)에 기록한다. HTML 동등성 인수 기준은 [체크리스트](docs/html-parity-checklist.md), 측정값은 [성능 기준선](docs/performance-baseline.md)이다.
