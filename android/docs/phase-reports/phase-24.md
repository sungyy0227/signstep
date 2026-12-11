# Phase 24 — SignStep 이름·아이콘

기준일: 2026-11-01. 사용자 지정: **SignStep + A/C 통합 2안**. [설계](../../../docs/superpowers/specs/2026-11-01-signstep-branding-design.md)와 [계획](../../../docs/superpowers/plans/2026-11-01-signstep-branding-plan.md)을 따른다.

## 적용

- 4언어 `app_name`·`brand_name`을 SignStep으로 통일. 홈·첫 안내의 기존 한글 장식 대신 선택 아이콘과 이름 표시.
- 원본 `assets/branding/signstep-icon.png`는 생성 시안 `artifacts/branding/icon-candidates-20261101/ac2-card-first.png`와 바이트 일치. `signstep-icon.json`에 원본·출력 SHA 기록.
- mdpi~xxxhdpi PNG 5개, 공용 432px PNG 1개, adaptive icon과 manifest icon/roundIcon 연결. 사용자 선택 이미지를 재생성하지 않고 크기만 변환했다.
- 독립 AI 검토에서 원형 adaptive mask에 간판 끝이 조금 잘릴 수 있음을 발견해 foreground inset을 6dp→10dp로 조정했다. 최종 APK 런처에서 잘리지 않는 것을 AI가 캡처로 확인했다.
- applicationId/namespace `com.koreansignswipe`, DB·학습 데이터·Worker 계약·TTS 유지. HTML 프로토타입과 과거 보고서 이름은 이력으로 남긴다.
- 번역 CSV는 4개 UI 파일 해시만 갱신, draft·빈 감수자 유지. 사람 검수 생략은 사용자 결정이며 승인으로 바꾸지 않는다.

## 검증과 범위

기록은 `artifacts/phase-24/`에 있다. 자산·표시 변경이므로 새 구현 대응 테스트를 추가하지 않았다(RED 없음, 기존 회귀 사용).

| 확인 | 결과·증거 |
| --- | --- |
| 전체 JVM·lint·APK/AAB | `build.log` 성공. domain119·data82는 Gradle UP-TO-DATE, app185 현재 실행·실패0. 합계386·0 결과는 `jvm-summary.json`. 과거 의도된 release draft 차단 결과는 debug 집계에서 제외 |
| inset 보정 후 최종 빌드 | `build-final.log`: `:app:check :app:assembleDebug :app:bundleDebug :app:makeApkFromBundleForDebug` 성공. app185 재실행·실패0, lint 완료 |
| 설치본·AAB 검사 | `package-report.md`: 3·0, 4언어·30단어/사진/음원 SHA·키 미포함·언어분할 없음 |
| 이름·아이콘 패키지 검사 | `branding-verification.json`: 컴파일된 4언어 SignStep, package ID 유지, 원본 일치, APK 안 PNG 6개 디코딩 픽셀·크기 일치, adaptive foreground XML 확인 |
| API26 화면 | 최종 APK를 기존 데이터 삭제 없이 덮어 설치. 런처 `launcher.png/xml`과 홈 `home.png/xml`, 첫 안내 `onboarding.png`에서 새 이름·마크 확인. 캡처 검토는 AI이며 사람 검사 아님 |
| 종료 | `process-shutdown.json`: 에뮬레이터·ADB·Gradle·Kotlin 관련 프로세스0 |

새 계측 테스트 전체나 실제 AI 호출·서버 배포는 수행하지 않았다. 이번 변경은 브랜딩만 다루며 Phase23의 실기기 전체 흐름 및 AI 정확도 평가 미검증 범위는 그대로다.

## 산출물

- APK: `artifacts/phase-24/signstep-debug.apk` — SHA256 `ff1ba837f918b2f32385ae040b0dc16f4a94910c1f99637d0f623eeac2d21515`.
- AAB: `artifacts/phase-24/signstep-debug.aab` — SHA256 `b61bff31c56771a74baa9d658cd6b4ca7cd808aca901e2f803d3be23d16ab3f5`.
- debug QA 용도이며 production 서명·Play 업로드·커밋·푸시는 하지 않았다.
