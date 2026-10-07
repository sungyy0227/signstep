# Korean Sign Swipe — 인터랙티브 HTML 디자인

한글을 대략 읽는 한국 방문자·방문 예정자를 위한 간판 학습 앱의 디자인 프로토타입이다. [PRD·SRS](PRD_SRS.md)의 화면 9개를 실제로 이동하며 체험할 수 있다.

## 실행

**`index.html`을 브라우저로 열면 된다.** 사진 8장, Typecast 음원 30개, 스타일, JavaScript가 약 6.3MB의 파일 안에 포함되어 있어 별도 설치·콘텐츠 다운로드·인터넷 연결이 필요하지 않다. 파일 하나만 복사해 디자인을 전달할 수 있다.

브라우저의 로컬 파일 저장 정책으로 기록 저장이 제한되거나 안정적인 동일 주소에서 검토하려면 저장소 루트에서 다음을 실행한다.

```powershell
python -m http.server 4173 --bind 127.0.0.1
```

이후 [로컬 디자인](http://127.0.0.1:4173)을 연다. 기록은 같은 브라우저·주소에서만 유지된다. 파일로 연 경우와 HTTP로 연 경우는 저장소가 다르며 서로 동기화하지 않는다.

이번 검증은 로컬 HTTP 주소에서 수행했다. 검증 도구의 브라우저 정책이 `file://` 이동을 차단하므로 파일을 직접 여는 방식은 브라우저로 확인하지 못했다. HTML 안에 모든 실행 코드와 사진을 포함하는 것은 빌드 결과에서 확인했다.

## 체험할 수 있는 기능

- 첫 안내, 홈, 카테고리 학습, 전체 콘텐츠 묶음, 복습.
- 사진의 실제 좌우 드래그 또는 분류 버튼: 왼쪽 `Review again`, 오른쪽 `I know this`.
- 선택적 뜻 표시, 사진 확대·축소·이동, 확대 조작 버튼.
- 학습 카드와 기록 상세의 `Listen`: 부끄 목소리로 한국어 표현 듣기, 재생 중지·반복. 자동 재생은 하지 않으며 카드 분류·화면 이동·사진 확대 시 중지한다.
- 한 세션 최대 10개, 24시간/7일 재노출 규칙, 직전 분류 Undo.
- 완료 요약, 해당 세션 카드만 복습, 학습 기록 필터·상세·사진 출처.
- 브라우저 재시작 시 기록·활성 세션 복원, 새 세션 교체 확인, 설정·기록 초기화 확인.
- 저장 실패 시 원래 기록 유지, 읽기 손상 보호, 사진 실패 시 재시도·건너뛰기.

모바일에서는 앱 형태로, 넓은 화면에서는 디자인 소개와 모바일 프레임으로 표시한다. 스와이프는 사진 영역에서 시작한다. 사진을 눌러 확대하고 `Show meaning`으로 뜻을 연다.

## 콘텐츠와 사진 출처

실제 Wikimedia Commons 사진 **8장**에서 확인한 표현 **30개**를 디자인용 카드로 사용한다. 여러 표현이 한 사진에 있는 경우 `Look for …`와 해설에서 학습할 문구를 지정한다. 독립된 표현마다 서로 다른 사진 30장을 확보한 상태는 아니다.

사진별 저자, 원본 페이지, 라이선스 링크는 [photo-credits.json](assets/photo-credits.json)에 기록하고 HTML에도 내장했다. 학습한 카드의 상세 화면에서 `Photo source`를 열어 확인할 수 있다. 사진 저작권은 각 저자에게 있으며 사진마다 지정된 라이선스를 따른다.

사용 사진에는 [서울 도로명 표지](https://commons.wikimedia.org/wiki/File:Seoul_signs.jpg), [인사동 커피 간판](https://commons.wikimedia.org/wiki/File:2012-05-11_shop_sign_of_Starbucks_in_Insadong.jpg), [약국 품절 안내](https://commons.wikimedia.org/wiki/File:COVID19_South_Korea_pharmacy_with_sold_out_sign.jpg) 등이 있다.

이 파일은 **디자인과 동작 검토용**이다. 영문 해설은 초안이며 출시용 독립 콘텐츠 검수를 완료한 것으로 보지 않는다. 일부 원본에는 사업장 연락처가 포함되어 있고 작은 문구는 확대가 필요하므로, 출시 콘텐츠에서는 PRD의 가독성·불필요한 정보 제거 기준에 맞춰 추가로 정리해야 한다. 네이티브 앱 설치, 실제 기기의 두 손가락 제스처, 화면 읽기 도구, 앱 강제 종료 및 성능 목표는 아직 검증하지 않았다.

## 수정과 검증

생성된 `index.html` 대신 `src`의 원본을 수정한 뒤 다시 빌드한다.

```powershell
npm.cmd ci
node scripts/build.cjs
node --test tests/*.test.cjs
```

| 파일 | 역할 |
| --- | --- |
| `src/styles.css` | 반응형 화면과 디자인 스타일 |
| `src/app.js` | 화면 렌더링·입력·이동·저장 실패 처리 |
| `src/learning.js` | 카드 선정·분류·복습·Undo·저장 규칙 |
| `src/audio.js` | 음성 재생·중지·오류와 늦은 재생 이벤트 처리 |
| `src/content.js` | 카테고리와 30개 디자인용 표현 |
| `scripts/build.cjs` | 코드·사진·출처를 단일 HTML로 포함 |
| `scripts/fetch_photos.py` | 원본 사진과 메타데이터 재확보; 네트워크 필요 |
| `tests/*.test.cjs` | 학습 규칙과 UI 기록 보호 회귀 테스트 |

사진 재확보는 필요할 때 `python scripts/fetch_photos.py`로 수행한다. 이미 저장한 파일과 출처는 재다운로드하지 않는다. 사진은 실행 시 외부 서버에서 불러오지 않는다.

## Typecast 음원 생성

[공식 Typecast 문서](https://typecast.ai/docs/llms.txt)를 기준으로 공식 JavaScript SDK `@neosapience/typecast-js` 0.4.15를 사용한다. 한국어 캐릭터는 API에서 확인한 **부끄(Booqoo)**, `voice_id=tc_699d27d2f197c861791ac91b`다. `ssfm-v30`, `language=kor`, MP3, 기본 속도의 0.9배로 표현만 읽는다.

현재 표현 30개의 음원은 이미 생성되어 있다. 재생은 내장 파일을 사용하므로 사용자의 API 키나 호출 비용이 필요하지 않다. 음성 품질·발음의 출시용 독립 검수는 별도로 필요하다.

표현을 수정한 경우 이 저장소 루트에서 다음을 실행한다.

```powershell
npm.cmd ci
# .env.example을 .env로 복사한 뒤 로컬 편집기에서 TYPECAST_API_KEY 입력
npm.cmd run audio:generate -- --dry-run
npm.cmd run audio:generate
npm.cmd run build
```

`--dry-run`은 생성 대상만 계산하며 API를 호출하지 않는다. `--limit 1`로 생성 개수를 제한할 수 있다. 일반 생성은 Typecast API 크레딧을 사용한다. 요청 내용과 파일 해시가 동일한 음원은 재사용하며 실패 후 다시 실행하면 저장된 파일부터 이어서 처리한다. 빌드는 음원이 없거나 기존 표현·목소리·설정과 다르면 실패하여 잘못된 발음 파일이 포함되지 않도록 한다.

키는 프로세스 환경 변수 또는 Git에서 제외되는 `.env`로만 읽는다. HTML·클라이언트 코드·설정·음원 manifest에 키를 넣지 않는다. 이번 생성에 제공된 키는 파일로 저장하지 않았다.

[typecast.config.json](typecast.config.json)에 `source=api-page`, `generated_by=codex`를 영속 설정으로 남겼다. 생성 스크립트는 SDK의 `source`와 `generatedBy` 옵션으로 전달하여 SDK의 원래 User-Agent에 attribution을 추가한다. [assets/audio/manifest.json](assets/audio/manifest.json)에는 각 파일의 원문·목소리·모델·설정·해시·생성 시점을 기록한다. 음원 재생 상태는 학습 기록과 분리되며 재시작 시 복원하지 않는다.

SDK 0.4.15의 표준 TTS 응답은 `audio/mpeg`를 `wav`로 표기할 수 있어 스크립트에서 실제 MP3 바이트를 검사한다. SDK 내부 코드는 수정하지 않는다.

음성 추가 검증: 자동 테스트 총 19개 통과. SDK가 `api-page/codex` attribution과 한국어 요청을 전송하는 것을 HTTP 경계 테스트로 확인했다. 실제 API에서 30개 파일을 생성했고, 로컬 브라우저에서 학습·상세 재생, MP3 디코딩·시간 진행, 화면 이동 시 중지를 확인했다. 320px 모바일 화면의 듣기·뜻 버튼 배치를 확인했다. 코드 리뷰에서 발견한 사진 오류 카드 건너뛰기 시 음성 지속 문제를 회귀 테스트로 재현한 뒤 수정했다.

2026-10-07 검증: 자동 테스트 11개 통과. 브라우저에서 좌우 드래그, Undo, 10개 완료와 복습, 기록·상세·확대, 재로드 후 세션 계속하기, 세션 교체·초기화 확인을 점검했다. 390×844와 320×740 모바일 크기 및 데스크톱 화면을 확인했다. 코드 리뷰에서 발견한 읽기 실패 시 기록 덮어쓰기와 불완전한 세션 복원 문제를 회귀 테스트로 재현한 뒤 수정했다.
