# 알려진 문제 (Phase 19 기준)

기준일 2026-10-28. 앱 결함으로 확인되어 아직 고치지 않은 항목은 없다. 아래는 시험 환경의 제약, 사람 확인이 필요한 미검증 범위, 의도한 제한이다. 고친 결함은 각 Phase 보고서에 있다.

## 시험 환경

| 문제 | 영향 | 우회·다음 조치 |
| --- | --- | --- |
| API 37에서 `LocaleRecreationTest.photoViewerAndSummaryUndoSurviveTheChange`가 가끔 끝나지 않는다. 메인 스레드가 Espresso 유휴 확인(Android 17 `TestLooperManager`)에서 돈다 | API 37 계측 실행이 멈출 수 있다. 실제 앱은 8회 반복해도 정상이었다(P16) | 멈추면 `timeout`으로 끊고 API 33에서 확인한다. Espresso가 갱신되면 다시 본다 |
| Android 11 미만에서는 계측 테스트의 shell 사용자가 Wi-Fi·데이터를 끌 수 없다 | API 26에서 `OfflineLanguageTest`가 네트워크를 못 끄면 건너뛴다(assume) | 호스트에서 `adb root` 후 `svc wifi/data disable`로 끄고 실행한다. API 33은 테스트가 비행기 모드를 직접 켠다 |
| 글자 크기·화면 밀도를 바꾼 직후에는 런처가 다시 그려져, 바로 다음 테스트의 Activity 실행이 45초 제한에 걸릴 수 있다 | P18 첫 실행에서 2개가 실행 실패로 끝났다 | `LargeTextNarrowScreen`이 되돌린 뒤 3초 기다린다 |
| StrictMode 검사(`firstEntryAndSwipesKeepDiskOffTheMainThread`)는 API 28 미만에서 건너뛴다 | API 26만 돌리면 메인 스레드 디스크 접근을 놓친다. P18에서 17C의 결함을 API 33에서 처음 잡았다 | 회귀 때 API 33 관리 기기 실행을 빼지 않는다 |
| 상태 표시줄 시계가 200% 글자에서 잘린다 | 시스템 UI라 앱과 무관하다 | 없음 |

## 사람 확인이 필요한 미검증 범위

| 범위 | 현재 | 필요한 것 |
| --- | --- | --- |
| 일본어 문안(UI 237개, 해설 20, 퀴즈 40, 미션 5) | 기계 생성 draft. release 빌드가 막힌다 | 독립 감수와 `localization-review.csv` 승인 기록 |
| 실제 휴대폰 촬영 → 배포 Worker → JEV | 에뮬레이터와 인터넷 사진으로만 검증 | 휴대폰 실기기 영상, 임시 사진 삭제 확인 |
| TalkBack 음성 탐색 | semantics 트리 검사(답 미노출, 이름·상태)만 자동화 | 실제 TalkBack으로 질문·정답·미션 결과를 들어 보는 확인 |
| 시험자 5명 관찰 | 참여자 미확보 | [관찰 기록](user-observation.md) |

## 현장 미션 판정의 한계

- 임계값 0.70은 인터넷 사진 dev 40장으로 정했고 holdout 37장에서 합격선(정상 승인 80%)에 딱 맞았다(12/15). 실제 촬영 사진에서는 달라질 수 있다.
- 고깃집 미션이 가장 약하다. 메뉴 글자로만 알 수 있는 외관, 식육식당은 보류되기 쉽다. 정육점 외관은 오답이 아니라 근거 부족으로 판정됐다.
- 라벨은 사람 승인이 아니라 사용자 요청에 따른 Codex 비전 검토다. 상세는 [검증 기록](field-mission-validation.md).

## 의도한 제한

- debug 빌드에는 의사 언어(en-XA, ar-XB) 리소스가 들어 있다(LOC-19 화면 점검용). 앱 언어 목록에는 없고 release에는 포함되지 않는다.
- Media3가 매니페스트에 넣는 `ACCESS_NETWORK_STATE`·`WAKE_LOCK`은 앱 매니페스트에서 제거했다(로컬 음원만 재생). 권한은 INTERNET(현장 미션)과 AndroidX 내부 권한뿐이다. 그래서 계측 테스트는 네트워크 상태를 `dumpsys connectivity`로 읽는다.
- 데모 접근 토큰은 사용자가 앱에 직접 입력한다. APK에 토큰이나 키가 들어 있지 않다.
- git remote가 설정되어 있지 않아 브랜치 `codex/android-phase-1`을 푸시하지 않았다.
