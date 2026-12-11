# Korean Sign Swipe — 인터랙티브 HTML 프로토타입

한글을 대략 읽는 한국 방문자·방문 예정자를 위한 간판 암기 앱이다. 영어 안내를 사용한다. **Android 앱은 현재 index.html의 모바일 화면과 동작을 기준으로 개발한다.** 최종 설계·개발 기준은 [Android PRD·SRS 1.1](PRD_SRS.md)이며 [디자이너용 기능 명세](FUNCTIONAL_SPEC_FOR_DESIGN.md)는 보조 자료다.

Android 구현은 [Kotlin 구현 설계서](docs/superpowers/specs/2026-10-20-android-implementation-design.md)의 경량 헥사고날·생성자 DI·TDD를 필수로 따른다. 영어·일본어 현지화와 118개 테스트 케이스를 명세했다. 현재 HTML은 영어 프로토타입이며 일본어 UI·언어 설정·현지 해설은 Android에서 추가한다.

개발 순서는 [1인 Android 구현 계획서](docs/superpowers/plans/2026-10-20-android-implementation-plan.md)를 따른다. Phase별 최대 약 3 man-day, 기본 54 man-day와 보정·인계 최대 3 man-day를 포함한 19개 Phase다. HTML 전체 동등 구현을 먼저 완성하고 일본어 확장·전체 인수를 마친다. Phase별 구현과 검증 결과는 [Phase 보고서](android/docs/phase-reports/)에 정리했다.

## 실행

`index.html`을 브라우저로 연다. 사진 20장, Typecast 음원 20개와 Gemini 음원 20개, 코드가 약 16.8MiB의 단일 HTML에 들어 있어 실행 중 콘텐츠 다운로드나 API 키가 필요 없다.

안정적인 동일 주소에서 기록을 유지하려면 저장소 루트에서 실행한다.

```powershell
python -m http.server 4173 --bind 127.0.0.1
```

[로컬 프로토타입](http://127.0.0.1:4173)을 연다. 기록은 브라우저와 주소별로 유지되며 기기 간 동기화하지 않는다. 로컬 HTTP로 브라우저 검증했다. `file://` 직접 실행은 검증 도구 정책으로 확인하지 못했으며 코드·사진·음원의 HTML 내장은 빌드에서 확인했다.

## 학습 흐름

- 간판 사진을 보고 뜻을 떠올린다. 처음에는 영어 뜻·해설·듣기 버튼을 표시하지 않는다.
- 실제 다음 카드 최대 2장이 뒤에 쌓인다. 마지막 카드에는 가짜 뒷카드를 만들지 않는다.
- 왼쪽 `Don’t know`: REVIEW를 저장하고 현재 간판의 한국어·영어 뜻·맥락·선택 음성 듣기를 팝업으로 제공한다. `Got it, next sign` 확인 후 다음 사진을 표시한다. 마지막은 `See my results` 확인 후 요약으로 이동한다.
- 오른쪽 `I know it`: KNOWN을 저장하고 뜻 공개 없이 다음 사진으로 이동한다.
- 팝업을 확인하기 전에는 추가 분류·이동을 막는다. 새로고침해도 미확인 답을 복구한다. Esc는 확인과 같은 동작이다.
- Undo는 직전 분류·복습 시점·진행을 복원한다. 팝업 안에서도 사용할 수 있으며 재실행 시에는 만료된다.
- 사진 탭/확대로 원본 전체를 확인한다. 확대 중 사진 이동은 분류가 아니다.

사진에서 시작한 가로 이동이 너비의 25% 이상이면 분류한다. 앱 경계를 벗어나면 즉시 확정 또는 취소하며 바깥 포인터를 계속 따라가지 않는다. 카드 이동은 너비의 45%, 회전은 ±8도로 제한한다. 세로 동작·다중 포인터·취소도 구별한다.

카테고리 학습, 전체 묶음 자유 학습, 복습, 완료 요약, 기록 필터·상세, 이어가기, 초기화 확인을 지원한다. 한 세션 최대 10개이며 REVIEW는 24시간, KNOWN은 7일 뒤 재노출 대상이다. 저장 실패 시 기록을 앞서 바꾸지 않고 재시도한다.

새 컬렉션은 `korean-sign-swipe-street-quiz-v2` 저장 키를 사용한다. 예전 컬렉션의 기록은 덮어쓰지 않는다.

## 사진과 콘텐츠

서로 다른 간판 표현 20개에 각기 다른 AI 거리 사진 20장과 양쪽 목소리 음원 각 20개(총 40개)를 연결했다.

| 카테고리 | 수량 | 표현 |
| --- | --- | --- |
| Food & cafés | 10 | 커피, 빵집, 떡볶이, 김밥, 국수, 비빔밥, 만두, 삼겹살, 찻집, 횟집 |
| Shops & daily life | 7 | 서점, 소품샵, 기념품, 사진관, 편의점, 약국, 꽃집 |
| Culture & stays | 3 | 한복대여, 게스트하우스, 공방 |

사진은 익선동·성수·홍대·인사동·전주·부산·제주 등 관광 지역 분위기를 참고한 **가상의 점포 장면**이다. 실제 업소의 사진·평점·후기 자료가 아니다. 단색 배경에 글자만 넣은 타일은 사용하지 않는다. [관광공사 소개 자료](https://english.visitkorea.or.kr/svc/sp/TraditionalMarkets?menuSn=977)를 지역 참고 자료로 사용했다.

- `assets/scenes/g01.jpg`~`g20.jpg`: 프로토타입용 JPEG. 생성 원본의 JPEG 인코딩만 수행했다.
- [scene-prompts.json](assets/scene-prompts.json): 표현·지역·생성 프롬프트·참고 자료.
- [photo-credits.json](assets/photo-credits.json): AI 생성 표시와 사용 근거. 기록 상세에서도 확인 가능하다.
- 기존 사진·음원 파일 일부는 저장소에 남아 있으나 현재 HTML에는 활성 사진 20장과 각 목소리의 음원 20개씩만 포함한다.

영문 해설과 발음의 출시용 독립 감수, 실제 휴대전화 터치 하드웨어·화면 읽기 도구·성능 검증은 별도다.

## 수정과 검증

```powershell
npm.cmd ci
node scripts/build.cjs
node --test tests/*.test.cjs
```

| 파일 | 역할 |
| --- | --- |
| `src/content.js` | 20개 표현·영어 뜻·맥락·카테고리 |
| `src/app.js`, `src/styles.css` | 화면·입력·팝업·반응형 표시 |
| `src/quiz.js` | 미확인 답과 실제 다음 카드 덱 |
| `src/learning.js` | 선정·분류·복습·Undo·저장 |
| `src/audio.js`, `src/swipe.js` | 음성 수명주기·경계 제스처 |
| `scripts/build.cjs` | 활성 코드·사진·음원 단일 HTML 빌드 |
| `tests/*.test.cjs` | 학습·퀴즈·저장 실패·음성·제스처 회귀 테스트 |

현재 자동 테스트 43개 통과. 이번 문서 갱신에서는 HTML의 사진 20장·양쪽 음원 각 20개와 src 코드 일치도 확인했다. 이전 프로토타입 검증에서는 브라우저에서 실제 좌우 드래그, 미확인 답 새로고침 복원, 팝업 확인·Undo, 기존/신규 MP3 디코딩과 재생 시간 진행을 확인했다. 데스크톱과 390×844·320×740 화면에서 카드·팝업을 확인했다.

## Typecast 음원

[공식 문서](https://typecast.ai/docs/llms.txt)에 따라 공식 SDK `@neosapience/typecast-js`를 사용한다. **부끄(Booqoo)** `tc_699d27d2f197c861791ac91b`, `ssfm-v30`, 한국어 `kor`, MP3, 속도 0.9배로 주 표현만 읽는다. 기존 동일 요청 음원 4개를 재사용하고 16개를 새로 내려받았다.

```powershell
# .env.example을 .env로 복사하고 로컬 편집기로 TYPECAST_API_KEY 입력
npm.cmd run audio:generate -- --dry-run
npm.cmd run audio:generate
npm.cmd run build
```

`--dry-run`은 API를 호출하지 않는다. 요청 fingerprint와 파일 hash가 일치하면 캐시를 재사용한다. 실제 생성은 API 크레딧을 사용한다. 키는 환경 변수나 Git 제외 `.env`로만 읽으며 이번 제공 키는 파일로 저장하지 않았다.

## Gemini 음원과 앱의 음성 선택

[gemini.config.json](gemini.config.json)의 `gemini-3.8-flash-tts`, 목소리 `Kore`, 스타일 지시로 같은 표현을 미리 생성해 `assets/audio/gemini/*.wav`에 저장한다. 앱은 스트리밍하지 않고 빌드 시 내장된 파일만 재생한다. Gemini 음원이 하나라도 있으면 Settings에 **Korean voice** 선택(부끄 · Typecast / Kore · Gemini)이 나타나며 선택은 기기에 저장된다. 선택한 목소리에 없는 카드는 다른 목소리로 대체하지 않고 "Audio unavailable"로 표시한다. 현재 HTML에는 Kore 20개가 모두 들어 있다. 기본 음성은 부끄이며, 설정에서 현재 음성의 커피를 미리 들을 수 있다. 학습 기록 초기화는 음성 선택을 유지한다. 선택 저장에 실패하면 현재 실행에는 적용되지만 재실행 유지가 보장되지 않는 웹 구현 한계가 있다.

```powershell
# .env에 GEMINI_API_KEY 입력 (Google AI Studio에서 발급)
npm.cmd run audio:gemini -- --dry-run
npm.cmd run audio:gemini
npm.cmd run build
```

무료 티어 한도에 걸리면 짧은 대기는 자동 재시도하고, 일일 한도면 중단한다. 다시 실행하면 저장된 파일은 재사용하고 남은 카드만 생성한다. 목소리를 바꾸려면 `voice_name`(예: `Achernar`, `Sulafat`, `Leda`)이나 `style`을 수정 후 다시 생성한다.

[typecast.config.json](typecast.config.json)의 `source=api-page`, `generated_by=codex`를 SDK attribution으로 전달한다. [음원 manifest](assets/audio/manifest.json)에 요청·목소리·설정·해시·생성 시점을 기록한다. 재생 중 상태는 저장하지 않는다. SDK의 MIME 표기 차이를 처리하기 위해 실제 MP3 바이트도 검사한다.
