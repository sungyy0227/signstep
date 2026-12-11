# Phase 27 — 현장 미션·간판 해석 화면 정리

## 결과와 범위
2026-11-02 발표 자료를 보던 사용자가 간판 해석과 현장 미션 화면이 프로토타입처럼 보인다고 지적했다. 실제 사진을 넣은 시안을 확인한 뒤 "원하는 대로 추가 수정"을 맡겼다. 미션 화면은 시안대로 재구성하고, 간판 해석은 작은 수정만 했다.

- 현장 미션: 선택한 미션을 아이콘·라벨·상황 문장·버튼 두 개(New mission / All missions)가 있는 주황 카드로 바꿨다. 사진 전에는 찾기→촬영→AI 확인 3단계 타일과 촬영 요령을 보여 준다. 사진을 찍은 뒤에는 미션이 한 줄 알림으로 줄어든다. 결과 화면에 찍은 사진과 판정 색 카드를 넣었고, 동작 버튼은 간판 해석처럼 하단 고정 영역으로 옮겼다.
- 공통: 앱 바의 남은 횟수를 글자 버튼에서 아이콘이 있는 연파랑 알약으로 바꿨다. 데모 접근 안내는 본문 가운데 띠에서 하단 동작 위 작은 줄로 옮겼다.
- 사진: 사진 비율대로 높이를 정해 가로 사진에 회색 여백이 생기지 않게 했다. 해석 결과(240dp)와 저장 상세(200dp)는 채워서 자르고, 확인 전 미리보기는 전체를 보여 준다.
- 문자열: `mission_draw`/`mission_pick`을 짧게 바꾸고, `mission_step_find/photo/check`를 4개 언어(draft)에 추가했다. 잘라서 보여 줄 때도 맞도록 `mission_preview` 설명에서 "자르지 않음"을 뺐다.
- 바꾸지 않은 것: ViewModel·Room·서버·모델·과금·저장/삭제·미션 데이터. 결과 화면의 "다른 미션 그리기"는 이제 사진 전 단계 카드에서만 보인다(결과에서는 Try another mission 버튼).

## 요구사항과 검증
- SC-14..17 미션 진입·선택·촬영·결과: MissionEntryTest, MissionLayoutTest(추가 2개: 사진 전 3단계·하단 동작, 정답 결과의 사진·단어·뜻·저장 안내).
- FR-52/53/55..58 해석 결과·저장 상세: InterpretResultLayoutTest, SavedSignsTest, InterpretScreenTest.
- TDD 증거: 새 MissionLayoutTest는 컴파일 대상 구조(MissionActions·새 시그니처)와 함께 작성했다. 먼저 실패를 따로 확인한 RED 기록은 없다. 첫 계측 실행에서 MissionEntryTest 1건이 실패했다(`artifacts/phase-27/connected-first-run.*`). 데모 접근 줄을 스크롤 밖 하단으로 옮긴 의도된 변경 때문이라 시험의 `performScrollTo`만 `assertIsDisplayed`로 바꿨다.

## 실제 실행
- `:domain:check :data:check :app:check :app:assembleDebug :app:bundleDebug`: 성공. JVM domain 119(UP-TO-DATE 결과) / data 82 / app 193, 실패0. lint 성공. 로그 `artifacts/phase-27/check.log`.
- API26 SignSwipe_API26 대상 5개 클래스 13 / 실패0(수정 후). 앱 전체 계측 103 / 실패0 / skip2(기존 조건부: LocaleRecreationTest.osLanguageSettingIsFollowed, RepeatedUsageTest.firstEntryAndSwipesKeepDiskOffTheMainThread). 로그 `connected.log`, `connected-app-all.log`, `connected-app-all/`.
- 설치본·번들 패키지 검사 3 / 실패0. 4언어 370키(+3). `package-report.md`.
- QA APK/AAB와 SHA-256: `artifacts/phase-27/signstep-debug.{apk,aab}`, `sha256.txt`.
- 종료: 에뮬레이터·ADB·Gradle 데몬을 끄고 관련 프로세스 0개를 확인했다.

## 캡처와 발표 자료
새 APK를 API26 에뮬레이터에서 캡처했다(`artifacts/phase-27/{mission,interpret,saved-detail}-v27.png`). 이번 에뮬레이터는 1080×1920 화면에 1080×2400 출력을 레터박스로 보여 주어, 좌우 검은 띠를 잘라 864×1920으로 썼다. 저장 간판 두 건은 Phase 23 실제 응답 DB와 CC0 원본 사진을 에뮬레이터에 넣어 재현했다(새 AI 호출0). 미션 결과 화면은 실제 판정 호출이 필요해 캡처하지 않았다. 데모 토큰을 넣지 않아 남은 횟수는 "…"로, 데모 접근 줄은 보이는 상태다. Claude Slides 발표 자료의 표지·6장(해석)·7장(미션) 화면을 교체했다.

## 추가 보정 (같은 날)
첫 적용 뒤 사용자가 두 가지를 더 요청했다. 간판 해석 시작 화면은 시안 확인 뒤 적용을 승인했다. 미션 화면은 "리워드·포인트 앱 같다"고 해서 더 차분한 대안을 보였으나 거절했고, "지금 화면에서 살짝만"을 골랐다.

- 간판 해석 시작: 예시 사진(168dp, 위쪽 기준 자르기) 아래에 민트 예시 결과 카드를 붙였다. 카드에는 빵집·뜻·단어 2개(빵/집)·주변 문맥 한 줄이 들어간다. 본문은 "Snap one sign to get its words, meaning, and context."로 바꾸고, 요령 세 개를 미션과 같은 타일로 바꿨다. 제목은 28→22sp. 예시 카드의 뜻은 번들 빵집 해설 기반이고, 단어·문맥 문구는 실제 AI 응답이 아닌 고정 예시다. 사진을 못 읽었을 때의 요령 표시(CaptureTips)는 그대로다.
- 미션 리워드 느낌 완화: 셔플→새로고침 아이콘, 단계 타일 번호 제거, 라벨 "Your mission"→"Find this place", 촬영 요령 아이콘 반짝이→눈, 남은 횟수 칩 반짝이→새 `SignIcons.scan`(뷰파인더). 칩 색과 구조는 유지했다.
- 문자열: `interpret_example_{meaning,bread,shop,context}` 4개 추가, `interpret_start_body`·`mission_label` 변경. 4언어 draft, 374키.
- 시험: InterpretScreenTest가 새 본문·예시 카드 내용·요령 타일을 확인하도록 먼저 고쳤다. 다만 에뮬레이터를 끈 상태여서 구현 전 실패(RED) 실행은 하지 않았다.
- 실행: `:domain:check :data:check :app:check :app:assembleDebug :app:bundleDebug :app:makeApkFromBundleForDebug` 성공(app 193·data 82 실패0, lint 성공, `check-2.log`). API26 앱 전체 계측 103 / 실패0 / skip2(`connected-app-all-2/`). 패키지 검사 3 / 실패0, 4언어 374키(`package-2.log`, `package-report.md`).
- 캡처: `artifacts/phase-27/{interpret,mission}-v27b.png`. 첫 캡처에서 예시 사진 위쪽 간판 글자가 잘려, 위쪽 기준 자르기로 고친 뒤 다시 찍었다. 발표 7장(미션) 화면을 교체했다. 발표 6장은 저장 상세 화면이라 그대로다.
- 최종 QA APK/AAB와 SHA-256: `artifacts/phase-27/signstep-debug.{apk,aab}`, `sha256.txt`(앞의 첫 적용 빌드를 덮어씀). 에뮬레이터·ADB·Gradle은 다시 종료했다(관련 프로세스 0).

## 미션 화면 역할별 재배치 (같은 날, 3차)
사용자는 "미션을 푸는 페이지 느낌이 안 난다"고 했고, 이어서 한 카드에 모든 것이 들어간 시안도 어색하다고 했다. 그래서 역할별로 나눈 시안(문제 고르기 → 문제 → 풀기 → 제출)을 보였고, 사용자가 앱 적용을 골랐다. 적용 직전에 두 가지를 더 요청했다. 힌트는 눌러서 여는 버튼임을 분명하게 하고, 답 사진 칸은 조금 낮추는 것이다.

- 위쪽: New mission / All missions 알약(모양 유지)을 노란 카드 밖으로 옮겼다. 결과 화면에서는 숨긴다.
- 노란 카드(문제만): 32dp 아이콘, "Find this place", "In progress" 표시, 상황 문장(21sp 굵게), 마지막 요청 문장(새 `missionDeep` #7A4A08, 대비 4.5:1 이상). 문장 나누기는 `splitMissionPrompt`가 한다. 영어는 마지막 ". ", 일본어는 첫 "。", 중국어는 "，请/，請" 기준이고, 나눌 수 없으면 한 덩어리로 둔다.
- 풀기: "Need a hint?"는 테두리·전구·화살표가 있는 버튼이다. 누르면 그 자리에 간판 첫 글자만 보여 준다(`mission_hint_first`, 미션이 바뀌면 다시 닫힘). 단어 전체는 드러내지 않는다. 답 사진 칸은 점선 184dp이고, 사진을 찍으면 그 자리에 "Your answer photo" 표시가 붙은 사진이 들어간다.
- 제출: 촬영 요령 한 줄을 하단 고정 영역 맨 위로 옮겼다(사진 전에만). 단계 타일과 `mission_step_*` 문자열은 삭제했다.
- 문자열: `mission_in_progress`, `mission_hint`, `mission_hint_first`, `mission_answer_photo`, `mission_answer_body` 추가(4언어 draft). 376키.
- TDD: `MissionPromptTest` 4개를 먼저 써서 RED(함수 없음 컴파일 실패, `red-prompt-split.log`)를 확인했고, 구현 뒤 GREEN(`green-prompt-split.log`)을 확인했다. MissionLayoutTest는 화면 구성 검사로 바꾸고 힌트 공개 시험(첫 글자만, 단어 미노출)을 추가했다.
- 실행: `:domain:check :data:check :app:check :app:assembleDebug` 성공. app 197·data 82, 실패0, lint 성공(`check-3.log`). API26 앱 전체 계측의 첫 실행은 `HtmlParityTest.photoViewerHidesTheScreenUnderneath`에서 Compose 내부 예외("performMeasureAndLayout called during measure layout")로 프로세스가 멈춰 85개에서 끊겼다(`connected-app-all-3-crash.log`). 이 클래스만 다시 돌리면 4·0이었고, 전체 재실행은 104 / 실패0 / skip2(`connected-app-all-4/`)였다. 이번 변경과 무관한 학습 사진 보기 시험의 간헐 실패로 보이며, 원인은 조사하지 않았다. 패키지 검사 3 / 실패0(376키, `package-3.log`).
- 캡처 `mission-v27c.png`(힌트 닫힘), `mission-v27c-hint.png`(힌트 열림). 발표 7장 화면을 교체하고 힌트 항목 한 줄과 노트를 추가했다. 덱이 페이지에서 다시 저장된 최신본을 읽고 그 위에 고쳤다.
- 최종 QA APK/AAB와 SHA-256: `artifacts/phase-27/signstep-debug.{apk,aab}`, `sha256.txt`(덮어씀). 에뮬레이터·ADB·Gradle 종료(0).

## 남은 일과 정책
- 긴 화면에서는 미션 답 사진 칸과 하단 영역 사이에 여백이 조금 남는다.
- `HtmlParityTest.photoViewerHidesTheScreenUnderneath`가 API26에서 한 번 Compose 내부 예외로 멈췄다(재실행 통과). 반복되면 조사가 필요하다.
- 미션 정답 뜻 문장의 두 번째 문장(판정 기준 설명)은 데이터 그대로 둔다.
- 사람 검수는 사용자 결정에 따라 생략하고, 새 일본어·중국어 문구는 draft다. 커밋·푸시·서버 배포·과금 호출·production 서명은 하지 않았다.
