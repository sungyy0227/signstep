# 성능·자원 기준선 (Phase 15)

기준일 2026-10-26. QLT-06/07·AUD-12·GST-12·NFR-08의 첫 기준선이다. 이후 Phase는 같은 방법으로 다시 재서 이 값과 비교한다.

## 측정 조건과 한계

| 항목 | 값 |
| --- | --- |
| 기기 | 에뮬레이터 `SignSwipe_API37`(Pixel 2 프로필, 1080×1920, 420dpi, RAM 2 GB, Android 17, x86_64) |
| 빌드 | debug APK(디버그 가능, R8 없음). 배포 빌드보다 느리다 |
| 도구 | `am start -W`, `dumpsys gfxinfo`·`meminfo`, 계측 테스트 `RepeatedUsageTest`(로그 태그 `SignSwipePerf`), StrictMode |

**실기기 측정이 아니다.** 에뮬레이터의 GPU·프레임 시간은 호스트 PC 부하에 따라 크게 흔들린다(같은 빌드 3회에서 jank 24~44%). 프레임 수치는 비교용 참고값이며, 실기기 기준 프레임 목표의 통과 여부를 뜻하지 않는다. 실기기 측정은 P18 인수 매트릭스로 넘긴다.

## 결과

| 측정 | 방법 | 결과 | 판정 |
| --- | --- | --- | --- |
| 콜드 스타트 | 앱 데이터 삭제 후 `force-stop` → `am start -W` 6회, 첫 안내 화면 | TotalTime 1,507~1,762 ms(중앙값 약 1,570 ms) | 기록(목표 없음) |
| 첫 진입·스와이프의 메인 스레드 디스크 접근 | StrictMode(디스크 읽기·쓰기) 리스너, 앱 코드가 가장 안쪽인 위반만 집계 — `RepeatedUsageTest.firstEntryAndSwipesKeepDiskOffTheMainThread` | 0건(안내 → 세션 시작 → 사진 확대 → 10장 왼쪽 스와이프·듣기·정답 확인 → 결과 → My words) | 통과 |
| 사진 100회 열기·확대·닫기 | `repeatPhotoVoiceCyclesReleaseResources`, 10회 예열 뒤 Java+네이티브 힙 증가 | 약 0.7 MB 증가 | 통과(한도 12 MB) |
| 카드 100장 판단 | 같은 테스트, Food 세트 10회 × 스와이프 10장 | 증가 약 0.15 MB, revision 110 = 시작 10 + 판단 100(중복 저장 0), 이력 100행 | 통과 |
| 듣기/정지 100회 | 같은 테스트, 설정의 커피 미리듣기 | 증가 없음(−0.1 MB), 재생 스레드 1개 | 통과 |
| 확대 중 재생성 | `zoomedPhotoSurvivesRecreationWithoutBitmapState` | 저장 상태 Bundle 2,276 bytes, 같은 카드·150% 복원, 저장 0회 | 통과(한도 64 KB) |
| 다음 사진 첫 프레임 | `nextPhotoIsShownInTheFirstFrame` | 카드가 앞으로 오는 프레임에 그 카드의 사진이 그려짐 | 통과(수정 전 실패) |
| 스와이프 프레임 | 세션 시작 후 `input swipe` 10회, `gfxinfo` 3회 | 캐시 적용 빌드: jank 24.8~41.2%, 50/90/99퍼센타일 22~29/40~48/57~93 ms. 캐시 전 빌드: jank 26.8~43.7%, 21~30/34~44/53~61 ms | 차이 없음(에뮬레이터 잡음 범위) |
| 학습 중 메모리 | 10장 스와이프 직후 `meminfo` | PSS 약 121~126 MB(Java 힙 약 21 MB, 네이티브 힙 약 38~43 MB) | 기록 |

## 이번 Phase에서 고친 자원 문제

1. **재생기 해제**: 재생기(ExoPlayer)와 재생 스레드가 첫 듣기 뒤 앱이 끝날 때까지 남아 있었다. 계측 테스트 전체 실행에서 재생 스레드가 7개까지 쌓여 드러났다. 이제 앱을 떠날 때(`StopReason.BACKGROUND`) 재생기를 해제하고, 다음 듣기에서 새로 만든다(`AudioDecodeTest.backgroundStopReleasesThePlayer`).
2. **사진 캐시**: 카드가 넘어갈 때마다 덱의 사진 3장을 다시 디코딩했고, 앞으로 온 카드는 잠깐 이전 카드의 사진을 보이다가 비었다가 제 사진을 보였다. 축소 사진(1/2 크기)을 최대 12 MB까지 기억해, 뒤에 그려져 있던 사진이 앞으로 오면 바로 보인다. 원본 크기(확대 화면) 사진은 기억하지 않는다.

## 다시 재는 방법

```powershell
# android/ 에서. 기기 하나만 연결한다.
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.koreansignswipe.stability.RepeatedUsageTest"
adb logcat -d -s SignSwipePerf
adb shell am force-stop com.koreansignswipe; adb shell am start -W -n com.koreansignswipe/.bootstrap.MainActivity
adb shell dumpsys gfxinfo com.koreansignswipe reset   # 스와이프 10회 뒤
adb shell dumpsys gfxinfo com.koreansignswipe
adb shell dumpsys meminfo com.koreansignswipe
```
