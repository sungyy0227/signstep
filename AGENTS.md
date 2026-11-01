# 작업 인계 (Codex·Claude 공통)

## 발표용 완료 기준 변경 — 사용자 검수 생략 (2026-10-28)

사용자가 발표용 앱이므로 사용자 검수를 생략하기로 명시했다. 발표용 완료 판단에서 외부 시험자5명 관찰·독립 문안 감수·별도 사람 수동 검수를 필수 gate로 요구하지 않는다. 이 결정은 과거 문서의 사람 gate가 발표용 완료를 막는다는 지침보다 우선한다. 미수행 검수는 사용자 결정에 따른 생략으로 기록하며, 승인/통과/실제 사람 검토로 바꾸지 않는다. 번역 metadata와 CSV는 draft를 유지한다. 자동 회귀·30개 자산 완결·최종 APK 검사는 유지한다. 실제 디바이스 시연 동영상은 수업 평가 항목으로 별도 준비가 필요하다. production 서명/Play 출시 범위는 추가되지 않았다.


이 저장소에서 이어서 작업하는 에이전트는 이 파일부터 읽는다. 사용자와의 대화·질문·보고는 **한국어로만** 한다.

## 프로젝트

한글을 대략 읽는 한국 방문자를 위한 간판 암기 앱 **Korean Sign Swipe**. 루트의 `index.html`(+`src/`)은 영어 HTML 프로토타입이고, 실제 개발 대상은 `android/`의 Kotlin Android 앱이다.

읽는 순서:

1. [PRD·SRS](PRD_SRS.md) — 요구사항(FR/SC/DG/ER/EM/NFR/AC/AP). 최종 기준이다.
2. [구현 설계서](docs/superpowers/specs/2026-10-20-android-implementation-design.md) — 경량 헥사고날·생성자 DI·TDD, 요구 ID(LOC/AUD/UND/QUIZ 등)와 테스트 케이스.
3. [구현 계획서](docs/superpowers/plans/2026-10-20-android-implementation-plan.md) — Phase 1~19, Phase별 Files/Interfaces/RED/GREEN/커밋 문구. 체크박스가 진행 상태다.
4. [Android README](android/README.md) — 실행법·구조·시험 장치.
5. [Phase 보고서](android/docs/phase-reports/) — Phase마다 한 개. 가장 최근 것은 [Phase 18](android/docs/phase-reports/phase-18.md)(자동 부분, 사람 gate Blocked)이며 [Phase 17D](android/docs/phase-reports/phase-17d.md)는 실기기 검증이 남았고 [Phase 17](android/docs/phase-reports/phase-17.md)은 감수 대기다.

## 최신 작업 — Phase 23 간판 의미 해석기·Saved Signs (2026-11-01)

사용자 지시로 업종 분류 해석기를 한국어 간판 의미 해석기(`sign-meaning-v1`: 원문·4언어 의미·표현·문맥, READ/UNREADABLE/NO_KOREAN, READ만 차감)로 바꾸고, READ 결과를 사진과 함께 Room v5 `saved_signs`·`files/signs`에 자동 저장한다. My words는 Learning Words / Saved Signs이며 저장 기록 열람·삭제는 AI·크레딧 없이 오프라인으로 된다. 사용자 결정: 옛 Shops 기록 v5에서 삭제, 학습 초기화는 Saved Signs 유지, 실제 API 10장 스모크 후 배포, Phase 21·22 기준 커밋 `ed94bcb`(푸시 없음). Worker 배포 `316950e0-eff6-4158-aead-8d60b922cb7f`. 서버 181·0, JVM 386·0+lint/APK, API26 data 51·0·app 97(시험 문구 1건 보정 후 해석 6·0), 패키지 3·0. QA APK/AAB는 `artifacts/phase-23/`. 기기 결과·남은 일은 [Phase 23 보고서](android/docs/phase-reports/phase-23.md). Phase 23 커밋 `f5a2eda`(푸시 없음). 아래 Phase 20의 업종·Shops 서술은 이력이다.

## 최신 작업 — Phase 22 완료 (2026-10-29)

선택 C(`gemini-3.8-flash-lite-tts`, `ko-kr-concierge-5`) 음원30개를 전부 생성·Android에 적용했다. 기존8개 재사용, 새22개는5묶음+경계불확실5단어 개별복구(총10 HTTP). 음원/사진/단어 각30, 3분류각10, 4언어해설각30·문제각60. 무손실 분리 출처·SHA·파형·정답미주입 전체30단어 전사 일치. Node107·0, JVM386·0+lint/APK/AAB, API26 data49·0(선택C30으로60재생), 설정/Listen/오프라인 일본어4·0. 설정 시험의DB커밋/화면갱신 경쟁은UI선택도 기다리도록시험만보정했다. 설치본/번들패키지3검사통과. APK/AAB·해시는 `artifacts/phase-22/packages-final-20261029.json`, 사진·음성갤러리는 `artifacts/phase-22/review.html`. C22재개자동화 c-22는완료로삭제. 사용자요청으로추가작업을멈추고에뮬레이터/ADB/Gradle/Kotlin을종료한다. 커밋/푸시/서버배포/production서명없음. 발표용수동검수생략정책과draft는유지한다. 앱이름/아이콘은별도미확정이다. 아래20개/두화자·과거사람gate문장은이력이다.

## 현재 상태 (2026-10-28)

- Phase 1~16 완료. 마지막 커밋은 브랜치 `codex/android-phase-1`의 Phase 17B Worker(`5596ee8`)다. 아직 `main`에 병합하거나 푸시하지 않았다.
- Phase 17 코드·일본어 초안·기술 검증 작업은 [Phase 17 보고서](android/docs/phase-reports/phase-17.md)에 기록했다. **독립 감수 대기로 Phase 미완료**이며 이번 변경은 아직 커밋하지 않았다.
- 남은 Phase: **17(감수 대기) + 17C 수동 접근성 확인 → 17D(판정·통합 검증) → 18(전체 인수·접근성) → 19(보정·인계)**. 17B 서버 완료, 17C Android 구현·자동 검증 완료. 17D는 평가 runner(`server/tools/evaluate.ts`, 서버 테스트 81·0)와 인터넷 사진 세트 초안(`artifacts/phase-17d/set/`, 77장·holdout 37장 외관, AI 라벨 초안+Codex AI 1·2차 의견 반영, 사람 승인 아님)을 준비했다. 고깃집 미션은 "테이블에서 굽는 한국식 고깃집"으로 서버·앱 문안을 맞췄고 배포 Worker는 재배포 전이다. 라벨은 2026-10-28 사용자 요청에 따른 Codex 비전 검토로 확정·기록했다(`labelReview.method=ai-vision-by-user-request`, 사람 승인 아님, 서버 테스트 87·0). 2026-10-28 과금 평가 완료: dev로 임계값 0.70 확정, holdout 합격(오답 승인 0, 정상 12/15, 보류 11/11). Worker 재배포(b3f52fe7). 회귀 JVM 309·0, API 26 data 41·0/app 79·0. 커밋 2fff577·147ff78(git remote 없음, 푸시 미수행). 남은 것: 실기기 통합·TalkBack(사용자 휴대폰 필요), P17 사람 감수, P18(사용자가 진입 허용, 사람 gate는 Blocked).
- 2026-10-28 사용자 요청("사람이 해야 할 것은 빼고 18·19 진행")으로 P18 자동·기기 부분 완료: 인수 테스트 5개(`app/src/androidTest/.../acceptance/`), [인수 매트릭스](android/docs/acceptance-matrix.md) Passed 35·Blocked 5·Failed 0, [관찰 기록](android/docs/user-observation.md)(참여자 0명). 결함 1건(`EncryptedMissionAccess` 메인 스레드 디스크, API 33 StrictMode) 수정. 회귀 JVM 309·0, API 26 data 41·0/app 83·0(건너뜀 2), API 33 acceptance 5·0. debug에 의사 언어(en-XA/ar-XB) 켬. API 26 오프라인 테스트는 호스트에서 `adb root` 후 `svc wifi/data disable`로 네트워크를 끊어야 돈다.
- 같은 날 P19 기술 부분 완료: `android/tools/verify-package.ps1`(설치된 APK·bundle 산출물 검사), AAB 언어 split 끔, Media3 권한 2개 제거, QA APK/AAB와 SHA-256은 `artifacts/phase-19/`. 최종 회귀 JVM 309·0, API 26 data 41·0/app 84·0(건너뜀 2), API 33 app 84·0. 인계는 [handover](android/docs/handover.md)·[known-issues](android/docs/known-issues.md). **남은 것은 사람 gate 세 가지뿐이다**: P17 일본어 감수, 실기기 통합·TalkBack, 시험자 5명 관찰. 그 전에는 프로젝트 완료를 선언하지 않는다.
- 2026-10-28 사용자 요청으로 **Phase 20 AI 간판 의미 해석기** 추가([설계](docs/superpowers/specs/2026-10-28-sign-interpreter-design.md), [계획](docs/superpowers/plans/2026-10-28-sign-interpreter-plan.md), [보고서](android/docs/phase-reports/phase-20.md), PRD 16절). 업종 7·설명 17의 `shop-taxonomy-v1`(서버 `server/src/taxonomy.json`이 원천, 앱 `assets/interpret/{en,ja}.json`과 JVM 계약 테스트). Worker `/v1/signs/interpret` → OpenAI `gpt-6.1-terra`(Secret `OPENAI_API_KEY`, 쿼터 `interpret-v1`), 배포 버전 a0684ca4. 실제 API 평가 57장(라벨 AI 초안, 사람 승인 아님): 상세 14/14, 일반 유지 21/21, 미지원 11/11, 여러 가게 사진 약점, 중앙값 1.8초, 호출당 약 $0.003. 남은 것: 실기기, 일본어 감수, 평가 라벨 사람 검토, 결제·이용권 등은 사용자 결정 전이라 만들지 않는다. 같은 날 이어서 디자인 정리(B안 선명한 파랑, 기능 색·아이콘, 홈 반반 타일, 퀴즈 위치, 복습 빈 상태 안내)를 했다. 마지막 커밋은 `e691291`이고 회귀는 JVM 334·0, API 26 app 92·0이다. 같은 날 사용자 요청으로 해석 결과 보관(FR-42)을 추가했다: 업종 결과를 사진과 함께 Room v3 `shop_interpretations`·`files/shops`에 자동 보관하고 My words의 Words/Shops 전환에서 목록·상세·삭제, 초기화 시 전체 삭제.
- 일본어 UI 문자열(`android/app/src/main/res/values-ja/strings.xml`)은 **미감수 초안**이다. 승인으로 바꾸지 않는다.
- 카테고리·지역·뜻·맥락의 일본어(`explanations/ja.json`)와 일본어 퀴즈 40문장은 초안으로 번들에 들어 있다. 손상된 해설만 영어 항목 전체 fallback이며 안내를 표시한다.

## Phase 21 기술 구현·배포 완료 (2026-10-28)

[계획](docs/superpowers/plans/2026-10-28-ai-scan-credits-plan.md)의 21A~H를 구현했다. 공유 일일무료3회(KST)·광고보상 장부, 설치별 식별, 5초 데모 광고, Room v4 미션 셔플 덱·현재미션 복원, en/ja/zh-CN/zh-TW 화면·콘텐츠(draft). Worker 배포 `50e578c0-f672-4cbb-bb1a-522c9b1c58ec`(ADS_MODE=demo), 실제24HTTP/AI6호출 검증. 최신 JVM370·0, 서버171·0, lint/debug APK·AAB 및 4언어 패키지 검사 통과. API26 전체 data48·0, app95·0(조건부skip2); 마지막 표시순서 수정 후 관련 UI/언어 계측15·0(skip1)도 확인했다. 캡처12장은 `artifacts/phase-21/21H/screenshots.html`, QA APK/AAB는 같은 폴더에 SHA-256과 보관. 커밋·푸시는 하지 않았다. [보고서](android/docs/phase-reports/phase-21.md), [이전 인계](CODEX_HANDOFF_PHASE21.md).

기술 단계는 H까지 진행했지만 사람 일본어·중국어 감수, 실제 휴대폰·TalkBack, 시험자5명 관찰, Phase20 라벨 사람검토는 남았다. 실제 광고SDK/결제는 범위 밖이다. 사람 확인을 완료로 바꾸거나 프로젝트 전체 완료라고 선언하지 않는다.

## 이전 기술 작업: Phase 17D 판정·실기기 검증

Claude 재개용 상세 인계: [CLAUDE_HANDOFF_PHASE17D.md](CLAUDE_HANDOFF_PHASE17D.md). 현재 미커밋 작업 보존, 17D 순서·평가 기준·토큰 갱신·검증 명령을 정리했다.

[현장 미션 설계](docs/superpowers/specs/2026-10-27-field-mission-design.md)와 [17B~D 계획](docs/superpowers/plans/2026-10-27-field-mission-plan.md)을 읽는다. 2026-10-27 Phase 17B 서버 구현·배포 완료. [17B 보고서](android/docs/phase-reports/phase-17b.md): 로컬 51테스트/타입 검사 통과, 실제 사진 3결과·중복 캐시·재배포 후 폐기/비활성 유지 확인. 운영법은 [server/README](server/README.md). 17C Android 촬영/전처리/결과/Room v2/달력 연결은 구현·자동 검증했다([17C 보고서](android/docs/phase-reports/phase-17c.md)). 수동 TalkBack 확인은 남아 있으며 다음 17D 실기기 시험 때 함께 확인한다. 기존 P17 변경과 17C는 작업 디렉터리에 보존되어 있다. 신뢰도 0.9는 임시값이다. 감수 대기 중 기술 작업은 가능하지만 P18은 P17 감수와 P17B~D 완료 뒤 진입한다.

## 병행 대기: Phase 17 독립 감수

계획서의 "Phase 17" 절을 그대로 따른다. 코드 구현과 자동 검증은 이번 작업에서 진행했으므로 보고서·현재 diff부터 확인하고 재구현하지 않는다. [감수 인계](android/docs/localization-review.md)·CSV의 실제 승인 기록이 남은 gate다. 아래는 원래 범위다:

- 만들 것: `android/data/src/main/assets/explanations/ja.json`, `ExplanationResolver`·`EditorialValidator`와 테스트, `android/docs/localization-review.csv`.
- RED 먼저: `missingJapaneseContextFallsBackWholeItem`, `bothPacksMissingKeepsPendingAndShowsError`, `draftCannotShip`, `newLanguageDoesNotChangeLearningSchema`(LOC-09~15/17/18/20·UI-12·QLT-04).
- 20개 표현의 en/ja 의미·맥락·분류·지역, 퀴즈 문제 문장(ja)을 문화에 맞게 쓴다. 김밥·국수·소품샵·한복대여 등을 단어별로 직역하지 않는다.
- **완료 gate**: 사람의 독립 감수(승인·날짜·reviewer·source revision)가 있어야 완료다. 감수자가 없으면 draft로 두고 보고서에 "Phase 미완료/감수 대기"로 적는다. 기계 생성 초안이나 영어 fallback만으로 일본어 완료를 주장하지 않는다.
- P18은 시험자 5명(영어·일본어 각 2명 이상) 관찰이 gate다. 참여자를 못 구하면 숨기지 말고 미완료로 기록한다.

## 작업 방식 (지금까지의 규칙)

- **TDD**: RED(실패 확인) → 구현 → GREEN. 실행 로그는 저장소 루트 `artifacts/phase-NN/`에 남긴다(git 제외). 처음부터 통과한 테스트는 "RED 없음, 회귀 방지"로 정직하게 적는다.
- **Phase 보고서**: `android/docs/phase-reports/phase-NN.md`에 완료한 것, 요구 ID↔테스트, TDD 증거, 실행 결과(기기·테스트 수·실패), 계획과의 차이, 남은 일을 적는다. 형식은 [Phase 16 보고서](android/docs/phase-reports/phase-16.md)를 따른다. 끝나면 계획서 체크박스, 계획서 머리말의 진행 문장, `android/README.md`의 구현 범위·보고서 링크를 갱신한다.
- **커밋**: 한국어 Conventional Commits(`feat:`/`fix:`/`test:`/`docs:`/`chore:`). 계획서에 커밋 문구가 있으면 그것을 쓴다. 사용자가 요청할 때만 커밋·푸시한다.
- 줄 끝은 CRLF 파일이 많다. 기존 파일의 줄 끝을 유지한다.
- 앱 언어는 플랫폼(앱별 언어)만 보관한다. 학습 DB·선호 테이블에 언어를 넣지 않는다.
- production 서명·Play 업로드는 하지 않는다.

## 실행·검증

`android/`에서 (Windows):

```powershell
.\gradlew.bat :domain:check :data:check :app:check :app:assembleDebug
.\gradlew.bat :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest
.\gradlew.bat :app:pixelApi33DebugAndroidTest
```

- P16 결과: JVM 275·0, API 26 data 32·0 / app 72·0(건너뜀 2), API 32·33 LocaleRecreationTest 5·0.
- P17 결과(2026-10-27): JVM 291·0, API 26 전체 data 32·0 / app 74·0(건너뜀 2). 보정 후 자산 1·0 / 관련 app 14·0(건너뜀 1). release 감수 gate는 draft라 의도대로 차단. 상세 로그·실행 시점은 Phase 17 보고서 참조.
- 에뮬레이터는 한 번에 하나만 띄운다. AVD `SignSwipe_API26`, `SignSwipe_API37`. API 32/33은 Gradle 관리 기기 `pixelApi32/33`이다.
- 특정 클래스만: `-Pandroid.testInstrumentationRunnerArguments.class=com.koreansignswipe.locale.LocaleRecreationTest`.

## 알려진 함정

- **API 37 Espresso 멈춤**: `LocaleRecreationTest.photoViewerAndSummaryUndoSurviveTheChange`가 API 37에서 가끔 끝나지 않는다. 메인 스레드가 Espresso 유휴 확인(`TestLooperManager`, Android 17 `nextDeliQueue`)에서 돈다. 앱 결함이 아니다(실제 앱 8회 반복 정상). 실행이 멈추면 `timeout`으로 끊고 API 33에서 확인한다. 2026-10-28 조사 결과 Compose·장벽·AsyncTask는 원인이 아니며 우회 4가지(Espresso 3.8.0-alpha01 포함)가 모두 실패했다([known-issues](android/docs/known-issues.md)). 같은 우회를 반복하지 않는다.
- `uiAutomation.executeShellCommand`는 셸을 거치지 않는다. `''` 같은 따옴표는 글자 그대로 전달된다(`--locales ''`가 `[und]`가 됨). 앱 언어를 비울 때는 `--locales` 인자를 빼고 `cmd locale set-app-locales <pkg>`를 쓴다.
- AppCompat 1.7.1의 Android 13+ 첫 실행 동기화가 설치 직후 OS에서 고른 언어를 지운다. `AppCompatLanguageAdapter.keepOsLanguageOnFirstLaunch`가 이를 막는다. 지우지 않는다.
- 계측 테스트는 `HiltTestApplication`으로 돌아서 `SignSwipeApplication.onCreate`가 실행되지 않는다.
- 일본어 줄바꿈은 테마의 `LineBreak.WordBreak.Phrase`(Android 13+)에 기대고 있다. 새 글자 스타일은 `Theme.kt`의 `Base`에서 만든다.
