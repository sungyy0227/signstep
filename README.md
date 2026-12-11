# SignStep

<img src="assets/branding/signstep-icon.png" alt="SignStep 아이콘" width="96">

한글을 대략 읽을 수 있는 한국 방문자가 거리 간판의 뜻을 익히는 Android 앱입니다. 간판 사진을 보고 뜻을 떠올리며 넘기고, 실제 거리에서 간판을 찾거나 찍어서 뜻을 확인합니다.

## 주요 기능

- **간판 카드 학습:** 간판 단어 30개(음식, 가게, 여행·시설 각 10개)를 사진으로 보고 좌우로 넘겨 분류합니다. 모르는 단어는 뜻과 상황 설명, 한국어 음성으로 바로 확인합니다.
- **복습과 퀴즈:** 기억 단계에 따라 복습하고 4지선다 퀴즈를 풉니다. 하루 목표와 연속 학습은 달력에 표시됩니다.
- **현장 미션:** "몸이 안 좋아 약을 사고 싶다" 같은 상황에 맞는 가게를 찾아 찍으면 AI가 맞는 장소인지 판정합니다.
- **간판 해석:** 간판을 찍으면 AI가 뜻과 단어, 상황을 설명합니다. 결과는 기기에 저장되어 오프라인에서도 다시 볼 수 있습니다.
- **4개 언어:** 영어, 일본어, 중국어 간체·번체를 지원합니다. 번역은 초안이며 사람 감수는 받지 않았습니다.

## 구성

| 위치 | 내용 |
| --- | --- |
| [`android/`](android/README.md) | Android 앱 (Kotlin, Jetpack Compose, Room, Hilt) |
| [`server/`](server/README.md) | 현장 미션·간판 해석용 중계 서버 (TypeScript, Cloudflare Worker). AI API 키는 앱이 아니라 서버에만 둡니다. |
| `index.html`, `src/` | 앱을 만들기 전에 화면과 동작을 정한 HTML 프로토타입 |
| [`PRD_SRS.md`](PRD_SRS.md), `docs/` | 요구사항, 설계, 구현 계획 |
| [`android/docs/phase-reports/`](android/docs/phase-reports/) | 단계별 구현과 검증 결과 |

## 앱 실행

JDK 17과 Android SDK 37이 필요하고, Android 8.0(API 26) 이상에서 동작합니다. Android Studio에서 `android/` 폴더를 열거나 그 폴더에서 아래 명령을 실행합니다.

```powershell
.\gradlew.bat :app:assembleDebug
```

설치 파일은 `android/app/build/outputs/apk/debug/app-debug.apk`에 생깁니다. 카드 학습과 퀴즈는 바로 쓸 수 있지만, 현장 미션과 간판 해석은 서버 접근 토큰을 넣어야 동작합니다.

## HTML 프로토타입

아래는 앱보다 먼저 만든 HTML 버전의 설명입니다. 단어 20개와 영어 안내만 들어 있어 지금의 앱과 내용이 다릅니다. 당시 기능 명세는 [디자이너용 기능 명세](FUNCTIONAL_SPEC_FOR_DESIGN.md)에 있습니다.

### 실행

`index.html`을 브라우저로 연다. 사진 20장, Typecast 음원 20개와 Gemini 음원 20개, 코드가 약 16.8MiB의 단일 HTML에 들어 있어 실행 중 콘텐츠 다운로드나 API 키가 필요 없다.

안정적인 동일 주소에서 기록을 유지하려면 저장소 루트에서 실행한다.

```powershell
python -m http.server 4173 --bind 127.0.0.1
```

[로컬 프로토타입](http://127.0.0.1:4173)을 연다. 기록은 브라우저와 주소별로 유지되며 기기 간 동기화하지 않는다. 로컬 HTTP로 브라우저 검증했다. `file://` 직접 실행은 검증 도구 정책으로 확인하지 못했으며 코드·사진·음원의 HTML 내장은 빌드에서 확인했다.

### 학습 흐름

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

### 사진과 콘텐츠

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

### 수정과 검증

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

현재 자동 테스트 107개 통과. 이번 문서 갱신에서는 HTML의 사진 20장·양쪽 음원 각 20개와 src 코드 일치도 확인했다. 이전 프로토타입 검증에서는 브라우저에서 실제 좌우 드래그, 미확인 답 새로고침 복원, 팝업 확인·Undo, 기존/신규 MP3 디코딩과 재생 시간 진행을 확인했다. 데스크톱과 390×844·320×740 화면에서 카드·팝업을 확인했다.

### Typecast 음원

[공식 문서](https://typecast.ai/docs/llms.txt)에 따라 공식 SDK `@neosapience/typecast-js`를 사용한다. **부끄(Booqoo)** `tc_699d27d2f197c861791ac91b`, `ssfm-v30`, 한국어 `kor`, MP3, 속도 0.9배로 주 표현만 읽는다. 기존 동일 요청 음원 4개를 재사용하고 16개를 새로 내려받았다.

```powershell
# .env.example을 .env로 복사하고 로컬 편집기로 TYPECAST_API_KEY 입력
npm.cmd run audio:generate -- --dry-run
npm.cmd run audio:generate
npm.cmd run build
```

`--dry-run`은 API를 호출하지 않는다. 요청 fingerprint와 파일 hash가 일치하면 캐시를 재사용한다. 실제 생성은 API 크레딧을 사용한다. 키는 환경 변수나 Git 제외 `.env`로만 읽으며 이번 제공 키는 파일로 저장하지 않았다.

### Gemini 음원과 앱의 음성 선택

[gemini.config.json](gemini.config.json)의 `gemini-3.8-flash-tts`, 목소리 `Kore`, 스타일 지시로 같은 표현을 미리 생성해 `assets/audio/gemini/*.wav`에 저장한다. 앱은 스트리밍하지 않고 빌드 시 내장된 파일만 재생한다. Gemini 음원이 하나라도 있으면 Settings에 **Korean voice** 선택(부끄 · Typecast / Kore · Gemini)이 나타나며 선택은 기기에 저장된다. 선택한 목소리에 없는 카드는 다른 목소리로 대체하지 않고 "Audio unavailable"로 표시한다. 현재 HTML에는 Kore 20개가 모두 들어 있다. 기본 음성은 부끄이며, 설정에서 현재 음성의 커피를 미리 들을 수 있다. 학습 기록 초기화는 음성 선택을 유지한다. 선택 저장에 실패하면 현재 실행에는 적용되지만 재실행 유지가 보장되지 않는 웹 구현 한계가 있다.

```powershell
# .env에 GEMINI_API_KEY 입력 (Google AI Studio에서 발급)
npm.cmd run audio:gemini -- --dry-run
npm.cmd run audio:gemini
npm.cmd run build
```

무료 티어 한도에 걸리면 짧은 대기는 자동 재시도하고, 일일 한도면 중단한다. 다시 실행하면 저장된 파일은 재사용하고 남은 카드만 생성한다. 목소리를 바꾸려면 `voice_name`(예: `Achernar`, `Sulafat`, `Leda`)이나 `style`을 수정 후 다시 생성한다.

[typecast.config.json](typecast.config.json)의 `source=api-page`, `generated_by=codex`를 SDK attribution으로 전달한다. [음원 manifest](assets/audio/manifest.json)에 요청·목소리·설정·해시·생성 시점을 기록한다. 재생 중 상태는 저장하지 않는다. SDK의 MIME 표기 차이를 처리하기 위해 실제 MP3 바이트도 검사한다.
