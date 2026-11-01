# Phase 17 현지화 감수 인계

2026-10-28 갱신. **영어·일본어·중국어 간체·번체 모두 독립 감수 대기. Phase 17 및 중국어 감수 미완료.** 자동 작성·코드 리뷰·자동 테스트는 문화 적합성 승인이 아니다.

## 감수 범위

- `localization-review.csv`의 20행은 en/ja/zh-CN/zh-TW 해설 팩(각 30개 의미·맥락, 3분류, 가상 한국 거리), 퀴즈 팩(각 60문장), UI XML(각 번역 대상 350개 string/plurals 키), 미션 팩(각 5개), 가게 해석 팩(각 업종 7개·설명 17개) 전체 파일을 대상으로 한다.
- Phase 22 Android는 HTML과 독립된 30단어 기준이다. 네 언어 모두 자연스러운 의미 전달을 위해 새로 편집한 AI 초안이며 파일과 항목 해시를 갱신했다.
- 일본어 전문 편집자가 자연스러움·문화 맥락·어조를 확인하고, 별도 검토자가 한국어 원문 의미를 확인한다. 아래 한국어 브리프와 사진을 함께 보고 영어만 원문으로 사용하지 않는다.
- CSV reviewerId·meaningReviewerId·reviewedAt은 비워 두었다. 실감수 전 승인·이름·날짜를 만들지 않는다. CSV는 단순 8열이며 식별자에 쉼표·줄바꿈을 넣지 않는다.

## 기록 방법과 검증

1. 각 해설 항목의 `review.status`, `reviewerId`, `meaningReviewerId`, `reviewedAt`(YYYY-MM-DD)을 실제 감수 결과로 채운다. 두 검토자 ID는 달라야 한다.
2. `review.sourceRevision`은 해당 항목의 `sourceMeaningRevision` 문자열, `contentSha256`은 UTF-8 `meaning + LF + context + LF + sourceMeaningRevision`의 SHA-256이다. 두 값은 초안 추적용으로 이미 기록했지만 승인 사실을 뜻하지 않는다. 문안 변경 후 재감수·해시 갱신이 필요하다.
3. CSV는 해당 파일 전체의 승인 기록이다. sourceRevision은 `catalog/cards.json` 원본 바이트의 SHA-256, contentSha256은 해당 파일 원본 바이트의 SHA-256이다. 해설 항목별 metadata 입력도 파일 바이트를 바꾸므로 마지막에 CSV를 갱신한다. UI/퀴즈/분류/지역은 이 파일 단위 기록으로 감수 범위를 묶는다.
4. `android/`에서 `.\gradlew.bat :data:verifyEditorialRelease`를 실행한다. 현재 자료는 draft라 실패해야 한다. `:app:preReleaseBuild`도 이 검사에 의존한다. debug 검사·빌드는 초안과 승인본을 모두 허용한다.
5. 모든 언어 문안이 승인된 뒤 실제 화면·읽기·320dp/큰 글자·접근성을 P18에서 검증한다. 기계 검사는 심사자의 독립성이나 전문성을 증명할 수 없으므로 실제 검토 기록이 별도로 필요하다.

## 한국어 의미 브리프와 검토 대상

| ID | 원문 | 영어 뜻 | 일본어 뜻(초안) |
| --- | --- | --- | --- |
| g01 | 커피 | Coffee | コーヒー |
| g02 | 빵집 | Bakery | パン屋 |
| g03 | 떡볶이 | Spicy rice cakes | トッポッキ |
| g04 | 김밥 | Seaweed rice rolls | キンパ（韓国ののり巻き） |
| g05 | 국수 | Noodles | 麺料理 |
| g06 | 비빔밥 | Mixed rice with vegetables | ビビンバ |
| g07 | 만두 | Dumplings | マンドゥ（韓国の餃子） |
| g08 | 삼겹살 | Pork belly | サムギョプサル（豚バラ肉） |
| g21 | 고깃집 | Korean barbecue restaurant | 焼肉店 |
| g22 | 치킨 | Korean-style chicken | 韓国式チキン |
| g16 | 편의점 | Convenience store | コンビニ |
| g17 | 약국 | Pharmacy | 薬局 |
| g23 | 마트 | Grocery store / supermarket | スーパー・食料品店 |
| g11 | 서점 | Bookstore | 本屋 |
| g19 | 꽃집 | Flower shop | 花屋 |
| g24 | 미용실 | Hair salon | 美容室 |
| g25 | 세탁소 | Laundry / dry cleaner | クリーニング店 |
| g26 | 안경점 | Optical shop | 眼鏡店 |
| g27 | 병원 | Hospital / clinic | 病院・診療所 |
| g28 | 은행 | Bank | 銀行 |
| g29 | 호텔 | Hotel | ホテル |
| g18 | 게스트하우스 | Guesthouse | ゲストハウス |
| g30 | 화장실 | Restroom | トイレ |
| g31 | 주차장 | Parking lot | 駐車場 |
| g32 | 입구 | Entrance | 入口 |
| g33 | 출구 | Exit | 出口 |
| g34 | 매표소 | Ticket office | チケット売り場 |
| g35 | 안내소 | Information center | 案内所 |
| g36 | 지하철 | Subway | 地下鉄 |
| g37 | 버스정류장 | Bus stop | バス停 |

한국어 사용 맥락과 그림은 원천 30단어 및 4언어 JSON 전체를 함께 확인한다.

검토자는 네 언어 JSON의 전체 context, 분류 설명, 가상 거리 표기와 네 quiz JSON의 정의형·상황형 문장을 함께 확인한다. 예시 사진은 실제 점포 정보·후기가 아닌 기존 허구 장면이다. 영어 퀴즈의 모든 편의점 24시간·숙소 저렴함을 암시하는 문구 등은 특히 감수 때 확인한다.

## 현재 승인 현황

- en·ja·zh-CN·zh-TW 해설 각 0/30 승인.
- UI·퀴즈·분류·지역을 포함한 파일 감수 0/20 승인.
- 사람 감수자 미확보. 검토를 대신할 에이전트 승인은 수행하지 않았다.
- Phase 18 시험자 5명(영어·일본어 각 2명 이상) 관찰도 미수행이다.

## Phase 17C 추가 감수 범위

`data/src/main/assets/missions/en.json`, `missions/ja.json`의 5개 상황형 문제·결과 뜻과 두 UI strings의 `mission_*` 문구를 포함한다. 카페·빵집·고깃집·약국·한복대여의 허용/제외 기준은 서버 `missions.ts`와 함께 검토한다. 정답 업종을 질문에 직접 번역해 노출하지 않고, 보류 결과는 오답과 구별해야 한다. 신규 두 파일도 draft이며 독립 감수 승인으로 간주하지 않는다. 기존 reviewer/approval 기록은 유지한다.

## Phase 21 중국어 간체·번체 추가 범위

`values-b+zh+Hans/strings.xml`, `values-b+zh+Hant/strings.xml` 및 `explanations`, `quiz`, `missions`, `interpret`의 `zh-CN.json`·`zh-TW.json`은 모두 AI 번역 초안이다. reviewerId·meaningReviewerId·reviewedAt을 비워 두었고, 초안 추적용 해시만 기록했다. 일본어 기존 draft 상태도 유지한다.

간체는 중국 본토 표현(便利店·药店·紫菜包饭), 번체는 대만 표현(便利商店·藥局·海苔飯捲)을 사용한다. 두 언어의 편집·한국어 의미 독립 감수 후에만 승인한다. 김밥·국수·소품샵·한복대여의 문화 맥락, 고깃집 미션의 테이블 직접 굽기와 제외 업종, 새 `scan_*` 문구의 데모 광고·미차감·한국 시간 기준을 함께 확인한다. UI의 양쪽 중국어 초안은 Android 언어 전환·포맷·패키지 자동 검사를 수행하지만, 이것은 사람 감수나 실기기 접근성 확인을 대신하지 않는다.
