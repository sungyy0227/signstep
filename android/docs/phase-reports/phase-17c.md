# Phase 17C — 사진 촬영 현장 미션·학습일 기록

## 범위와 현재 상태

2026-10-27. T3 코어/HTTP, T4 Android 촬영/결과, T5 Room 기록/달력 연결 구현. Phase 17 독립 감수는 여전히 대기이며, Phase 17D의 새 사진 30장 평가·실제 휴대폰→Worker→JEV 통합·발표 영상은 수행하지 않았다. TalkBack 음성 탐색의 수동 확인도 남아 있다. 자동 접근성 확인을 사람의 사용성 시험으로 대신하지 않는다.

## 구현

- 5개 상황형 미션(카페·빵집·고깃집·약국·한복대여), 영어/일본어 초안과 항목 단위 영어 fallback. 기존 카드 ID·기억 단계·UI 언어 보관 방식 유지.
- FileProvider/외부 카메라 → EXIF 1~8 방향 보정 → 긴 변 1280px 이하·짧은 변 280px 이상·2MiB 이하 JPEG, 메타데이터 제거 → 미리보기/전송 동의 → 고정 HTTPS Worker 주소.
- MATCH/NO_MATCH/INSUFFICIENT와 통신·접근·quota·저장 오류를 분리. 보류는 정답을 공개하지 않고 학습일에도 포함하지 않는다.
- 같은 요청 재시도는 attemptId/정규화 바이트를 유지한다. 서버의 terminal 오류만 새 시도 안내를 제공한다. 저장 재시도는 API를 다시 호출하지 않는다. Retry-After와 실패 상태는 재생성 이후에도 유지한다.
- Room v1→v2 보존 migration, attemptId 중복 방지, 미션 날짜와 기존 학습일 합산. Reset transaction에서 epoch 증가·기록 삭제 후 토큰/사진을 지우며 늦은 응답을 거부한다. 기존 Undo가 미션 기록을 삭제하지 않는다.
- 운영자용 Demo access 입력/삭제, Android Keystore AES/GCM 암호화 보관. 앱에 JEV 키·공유 토큰을 내장하지 않는다. 백업은 기존대로 비활성이다. 이탈/Reset 및 앱 시작 시 오래된 임시 파일 정리.

## 요구사항과 증거

| 범위 | 대표 증거 |
| --- | --- |
| FR-31/32, FM-01/02 | MissionCatalogAdapterTest, MissionEntryTest: 상황형 목록, 오프라인 진입, 질문 중 한국어 정답 비노출 |
| FR-33, FM-03/04 | PhotoNormalizerTest: EXIF 1~8/긴 이미지/메타데이터/크기/손상/경로 이탈; MissionViewModelTest: 촬영 취소/실패 |
| FR-34/35, FM-05~09 | HttpMissionJudgeAdapterTest, WorkerHttpTransportTest: 계약·불일치·오류·취소·timeout; MissionViewModelTest: 동의/중복/재시도/복원/늦은 결과 |
| FR-36, FM-10~12 | MissionStorageTest, MissionMigrationTest, MissionAccessTest: 중복/보류/Reset/날짜/기존 데이터·설정 보존/암호화 |
| SC-14~17, AC-33~40 관련 Android 범위 | MissionEntryTest·MissionLayoutTest, 기존 앱 회귀. 실제 판정 정확도와 실기기 통합 인수는 17D에서 확인 |

## TDD 기록

로그는 Git 제외 `artifacts/phase-17c/`에 있다.

| RED → GREEN | 실제 실패 확인 |
| --- | --- |
| t3-red → t3-green | DTO/미션 팩 7건 |
| t4-red → t4-green | ViewModel 7건 |
| t45-device-red → t45-device-green | 전처리/저장 6건 |
| access-red → access-green | 암호화 접근 보관 1건 |
| ui-red → ui-green | 홈 미션 진입 1건 |
| restoration-red → restoration-green | 복원 시 재압축/재시도 제한 유실 2건 |
| transport-red → final-check | 취소·기한 만료된 대기 요청이 네트워크를 시작하는 문제 2건 |
| cleanup-red → api26-mission-green | 미션 진입 없이 앱 시작 시 오래된 사진 정리 1건 |

마이그레이션·추가 레이아웃 검사는 구현 후 추가한 회귀 방지이며 RED 없음. Gradle 병렬 실행으로 발생한 Windows classes.jar 잠금은 기능 RED가 아니며 이후 직렬 실행했다. 기존 미래 버전 DB 테스트는 v2가 현재 버전이 되어 미래 버전을 v3으로 바꿨다(데이터 보호 조건은 유지).

## 검증 결과

- 전체 `:domain:check :data:check :app:check :app:assembleDebug` 통과 (`final-check.log`). JVM **309개, 실패 0**: domain 110 / data 50 / app 149. 별도의 예상 실패인 감수 release gate 결과를 debug JVM 합계에 섞지 않았다.
- API 26 기존+추가 앱 전체: **79개 실행, 실패 0, 기존 조건부 skip 2** (`api26-full.log`). 같은 실행의 데이터 1실패는 미래 DB 테스트의 버전 가정을 수정했다.
- API 26 데이터 전체 재검사: **41개, 실패 0** (`api26-data-green.log`). 사진 전처리/암호화/migration/저장과 기존 DB 경합·손상 회귀 포함.
- API 26 마지막 UI 보정 및 일본어 200% 추가 검사: **미션 5개, 실패 0** (`api26-mission-green.log`). 앱 전체 검사 이후 수정한 시작 시 정리 경로를 포함한다.
- API 33 데이터 미션: **8개, 실패 0** (`api33-data-green.log`).
- API 33 앱 미션: **5개, 실패 0** (`api33-app-green.log`). 최초 APK 설치 전 에뮬레이터 연결 시간초과는 별도 `api33-install-timeout.log`에 보존했고 코드 변경 없이 재실행하여 통과했다.
- APK secret scan: 로컬 비밀 값 5개와 대조, 일치 항목 **0** (`apk-secret-scan.json`). 키 값 자체는 로그/보고서에 기록하지 않았다.
- 이번 단계에서 과금 JEV 요청을 보내지 않았다. 테스트 대역 기반 HTTP/화면 성공을 실제 사진 정확도 검증으로 주장하지 않는다.

## 검토와 설계 차이

독립 코드 리뷰의 중요 지적 두 건(취소된 큐 요청의 후속 전송, 앱 시작 시 사진 정리 누락)을 실패 테스트로 확인하고 수정했다. timeout/응답 경쟁은 공통 atomic 완료 플래그로 단일 완료를 보장한다.

목록/촬영/결과 Composable은 `MissionScreen.kt` 한 파일에서 별도 함수로 구성했다. HTTP는 고정 endpoint의 HttpURLConnection을 사용해 별도 네트워크 프레임워크 없이 취소·25초 deadline·redirect 금지·응답 크기 제한을 적용했다. API 33 데이터 migration 검증을 위해 data 모듈에도 관리 기기 설정을 추가했다.

## 남은 일

- 17D: 실제 휴대폰 촬영/카메라 제공 앱과 URI 반환, Android→배포 Worker→JEV 세 결과·실제 장애 흐름, 새 30장 이상 점포 분리 평가, 발표 영상.
- TalkBack 실제 음성 탐색·현장 조작 확인. 자동 semantics 검사는 대체 증거가 아니다.
- 일본어/영어 신규 미션 문안 및 UI 독립 감수. CSV는 draft이며 승인·reviewer를 만들지 않았다.
- P18 시험자 5명 관찰 및 전체 인수, P19 최종 설치본·운영 인계.
