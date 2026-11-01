# Phase 23 계획 — 간판 의미 해석기와 Saved Signs

설계: [Phase 23 설계](../specs/2026-11-01-sign-meaning-saved-signs-design.md). 요구: PRD 19절(FR-52~58, IN-11~16, AC-55~62). 진행(2026-11-01): 23A~23E 완료(실기기 제외), 결과는 [Phase 23 보고서](../../../android/docs/phase-reports/phase-23.md) 참조. 커밋 `f5a2eda`(푸시 없음).

- [x] **23A 서버**: `src/interpret.ts`를 `sign-meaning-v1` 스키마·지시문·검증으로 교체, `contract.ts` 요청 파서(버전·언어·해시), `index.ts` 차감 조건 `READ`. 업종 taxonomy·평가 도구 삭제. RED: `interpret.test.ts`(스키마·검증 표·지시문 규칙), `interpret-worker.test.ts`(언어 해시 충돌, READ만 차감, UNREADABLE 미차감, 캐시 재과금 없음, 이전 버전 거절). 커밋 문구 `feat: 간판 의미 해석 서버 계약 sign-meaning-v1`.
- [x] **23B Android data/domain**: 도메인 모델·포트, `HttpSignInterpreterAdapter`, Room v5 `saved_signs`·`MIGRATION_4_5`, `RoomSavedSigns`. RED: `HttpSignInterpreterAdapterTest`, `SchemaExportTest`(v5), 계측 `SavedSignsStoreTest`(재시작 유지·1회 저장·실패 상태 미저장·삭제 시 사진 정리·사진 누락·쓰기 실패·v4→v5 학습 유지·옛 Shops 삭제).
- [x] **23C Android app**: `InterpretViewModel`(언어 고정·자동 저장·저장 재시도·복원), 결과 화면, `SavedSignsViewModel`(해석기·크레딧 미의존), 목록·상세·삭제, My words 전환 이름, 초기화가 Saved Signs를 유지, 미션 촬영 안내. 4언어 문자열(draft). RED: `InterpretViewModelTest`, `SavedSignsViewModelTest`, 계측 `SavedSignsTest`·`InterpretResultLayoutTest`·`SettingsResetTest`.
- [x] **23D 실제 API·배포**: Phase 20 세트에서 10장 스모크(정상·흐림·한국어 없음 포함, 상한 지정), Worker 테스트·타입·dry-run 후 배포, Worker 경유 소수 호출(캐시·차감 확인).
- [x] **23E 회귀·보고서**: JVM 전체 + lint/APK, 서버 전체, API 26 data/app 계측, 패키지 검사. `phase-23.md`, README·AGENTS 갱신.
