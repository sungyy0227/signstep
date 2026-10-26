# Phase 17B — 현장 미션 JEV 중계 Worker

기준일: 2026-10-27. **서버 구현·로컬 검증·배포·서버 실호출 검증 완료.** Android 연결은 17C, 독립 사진/실기기 검증은 17D다. P17 일본어 독립 감수와 P18 시험자 관찰 gate는 그대로 남아 있다.

## 구현 범위

- `server/`: TypeScript native fetch Worker, 5개 서버 고정 미션, multipart API, baseline JPEG 구조/크기·metadata 검사, JEV 이미지+텍스트 호출, confidence 0.90 보류 정책.
- HMAC 만료 토큰 발급/검증·폐기, JEV/서명/운영 상태 Secret 관리. 운영 비활성·폐기는 일반 코드 재배포로 초기화되지 않는다.
- SQLite Durable Object 원자적 선점·sub 이동 60초 6회/UTC 일 100회·전역 일 500회·동시 3회. 24시간 receipt와 만료 정리. 사진 보관 없음.
- 동일 ID/사진의 완료 요청은 캐시, 다른 payload는 충돌. 서버 중단 후 미확정 요청은 자동 재호출하지 않는다. 저장된 외부 오류는 최종 실패이며 새 평가에는 새 ID가 필요하다.
- 운영 방법·키 교체·중단·폐기·롤백 제한은 [서버 README](../../../server/README.md)에 기록했다.

## 요구와 검증

| 범위 | 증거 | 경계 |
| --- | --- | --- |
| FR-33/34, FM-02/03, AC-34 서버 부분 | policy/judge: 0.899/0.9, 부족한 근거, NaN/누락/범위 밖 값, 모델·선택지·확률 검증, 402/429/timeout | fixture 정책 검증. 일반 정확도를 보장하지 않음 |
| FM-04/05, AC-35 서버 입력 부분 | contract: 알 수 없는 미션/버전, threshold 위조, duplicate 필드, UUID, 2MiB 이미지·3MiB 스트림 상한, 크기/EXIF/종료 손상 | 전체 JPEG entropy 디코딩은 제공자에 위임 |
| FR-36, FM-06/07/10, AC-35/36/38 서버 부분 | access/quota/worker: 서명·변조·만료·폐기·24h, 분/일/전역/동시 경계, 캐시·충돌·중단, 오류 매핑 | Android 저장/Reset/오프라인 UI는 아직 미검증 |
| 비밀/비용 보호 | production 번들 Secret 값 불포함 검사, git 제외, 로그 민감값 부재 테스트, SQLite DO 실배포 | 실제 계정 청구 금액은 대시보드 기준 |
| 재배포 운영 유지 | 배포 후 비활성 503·폐기 토큰 403, 재활성 후 health 정상, 기존 receipt 3개 cache | 운영 Secret 변경 직후 전파 대기를 포함 |

## TDD·실행 결과

증거는 Git 제외 `artifacts/phase-17b/`에 보존한다.

| 실행 | 결과 | 파일 |
| --- | --- | --- |
| 핵심 T1/T2 RED | 43 실패, NOT_IMPLEMENTED 동작 실패. 테스트 실행환경 오류 0 | red.log |
| 첫 GREEN | 43 통과 | green-first.log |
| Worker 통합 추가 | 5개 처음부터 통과. **RED 없음, 회귀 방지** | green.log 초기 실행; 최종 테스트 소스 |
| 독립 검토 보정 RED | 운영 설정 덮어쓰기/캐시 오류 재시도에 3 실패, 기존 5 통과 | review-red.log |
| 최종 전체 GREEN | **6파일·51테스트 통과**, 실패 0 | green-final.log |
| TypeScript | production src typecheck 통과 | typecheck.log |
| Wrangler dry deploy | 통과, 번들 20.43 KiB(gzip 6.70 KiB) | dry-run-final.log |
| 실제 배포 | 기존 korean-sign-study Worker, SQLite DO binding 생성·동작 | deploy.log, deploy-final.log |
| 서버 실제 사진/중복 | 최초 3건+재제출 3건, 실제 JEV 호출 로그 3건 | live-results.json |
| 재배포 후 유지 | 비활성/폐기 유지, 3개 receipt cache | operations-results.json |

초기 workerd의 미래 compatibility_date 거절과 RPC stub 상속 오류는 테스트 환경 준비 오류로 분리했고 최종 RED 증거로 세지 않았다. compatibility_date는 설치된 런타임이 지원하는 2026-10-23으로 고정했다. 포맷 도구가 JSONC에 추가한 trailing comma는 테스트 설정 JSON 파싱과 충돌해 제거하고 포맷 설정에 고정했다.

## 실제 배포 검증

대상: [서버 상태](https://korean-sign-study.vanilla-flappy-bird.workers.dev/health). 기존 Flappy Bird 프로젝트는 변경하지 않았다. 인증 토큰 만료를 사용자 브라우저 승인으로 갱신한 뒤 계정·기존 Worker를 확인했다.

| 기존 파일럿 사진 | 미션 | 실제 결과 | 최초 왕복 |
| --- | --- | --- | --- |
| 프랑세즈과자점/빵 진열 | bakery | MATCH / MATCHED | 1,594 ms |
| 김밥천국 | pharmacy | NO_MATCH / NOT_MATCHED | 906 ms |
| 한복 진열/제작, 대여 근거 없음 | hanbok-rental | INSUFFICIENT / NOT_ENOUGH_EVIDENCE | 1,078 ms |

각 재제출은 `X-Result-Source: cache`, 본문 동일. 최초 6제출에 JEV 실행 로그는 3건이었다. 재배포 후 같은 3요청도 cache로 복구했다. 따라서 중복 비용 방지는 fixture뿐 아니라 배포 경로에서도 확인했다. 제공자 청구 내역 자체를 대조한 것은 아니다.

JEV 입력 **11,352 tokens**, 출력 133 tokens. 공개 입력 요율 $0.042/백만 토큰으로 **$0.000476784** 추산(출력 무료 기준). Cloudflare 비용은 별도이며 실제 청구 플랜·금액을 조회한 결과는 아니다. SQLite DO가 Free에도 제공된다는 공식 문서 확인 및 해당 계정 실배포 성공을 확인했다.

실호출 사진은 이전 파일럿의 다운로드 사진 3장을 재사용했다. 사용자가 실제로 촬영한 사진/새 홀드아웃/Android→Worker 전체 경로 검증을 대체하지 않는다. 사용자에게 표시할 confidence 0.90은 아직 임시 정책이다.

Python 기본 User-Agent의 상태 확인은 Cloudflare 1010으로 차단됐고, 검증 도구 식별자인 `KoreanSignStudy-Validation/1.0`을 명시한 뒤 정상 응답했다. 앱에서의 네트워크 동작은 17C/17D에서 확인한다.

## 검토·남은 일

fresh-context 독립 코드 검토의 중요 지적 2건(재배포 시 운영 설정 초기화, terminal 오류의 retryable 모순)을 RED→GREEN으로 보정했다. 실제 재배포 후 폐기·중단·캐시 유지도 확인했다.

- 다음: 17C Android 미션 목록/카메라 전처리/토큰 입력/API 결과/Room 기록/달력 연결.
- 17D: 새 한국 현장 사진 30장과 사용자 라벨 검토, 고정 정책 홀드아웃 평가, 실제 Android 기기 통합.
- P17 독립 일본어 감수 대기 유지. P18/19 미착수.
- 서버 작업에는 Android 코드 변경·Gradle 재시험을 포함하지 않았다. 기존 미커밋 P17 구현은 보존했다.

데모 접근 토큰은 `server/demo-token.secret`에만 저장했다(Git 제외, 발급 후 24시간). 실제 키·토큰·원본 사진·요청은 커밋하지 않는다.
