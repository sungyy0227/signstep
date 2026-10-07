# 간판 학습 HTML 디자인 구현 계획

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. 사용자의 자율 진행 요청에 따라 현재 대화에서 직접 구현한다.

**Goal:** PRD_SRS.md의 9개 화면을 실제로 탐색하고 스와이프할 수 있는 오프라인 HTML 디자인을 만든다.

**Architecture:** UI와 학습 규칙을 분리한다. 사진·CSS·JS를 빌드 시 index.html에 포함하고, 학습 기록과 세션은 localStorage의 단일 키로 함께 저장한다. 앱의 실제 배포 대신 디자인 검토용 프로토타입을 제공한다.

**Tech Stack:** HTML, CSS, Vanilla JavaScript, Node 내장 테스트, Python 사진 수집.

**Spec:** ../../.. / PRD_SRS.md (저장소 루트)

## Global Constraints

- 영어 앱 문구, 한글 커밋 설명과 영어 접두사.
- 왼쪽 REVIEW, 오른쪽 KNOWN. 뜻 확인 선택, 사진 탭 확대.
- 세션 최대 10개, 복습 24시간/7일, 1회 Undo, 재시작 후 Continue.
- 로그인·백엔드·외부 런타임 라이브러리 없음. 사진 출처와 라이선스 표시.
- HTML 디자인에서 실제 사진의 읽을 수 있는 표현만 사용. 디자인용 콘텐츠 수와 출시용 30개 검수 완료 조건을 구분한다.

## Review Focus

- 저장 실패 시 분류 및 진행이 함께 보존되는가.
- Undo 후 기록·세션·요약이 같은 상태인가.
- 새 세션 교체 취소 및 재시작이 기록을 지우지 않는가.
- 실제 사진 오류 및 좁은 화면에서 주요 동작을 사용할 수 있는가.
- 확대의 터치 입력이 분류와 충돌하지 않는가.

## 파일과 작업

### Task 1: 학습 규칙과 저장

**Files:** src/learning.js, tests/learning.test.cjs

**Interfaces:** 빈 상태 생성, 카드 선정, 세션 생성, 분류, 되돌리기, 제외, 저장에 성공해야 적용되는 commit(state, next, storage).

- [x] 테스트 먼저 작성: 복습 기간 경계·우선순위, 분류/세션 저장, Undo, 저장 실패, 후보 중복 방지.
- [x] `node --test tests/learning.test.cjs`에서 예상 실패 확인.
- [x] 규칙 구현 후 전체 테스트 통과 확인.

### Task 2: 사진과 인터랙티브 화면

**Files:** assets/photos, assets/photo-credits.json, src/content.js, src/styles.css, src/app.js, scripts/build.cjs, index.html

**Interfaces:** Task 1의 순수 규칙을 UI가 호출. 사진 데이터는 빌드에서 HTML에 내장.

- [x] 실제 사진 다운로드 및 원문·출처 확인.
- [x] 모바일 중심 화면 9개, 대화상자, 분류 버튼/드래그, 확대, 기록·복습·설정 구현.
- [x] build 후 사진·폰트·기능이 외부 네트워크 없이 실행되는지 확인.

### Task 3: 검증과 전달

**Files:** README.md, 필요 시 수정된 src 파일

- [x] 규칙 테스트 전체 실행 및 문법·Git 공백 검증.
- [x] 브라우저에서 최초 안내, 양방향 분류, Undo, 완료·복습, 기록·상세·확대, 초기화 및 세션 복구 확인.
- [x] 기본 모바일·좁은 모바일·데스크톱 화면 점검.
- [x] 실행 방법, 콘텐츠 규모와 사진 출처, 프로토타입 제한 기록.
- [x] 코드 리뷰 후 필요한 수정과 재검증을 마치고 `feat: 간판 학습 인터랙티브 HTML 디자인 구현`으로 커밋.
