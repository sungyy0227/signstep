# Phase 26 — 간판 의미 상세 화면 정리

## 결과와 범위
2026-11-02 발표 자료 캡처 중 사용자가 Saved sign 화면이 프로토타입처럼 보인다고 지적하고 **앱 화면 수정 후 PPT 반영**을 선택했다. 저장 상세 사진을 260→200dp로 줄이고, 공유 SignMeaning 표시를 민트색 원문·의미 요약 / 단어별 카드 / 보조 문맥 영역 / AI·언어 안내로 정리했다. 일반적인 Korean sign 배지는 제거했다. 긴 단어와 Name 표시는 FlowRow에서 줄바꿈한다. 설명·원문 데이터, 다국어 문자열, 서버·모델·프롬프트·과금·Room·저장/삭제 동작은 유지한다.

## 요구사항과 검증
- FR-52/53/57: 공통 결과 표시·일본어 320dp/200%·다른 해석 언어 안내. InterpretResultLayoutTest.
- FR-55/56/58: Saved Signs 상세·뒤로·단독 삭제·사진 누락·학습 초기화 유지. SavedSignsTest.
- 홈에서 해석 기능 진입과 안내. InterpretScreenTest.
- 순수 가역적 시각 변경으로 새 동작/미러링 테스트를 추가하지 않았다. RED 없음, 기존 시험으로 회귀 확인.

## 실제 실행
- `:app:check :app:assembleDebug`: 성공. app 단위 193 / 실패0 / 오류0, lint 성공. domain/data/서버 전체 검사를 새로 실행했다고 주장하지 않는다.
- API26 SignSwipe_API26, 1080×2400: 위 3개 클래스 총6 / 실패0 / 오류0 / skip0. 일본어 200%와 320dp 포함.
- `:app:bundleDebug :app:makeApkFromBundleForDebug`: 성공.
- 설치된 APK+bundle 패키지 검사3 / 실패0. 30단어·사진·음원 SHA, 4언어367키, 비밀·테스트 fixture 미포함, 언어 split 꺼짐.
- 계측 종료 때 앱이 제거되어 정상 QA APK를 다시 설치한 뒤 설치본 검사를 수행했다.
- 로그: `artifacts/presentation-signstep/build/app-check.log`, `interpret-connected.log`, `bundle.log`; 패키지 검사와 APK/AAB SHA는 `artifacts/phase-26/`.

## 캡처와 발표 자료
현재 APK를 API26 에뮬레이터에서 직접 캡처하고 12페이지 발표 자료의8페이지에 교체했다. 실제 휴대폰 촬영 영상은 아니다. 저장 기록 두 건은 기존 Phase23 실제 API 응답을 에뮬레이터에 재현했다(새 AI 호출0). 원래 사진은 CC0이며 출처는 `artifacts/presentation-signstep/capture-sources.md`.

## 남은 일과 정책
실제 휴대폰 동영상은 사용자 촬영 대기(발표9페이지 자리와60초 순서 제공). 독립 사람 검수는 사용자 결정에 따라 생략이며 번역 metadata는 draft 유지. 커밋·푸시·서버 배포·production 서명 없음. 종료 상태는 artifacts/phase-26/process-cleanup.json 참조.
