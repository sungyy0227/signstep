# Korean Sign Swipe — Kotlin Android 구현 설계서

| 항목 | 기준 |
| --- | --- |
| 버전·작성일 | 1.1 · 2026-10-27 (현장 미션 추가) |
| 대상 | Kotlin으로 개발하는 Android 네이티브 스마트폰 앱 |
| 입력 | [PRD·SRS](../../../PRD_SRS.md), [index.html](../../../index.html) |
| 확인한 기준 | c4ad378, PRD·SRS 1.0, Gemini 20개 완성 HTML. 이번 다국어 요구는 PRD·SRS 1.1에 보완 |
| 필수 원칙 | 경량 헥사고날·생성자 의존성 주입·TDD·원자적 저장·문화에 맞춘 현지화 |
| 산출물 범위 | 구현 시 준수할 구조·계약·현지화·테스트 설계. Android 구현·일본어 콘텐츠 제작 완료를 뜻하지 않음 |

구체적인 1인 개발 순서·Phase별 최대 3 man-day 예산·전체 기능/테스트 소유는 [구현 계획서](../plans/2026-10-20-android-implementation-plan.md)를 따른다.

## 1. 목표와 확정 결정

현재 HTML의 모바일 화면·사진 구도·좌우 판단·뜻 팝업·Undo·부끄/Kore·기록·복습을 유지한다. 데스크톱 목업·가짜 시계·웹 저장 API는 이식 대상이 아니다. 첫 Android 버전은 영어와 일본어를 모두 지원한다. 한국어는 항상 학습 대상 언어다.

사용자가 지정한 경량 헥사고날·DI·TDD는 선택적 권고가 아니라 구현·리뷰·인수의 필수 기준이다. 현지화는 문자열 치환이 아닌 의미·문화·사용 상황에 맞춘 편집과 검수로 수행한다.

| 설계 결정 | 내용·근거 |
| --- | --- |
| 모듈 | app/domain/data 3개. 핵심 규칙을 Android 없이 실행·테스트 |
| UI | 단일 Activity, Jetpack Compose·Material 3를 현재 스타일에 맞춤. ViewModel·StateFlow 단방향 흐름 |
| DI | Hilt로 앱 조립. 코어는 프레임워크 어노테이션 없이 생성자 주입 |
| 저장 | Room 한 DB, 학습 aggregate와 선호 테이블 분리, 학습 갱신 트랜잭션 |
| 음성 | Media3 로컬 어댑터, 부끄/Kore 각 20개. API 키·런타임 TTS 없음 |
| 언어 | 설정에 기기 설정 따르기 / English / 日本語. 기본은 기기 설정, 미지원은 영어 |
| 현지화 | UI 리소스와 카드 해설 분리, 언어별 편집·감수된 오프라인 번들 |
| 지원 | minSdk 26. compileSdk/targetSdk와 정확한 의존 버전은 착수 시 호환성 확인 후 version catalog에 잠금 |
| 접근성 | 320~430dp·큰 글자·TalkBack·대체 버튼. 좌우 분류 의미는 언어와 무관 |

minSdk 26은 이 설계의 제품 결정이며 라이브러리가 요구하는 최소값이라는 뜻은 아니다. 조합이 이를 지원하지 않으면 조용히 올리지 않고 결정 기록을 갱신한다. 스토어 대상 SDK는 개발 시작 시 유효한 배포 요건으로 정한다.

### 1.1 구조 비교

| 대안 | 판단 |
| --- | --- |
| 단일 모듈·패키지 경계 | 설정은 적지만 UI/저장/학습 규칙의 컴파일 경계가 약함 |
| 3개 모듈의 경량 헥사고날 | 채택. 규칙을 순수 JVM에서 검증하고 외부 구현 교체 범위를 제한 |
| 기능·계층별 다수 모듈 | 현재 9화면·20카드에는 매핑·설정 비용이 큼. 실제 독립 변경 수요 때 분리 |

오류 예방 목표는 불변식·실패 시나리오·회귀 테스트를 배포 조건으로 검증하는 것이다. 테스트 수나 커버리지 하나로 결함이 전혀 없다고 판정하지 않는다.

## 2. 경량 헥사고날 구조

```mermaid
flowchart LR
  UI[app: Compose·ViewModel] --> UC[domain: 유스케이스·정책]
  UC --> PORT[domain: 외부 경계 포트]
  DB[data: Room] -. implements .-> PORT
  CAT[data: 자산·해설 번들] -. implements .-> PORT
  AUDIO[data: 로컬 음성] -. implements .-> PORT
  ROOT[app: Hilt 조립] --> DB
  ROOT --> CAT
  ROOT --> AUDIO
  ROOT --> UC
```

Gradle 방향은 `app → domain`, `app → data`, `data → domain`이다. domain은 Kotlin/JVM으로 표준 라이브러리와 coroutines만 허용한다. Android·Room·Compose·Hilt·미디어·JSON 파서·R을 참조하지 않는다.

app의 data 의존은 조립용이다. `app/ui/**`와 ViewModel은 data 구현·DAO를 import하지 못하도록 검사한다. data는 app·UI 모델을 알지 못한다. 모든 클래스에 인터페이스를 만들지 않고 외부 효과·교체 경계에만 포트를 둔다.

### 2.1 앞으로 만들 프로젝트 구조

아래는 설계 경로이며 이번 작업에서 만든 Kotlin 소스가 아니다.

```text
android/
  settings.gradle.kts
  gradle/libs.versions.toml
  app/src/main/
    kotlin/.../bootstrap/           # Application, MainActivity, Hilt modules
    kotlin/.../ui/navigation/       # Route, BackPolicy, AppCoordinator
    kotlin/.../ui/learning/         # ViewModel, Deck, AnswerSheet, Summary
    kotlin/.../ui/home/             # Home
    kotlin/.../ui/catalog/          # Browse, Records, Detail
    kotlin/.../ui/settings/         # VoicePicker, LanguagePicker
    kotlin/.../ui/onboarding/       # 첫 안내
    kotlin/.../ui/photo/            # 확대·핀치
    kotlin/.../ui/format/           # UiText, 날짜·숫자·로케일
    kotlin/.../platform/locale/     # AppLanguagePort, AppCompat 어댑터
    kotlin/.../platform/lifecycle/  # 백그라운드·오디오 방해 연결
    res/values/                    # 완전한 기본 영어 UI
    res/values-ja/                 # 완전한 일본어 UI
    res/xml/locales_config.xml
  domain/src/main/kotlin/.../
    model/                         # 상태·ID·명령·결과·오류
    policy/                        # Selection, Reducer, Resume, Swipe
    application/                   # 명령 실행·조회·음성 조정
    port/                          # Store, Preferences, Catalog, Speech, Clock, Ids
  data/src/main/
    kotlin/.../storage/             # Room, DAO, Entity, codec, migration
    kotlin/.../catalog/             # 번들 조회·검증
    kotlin/.../audio/               # Media3·manifest
    kotlin/.../time/                # 시스템 Clock·UUID
    assets/catalog/                # 카드·카테고리·언어 manifest
    assets/explanations/en.json
    assets/explanations/ja.json
    assets/scenes/                  # JPEG 20개
    assets/audio/typecast/          # MP3 20개
    assets/audio/gemini/            # WAV 20개
  각 모듈 src/test/                 # JVM·계약 테스트
  app/src/androidTest/              # Compose·Hilt·인수
  data/src/androidTest/             # Room·마이그레이션·디코딩
  test-fixtures/                   # 고정 시각·명령·예상 결과
```

| 책임 | 소유 | 금지 |
| --- | --- | --- |
| 선정·분류·복습 날짜·답 대기·Undo | domain 정책·유스케이스 | Composable/DAO에서 재구현 |
| 트랜잭션·직렬화·버전 비교 | data LearningStore | UI의 부분 저장 |
| 조작 잠금·화면·뒤로 정책 | app ViewModel·Coordinator | 저장 전 커서·기록 확정 |
| 언어별 해설 | Catalog 포트·data 번들 | 실행 중 영어 기계 번역 |
| UI 문구·날짜·숫자 | app 리소스·formatter | 코어에서 사용자 문장 생성 |
| 음원·지연 이벤트 차단 | Speech 포트·data 어댑터 | 화면별 Player·다중 재생 |
| 앱 언어 | app AppLanguagePort | 학습 DB와 플랫폼에 선택 중복 저장 |

## 3. 구현·리뷰 필수 원칙

| ID | 반드시 지킬 규칙 | 검출 |
| --- | --- | --- |
| AP-01 | 의존은 코어 방향, Android 타입 유입 없음 | 모듈/import 검사 |
| AP-02 | 외부 효과·시각·ID·스케줄러 생성자 주입 | 직접 생성·전역 접근 검사·fake 교체 |
| AP-03 | 실패 테스트→최소 구현→리팩터링 | PR의 RED/GREEN·회귀 증거 |
| AP-04 | 저장 성공 기준·분류/결과/커서/답 원자성 | 실패·강제 종료·중복 테스트 |
| AP-05 | 사용자 문자열 하드코딩·조각 조립 금지 | Lint·키·서식 인자 검사 |
| AP-06 | 의미·문화·상황·어조의 언어별 검수 | 전문 편집자·감수 기록 |
| AP-07 | ID·학습 규칙과 표시 언어 분리 | 언어 왕복 시 학습 상태 동등성 |
| AP-08 | 취소·실패·지연을 정상 흐름만큼 설계 | 역순 callback·지연·경쟁 테스트 |

생성자에서 실제 DB·Player를 다시 생성하거나 전역 컨테이너에서 의존을 꺼내는 서비스 로케이터를 금지한다. 코어에 Hilt를 붙이지 않는다. GlobalScope·mutable 전역 상태·키/개인정보 로깅도 금지한다.

TDD는 의미 있는 행동을 검증한다. getter·기계 생성 코드·구현을 그대로 복제한 assertion으로 수를 늘리지 않는다. 버그 수정은 재현 테스트를 먼저 추가한다.

## 4. 도메인 모델·포트·유스케이스

| 모델 | 핵심 필드·불변식 |
| --- | --- |
| Card | CardId, CategoryId, koreanText, photoAssetId, locationId. 언어 독립 |
| LocalizedExplanation | cardId, languageTag, meaning, context, revision, sourceMeaningRevision, review metadata |
| LearningRecord | cardId, KNOWN/REVIEW, lastClassifiedAtMs, nextReviewAtMs |
| LearningState | records, session?, pendingAnswer?. 영속 학습 데이터만 |
| Session | id, mode, origin, 고정 cardIds, cursor, initialCount, exclusions, results, 상태, startedAtMs |
| VersionedLearning | revision: Long, state. revision은 모든 변경에서 증가 |
| UndoToken | 분류 전 LearningState, sessionId, classifiedCardId, classificationCommandId. 메모리 전용 |
| AppPreferences | onboardingComplete, selectedVoiceId. 학습 초기화에서 제외 |
| LearnerLocale | BCP 47 태그. en/ja 고정 enum 대신 지원 목록 조회 |
| VoiceId | typecast/gemini. 안내 언어와 독립 |
| AssetId | 논리 ID. Uri·파일 핸들·base64는 코어 밖 |

시각은 Epoch ms, 간격은 REVIEW=86,400,000ms·KNOWN=604,800,000ms다. 표시만 로케일·기기 시간대를 사용한다. 자정으로 복습 경계를 바꾸거나 기기 시각 변경으로 과거 기록을 보정하지 않는다.

### 4.1 포트 계약 윤곽

```kotlin
interface LearningStore {
    suspend fun read(): ReadLearningResult
    fun observe(): Flow<ReadLearningResult>
    suspend fun commit(change: LearningChange): CommitLearningResult
}
data class LearningChange(
    val commandId: String,
    val expectedRevision: Long,
    val command: LearningCommand,
    val processedAtMs: Long,
    val nextState: LearningState,
)
sealed interface CommitLearningResult {
    data class Applied(val current: VersionedLearning) : CommitLearningResult
    data class AlreadyApplied(val current: VersionedLearning) : CommitLearningResult
    data class Conflict(val current: VersionedLearning) : CommitLearningResult
    data class Failed(val reason: StoreFailure) : CommitLearningResult
}
interface PreferencesStore {
    fun observe(): Flow<PreferencesResult>
    suspend fun completeOnboarding(): PreferenceWriteResult
    suspend fun chooseVoice(id: VoiceId): PreferenceWriteResult
}
interface CatalogPort {
    suspend fun readCards(): CatalogResult
    suspend fun readExplanation(cardId: CardId, locale: LearnerLocale): ExplanationResult
    suspend fun availableAudio(voiceId: VoiceId, cardId: CardId): AudioAvailability
}
interface KoreanSpeechPort {
    val state: StateFlow<PlaybackState>
    suspend fun play(asset: AudioAssetRef, requestId: String)
    suspend fun stop(reason: StopReason)
}
interface EpochClock { fun nowMs(): Long }
interface IdGenerator { fun next(): String }
```

ReadLearningResult는 Loaded(VersionedLearning)/Unavailable(StoreFailure)다. 정상 최초 설치만 빈 상태 Loaded다. 손상·I/O 실패를 빈 상태로 바꾸지 않는다. ExplanationResult는 요청/실제 언어와 fallback 여부를 포함한다. PlaybackState는 Idle/Loading/Playing/Failed와 voiceId·cardId·requestId다. 부가 타입도 domain/model에 정의하고 Android 타입을 쓰지 않는다.

| 유스케이스·정책 | 계약·주입 |
| --- | --- |
| SelectCardsPolicy | 카드·기록·모드·now→최대 10개 ID, 순수 함수 |
| LearningReducer | 상태·명령·고정 시각/ID→다음 상태/거절, 순수 함수 |
| ExecuteLearningCommand | 명령→저장된 상태·Undo 효과·오류. Store/Catalog/Clock/Ids 주입 |
| ObserveLearning | 저장 상태 stream, LearningStore |
| ResumePolicy | 검증된 학습·안내 완료→안내/홈/미확인 답 |
| ObserveCardPresentation | cardId+locale→현지 해설·사진·음원 가용성, Catalog |
| ChangeVoice | 기존 재생 중지·선택 적용·선호 저장 결과, Preferences/Speech |
| PlayKorean / StopKorean | 선택 voice+card→로컬 파일 재생/중지, Catalog/Speech |

명령은 StartSession/Classify/AcknowledgeAnswer/Undo/SkipImage/ResetLearning이다. ViewModel은 유스케이스만 사용한다. 같은 변경 이유의 단순 조회는 묶고 얇은 전달 클래스만 늘리지 않는다.

StoreFailure는 I/O·손상·schema 같은 오류 코드다. app이 UiText 리소스로 변환하며 기술 예외 message를 사용자에게 그대로 노출하지 않는다. CancellationException을 일반 실패로 삼키지 않고 실제 commit 결과를 재조회한다.

## 5. 원자성·중복 입력·Undo

### 5.1 Room 저장 구조

20개 규모에서는 **학습 aggregate 한 행**을 원자적으로 갱신한다. 코어 모델과 JSON codec을 분리한다. 향후 정규화해도 LearningStore 계약은 유지한다.

| 테이블 | 필드·책임 |
| --- | --- |
| learning_state | singletonId=1, revision, schemaVersion, payloadJson. records/session/pending 한 단위 |
| app_preferences | singletonId=1, onboardingComplete, selectedVoiceId, preferencesRevision |
| command_receipts | commandId PK, requestDigest, committedRevision. 옛 snapshot은 저장하지 않음 |

DB 버전과 payload schema 버전은 별개다. decode 뒤 도메인 불변식을 검사하고 읽기 오류에 기본 행을 덮어쓰지 않는다.

### 5.2 commit 순서

1. 화면 입력에 sessionId/cardId를 넣고 공통 명령 Coordinator에서 직렬화한다.
2. 유효 입력의 commandId·기준 revision·처리 시각을 한 번 고정한다. Retry는 같은 envelope를 사용한다.
3. Reducer가 다음 상태를 계산·검증한다. pending이면 분류·교체·skip·일반 이동을 거절한다.
4. Store는 한 Room 트랜잭션에서 receipt 조회→revision 확인→검증→상태·revision+1→receipt를 저장한다.
5. 저장 성공 상태만 UI에 발행한다. 그때 왼쪽 답을 열거나 오른쪽 다음으로 간다. delay로 저장 완료를 추정하지 않는다.
6. 실패면 이전 사진·진행·답을 유지하고 Retry/Cancel을 제공한다.

같은 commandId+digest면 다시 쓰지 않고 **최신 상태**와 AlreadyApplied를 반환한다. 옛 snapshot으로 되돌리지 않는다. 같은 ID·다른 digest는 프로그래밍 오류로 거절한다. revision 충돌은 최신 상태와 Conflict를 반환하고 자동 재적용하지 않는다.

digest는 data 어댑터가 LearningChange의 명령·기대 revision·session/card·고정 시각·변경 payload를 정규화해 계산하는 SHA-256이다. JSON codec·해시 구현을 코어에 주입하거나 유출하지 않는다. map key 순서도 정규화한다. Retry는 같은 불변 change이며 시각·ID를 새로 뽑지 않는다. UI의 중복 생성 결함을 dedup으로 정당화하지 않는다.

receipt는 최근 200개를 보관한다. 정리 후 오래된 명령도 expectedRevision 불일치로 재적용되지 않는다. revision은 Undo·Reset에서도 증가하고 0으로 돌아가지 않는다. 앱 삭제 후 새 DB만 새 체계를 시작한다.

트랜잭션 경계는 [Room 트랜잭션 API](https://developer.android.com/reference/androidx/room/RoomDatabaseKt)에 맞춰 구현·실제 DB에서 검증한다.

### 5.3 취소·Undo·Reset

commit 이전 취소는 변경 없음, 완료 후 UI 응답 전 취소는 DB 결과를 읽는다. callback 소실을 반대 변경으로 보상하지 않는다. 변경 작업은 app 소유 scope에서 처리하고 화면 이탈과 수명을 구분한다. 재실행 시 임시 명령을 자동 재생하지 않는다.

UndoToken은 분류 저장 성공 후에만 만든다. 답 확인은 token을 유지하고 Undo는 최신 revision으로 **학습 payload만** 분류 전으로 복원한 새 commit이다. revision·receipt·음성·언어를 과거로 돌리지 않는다. 새 분류는 token 교체, 교체/skip/결과 종료/프로세스 종료는 만료다. SavedStateHandle/DB에 저장하지 않아 동일 프로세스 재생성·언어 변경에는 유지하고 process death에는 사라진다. Conflict 후 오래된 token은 만료시킨다.

Reset은 학습 payload를 초기화하고 revision을 올린다. 안내·음성·플랫폼 언어는 유지한다. 과거 receipt 응답은 최신 상태이므로 이전 Retry가 학습을 부활시키지 않는다.

이전 schema별 fixture와 실제 Room migration을 검증한다. destructive migration·손상 시 자동 삭제는 금지한다. 경로가 없으면 보호 오류·재시도·명시적 초기화다. [Room 마이그레이션 지침](https://developer.android.com/training/data-storage/room/migrating-db-versions)을 따른다.

## 6. 상태·화면·제스처

### 6.1 상태 분리

| 종류 | 데이터 |
| --- | --- |
| 영속 | LearningState, AppPreferences |
| 프로세스 메모리 | UndoToken, 현재 명령, 음성 generation |
| 화면 | Route, 필터, 스크롤, 확대 배율, drag, 오류 |
| 표시 입력 | effectiveLocale, 해설 revision, 선택 voice |

LearningUiState는 Loading/Question/AnswerPending/Summary/Empty/ReadFailure로 구분하고 저장 중·실패 명령을 별도 필드로 둔다. pendingAnswer가 있으면 Summary보다 AnswerPending이 우선이다. 팝업 배경은 분류한 사진이며 다음 사진으로 바꾸지 않는다.

| 이벤트 | 성공 | 실패·차단 |
| --- | --- | --- |
| KNOWN | 다음 질문/결과 | 같은 질문 |
| REVIEW | 같은 사진+답 대기 | 답 미공개 |
| 답 확인 | 다음 질문/결과 | 팝업·pending 유지 |
| Undo | 분류 전 질문 | 현재 상태·token 유지 |
| pending에서 Back | 같은 팝업 | 확인·분류로 변환하지 않음 |
| 언어 변경 | 같은 ID·진행의 새 언어 | 학습 명령 생성 안 함 |
| 사진 Expand | 호출 카드 확대 | 분류 없음, 음성 중지 |
| 읽기 복구 | pending 우선 | 빈 상태 자동 저장 금지 |

UI는 저장 상태에서 이동을 도출한다. Flow 재수집·Compose 재구성·locale 키 변경이 StartSession/Classify를 다시 실행하지 않게 한다. Composable 본문에서 저장하지 않는다.

### 6.2 화면 매핑

| PRD | 소유 | 핵심 검증 |
| --- | --- | --- |
| SC-01 | OnboardingViewModel/Screen | 최초/재보기·저장 실패·en/ja |
| SC-02 | HomeViewModel/Screen | ready·Continue·빈 복습 |
| SC-03 | BrowseViewModel/Screen | 묶음·자유 학습 |
| SC-04/DG-01 | LearningViewModel, Deck, AnswerSheet | 답 비공개·실제 덱·저장·확인·Undo |
| SC-05 | SessionSummaryScreen | pending 우선·합계·세션 복습 |
| SC-06/07 | Records/Detail ViewModel | 필터·정렬·조회 불변·음성 |
| SC-08 | SettingsViewModel/Screen | 음성·언어·미리듣기·초기화 |
| SC-09 | PhotoViewer | 100~400%·핀치·미분류 |
| DG-02/03/04 | AppCoordinator와 dialog | 교체/초기화/읽기 오류·취소 |

navigation argument/Bundle에는 ID와 단순 선택값만 넣고 비트맵·Player·전체 학습 상태는 넣지 않는다.

### 6.3 순수 제스처 정책

Compose pointer를 GestureSample로 변환해 domain의 SwipePolicy로 판정한다. down 시 카드·세션·고정 화면 경계를 잡는다. 선택·복습 정책과 제스처 판정은 별도 순수 함수다.

- 최초 축은 10dp 초과 때 결정한다. 가로 유효 기준은 카드 폭 25% 이상이며 세로보다 큰 이동이다. 빠르기만으로 짧은 드래그를 분류하지 않는다.
- 표시 이동 dx×0.65, 카드 폭 ±45%, 회전 ±8도다. 좌 REVIEW/우 KNOWN은 언어별로 뒤집지 않는다.
- 경계는 움직이는 카드가 아닌 앱 콘텐츠다. 경계의 유효 가로는 한 번 완료, 미달·세로·시스템 cancel은 취소한다. 경계 이후 up으로 재분류하지 않는다.
- 세로 시작을 뒤늦은 가로로 바꾸지 않는다. 다른 손가락은 주 포인터 결과를 확정하지 않는다.
- 저장 중·pending·확대는 시작 거절. drag 뒤 tap을 소비해 확대 오작동을 막는다.
- dp→px는 어댑터에서 변환하고 policy에는 동일 단위로 전달한다. 밀도가 달라도 비율 기준은 같다.

### 6.4 생명주기·뒤로·시간

PRD 8절을 유지한다. 확대→호출 카드, pending→팝업 유지, 학습→홈·세션 보존, 상세→기존 목록, 결과 이탈→Undo 만료다. 홈은 OS 종료 동작이다. 저장 중 Back으로 명령을 중복 취소·재시도하지 않는다.

process death 후 read→검증→pending이면 사진+답, 아니면 안내/홈이다. 동일 프로세스 재생성은 route·필터·스크롤·Undo를 유지하지만 drag·음성은 재개하지 않는다. [Android 상태 보존 지침](https://developer.android.com/topic/libraries/architecture/saving-states)을 참고한다.

ready 수는 화면 재진입·onResume·다음 복습 경계에서 갱신한다. 주기적 백그라운드 작업·알림은 추가하지 않는다. 시각·타이머를 주입해 정확한 경계를 테스트한다.

## 7. DI·음성·자산

### 7.1 조립·scope

| 의존 | 실제 구현 | 테스트 대역 | 수명 |
| --- | --- | --- | --- |
| LearningStore | RoomLearningStore | InMemory/FaultInjectingStore | 프로세스 Singleton |
| PreferencesStore | RoomPreferencesStore | FakePreferencesStore | Singleton |
| CatalogPort | BundledCatalogAdapter | FixtureCatalog | Singleton·불변 캐시 |
| KoreanSpeechPort | Media3SpeechAdapter | ControlledSpeechFake | Singleton·활성 player 최대 1 |
| Clock/Ids | SystemClock/UUID | FixedClock/SequenceIds | Singleton |
| Coordinator·Undo | application 객체 | 직접 생성 | 프로세스 메모리 |
| Dispatcher·명령 Scope | app 구성 | 공유 TestCoroutineScheduler | owner 명시 |
| AppLanguagePort | AppCompatLanguageAdapter | FakeAppLanguagePort | Activity를 저장하지 않는 앱 어댑터 |

Hilt module은 app/bootstrap에 둔다. domain 객체는 @Provides에서 생성자 조립하고 ViewModel은 @HiltViewModel을 사용한다. 단위 테스트는 코어를 직접 생성하며 Android wiring 테스트만 Hilt 대역을 사용한다. 선택의 근거는 [Android 아키텍처 권고](https://developer.android.com/topic/architecture/recommendations?hl=en)와 [Hilt 문서](https://developer.android.com/training/dependency-injection/hilt-android)다.

DB/Player는 applicationContext만 사용한다. Singleton에 Activity/Composable를 저장하지 않는다. Scope는 owner가 정리하고 GlobalScope를 금지한다. IO/Main dispatcher를 어댑터에 주입하고 코어는 Dispatchers.IO/Default를 직접 선택하지 않는다.

### 7.2 음성·순서 역전

선택은 typecast=부끄, gemini=Kore이며 안내 언어와 독립이다. 변경 시 generation 무효화→중지→새 선택 적용→선호 저장 순서다. 자동 재생하지 않는다. 저장 실패면 실행 중 선택은 유지하되 비차단 안내·재시도를 제공한다. 이는 웹의 조용한 선호 저장 실패를 Android에서 보완한다.

음성 선호 쓰기는 프로세스 PreferencesCoordinator에서 순서대로 처리한다. 빠른 부끄→Kore→부끄 선택의 마지막 값이 저장돼야 한다. 실패 Retry는 현재 선택 generation과 같은 요청에만 허용하며 오래된 Retry로 새 선택을 덮지 않는다. 저장 실패 동안에는 메모리의 현재 선택을 유지하고 이전 DB 발행값으로 되돌리지 않는다. 재시작은 실제 저장값을 읽는다. 안내 완료와 음성은 각각 자기 열만 갱신해 서로 덮지 않는다.

요청은 voiceId+cardId+requestId다. 늦은 준비·재생·실패 이벤트는 현재 generation/requestId가 다르면 무시한다. 실제 Player 시작 직전에도 검사하고 stop 이후 완료된 준비 작업은 해제한다. 선택 파일 누락은 unavailable이며 반대 목소리·시스템 TTS로 대체하지 않는다.

분류·답 확인·Undo·skip·확대·이동·음성/언어 변경·백그라운드·잠금에서 중지한다. 일시/영구 오디오 포커스 상실과 noisy 이벤트도 stop이며 자동 재개하지 않는다. [Android 오디오 포커스 지침](https://developer.android.com/media/optimize/audio-focus)에 맞춰 어댑터에서 연결한다.

### 7.3 자산

현재 JPEG 20개·MP3 20개·WAV 20개를 논리 ID로 참조한다. HTML base64·웹 Player를 APK에 넣지 않는다. 현재·다음 2장만 필요한 크기로 디코딩하고 원본 확대는 별도 로딩한다. 화면 범위 캐시로 큰 이미지·반복 확대의 메모리 사용을 제한한다.

카드별 사진·양쪽 음성 ID/한국어 원문·hash·포맷·읽기 가능성을 빌드에서 검증한다. 두 음성 20/20, en/ja 해설 각 20/20이 첫 배포 조건이다. 런타임 누락 복구를 자산 누락 허용으로 해석하지 않는다.

## 8. 다국어·문화 현지화

### 8.1 세 축의 분리

| 축 | 초기 값·변경 |
| --- | --- |
| 학습 대상 | ko. 간판 원문·두 음성은 항상 한국어 |
| 학습자 안내 | en/ja. 향후 언어 팩 추가 |
| 목소리 | typecast/gemini. 일본어 안내라도 한국어 발음 |

언어별 CardId·기록·음원을 복제하지 않는다. 언어 변경으로 카드·복습 날짜·세션·Undo가 초기화되면 결함이다. 사진의 한글 간판을 번역문으로 교체하지 않는다.

### 8.2 언어 선택

Settings에 Language / 言語를 추가한다. System default / 端末の設定に合わせる, English, 日本語 중 선택하며 언어 이름은 autonym으로 유지한다. 저장 버튼 없이 적용하고 학습 초기화와 독립이다. **이번 다국어 요구의 추가 기능이며 HTML에는 아직 없다.**

기본은 기기 언어 목록에서 우선순위가 높은 지원 언어다. en-US/en-GB→en, ja-JP→ja, 지원 언어가 하나도 없으면 en이다. 명시 앱 선택은 기기보다 우선, System default는 명시 선택을 비운다. 향후 지역 팩은 정확 태그→언어 팩→en 순으로 확장한다.

플랫폼 앱 언어를 단일 원천으로 사용하고 DB에 locale 선택을 중복 저장하지 않는다. Compose 호스트는 AppCompatActivity이며 AppCompatDelegate.setApplicationLocales/getApplicationLocales와 AndroidX autoStoreLocales를 사용한다. main thread에서 적용하고 locale_config는 en/ja 수동 명시, 자동 생성과 중복 사용하지 않는다. Android 13 전후 차이·Activity 재생성은 [앱별 언어 공식 지침](https://developer.android.com/guide/topics/resources/app-languages)을 따른다.

언어 변경은 음성·drag만 중지하고 route·현재 카드·팝업·Undo·필터·스크롤을 유지한다. OS 설정에서 변경돼도 동일하다. 변경으로 세션 시작·분류를 재실행하지 않는다. Reset은 앱 언어를 유지한다.

해설 조회 키는 cardId+effectiveLocale+contentRevision이다. mapLatest/generation으로 이전 언어 응답을 무효화한다. 일본어 조회가 늦게 끝나도 영어로 바꾼 화면을 덮지 못한다. 외부 언어 변경이 저장 중에 발생해도 Coordinator의 명령을 재발행하지 않는다.

### 8.3 UI와 학습 해설 분리

| 자료 | 저장·사용 |
| --- | --- |
| 버튼·오류·TalkBack·고정 UI | values/strings.xml 기본 영어, values-ja/strings.xml 일본어. plurals·위치 인자 |
| 카드·분류·지역 ID·원문 | assets/catalog/cards.json. locale 독립 |
| 영어 의미·맥락·지역/분류 표시 | assets/explanations/en.json |
| 일본어 의미·맥락·지역/분류 표시 | assets/explanations/ja.json |
| 지원 언어·완료·버전 | assets/catalog/languages.json. UI·locale 목록과 빌드 대조 |
| 사진·음성 이력 | 별도 manifest. 언어 변경으로 재생성하지 않음 |

카드에 meaningEn/contextJa 열을 계속 늘리지 않는다. `(cardId, languageTag)`로 조회하고 sourceMeaningRevision으로 의미 변경 후 오래된 해설을 감지한다. 날짜·숫자는 effectiveLocale·기기 시간대다. 지역명은 관용 표기를 사용하되 실제 점포 주소·후기를 만들지 않는다.

예시 스키마는 콘텐츠 제작 때 감수 후 채운다.

```json
{
  "languageTag": "ja",
  "revision": 1,
  "cards": {
    "g04": {
      "meaning": "キンパ（韓国ののり巻き）",
      "context": "ご飯と野菜などの具を、のりで巻いた料理です。ひと口サイズに切って出されることが多く、軽い食事にも選ばれます。",
      "sourceMeaningRevision": 1,
      "editorialStatus": "draft"
    }
  }
}
```

### 8.4 직역을 피하는 편집

간판을 보고 어떤 곳·물건·행동을 떠올려야 하는지 설명한다. 독자에게 익숙한 용어·어조를 사용하지만 동등하지 않은 문화 개념을 같다고 단정하지 않는다. 일본어는 간결한 です/ます체, 버튼은 자연스러운 동작 표현, 영어는 여행자에게 쉬운 짧은 표현을 기준으로 한다.

| 원문 | 영어 방향 | 일본어 방향·피할 오해 |
| --- | --- | --- |
| 김밥 | Gimbap: rice and fillings rolled in seaweed. Korean sushi 지양 | キンパ（韓国ののり巻き）. 巻き寿司와 동일하다고 하지 않음 |
| 떡볶이 | Chewy rice cakes in a spicy sauce. 디저트 cake 오해 방지 | トッポッキ. 米で作ったもちを辛いソースで煮た料理 |
| 국수 | Korean noodle dishes, 메뉴별 음식은 다름 | 韓国の麺料理. うどん/そば 한 종류로 단정 안 함 |
| 횟집 | Restaurant specializing in sliced raw fish and seafood | 刺身を中心にした海鮮料理店. 한국 식당 맥락 유지 |
| 소품샵 | Small shop for gifts, stationery and decorative items | 雑貨店. 어색한 단어별 직역보다 익숙한 상점명 |
| 한복대여 | Hanbok rental: traditional Korean clothing | 韓服（ハンボク）のレンタル. 着物로 대체 안 함 |
| 약국 | Pharmacy, medicine and pharmacist help | 薬局. 한국의 구매/처방 정책이 일본과 같다고 단정 안 함 |
| 공방 | Craft workshop/studio, some offer classes | ものづくりの工房. 모든 곳의 체험 가능성 보장 안 함 |

예시는 문안 방향이며 원어민 감수 완료 문구가 아니다. 나머지 카드도 같은 기준을 적용하고 20개 전부 의미·맥락을 언어별 검수한다.

| 의미/키 | 영어 기준 | 일본어 방향 |
| --- | --- | --- |
| quiz_question | What does this sign mean? | この看板、どんな意味？ |
| classify_review | Don’t know | まだわからない |
| classify_known | I know it | わかる |
| answer_continue | Got it, next sign | なるほど、次へ |
| review_action | Review again | 復習する |
| record_title | My signs | 学習した看板 |
| review_added | Added to your review signs. | 復習リストに追加しました。 |
| voice_heading | Korean voice | 韓国語の音声 |
| voice_listen | Listen | 発音を聞く |
| progress | Sign %1$d of %2$d | %2$d枚中%1$d枚目 |
| data_reset | Reset learning progress | 学習記録をリセット |

문구를 로직 조건으로 쓰지 않는다. 복수형을 언어별로 처리하고 숫자·조사·명사를 문자열 조각으로 붙이지 않는다. 서식 인자의 개수/타입/순서, XML 이스케이프·아포스트로피·줄바꿈을 검사한다.

### 8.5 제작·감수·fallback

1. 한국어 원문·사진 상황의 의미 브리프 작성. 영어만을 유일한 원문으로 삼지 않는다.
2. 언어별 독자에 맞게 뜻·맥락·UI 작성. 자동 생성은 초안이다.
3. 해당 언어 전문 편집자가 자연스러움·오해·맥락·어조를, 별도 검토자가 한국어 의미 보존을 확인한다.
4. reviewerId·reviewedAt·원문/문안 revision·승인 상태를 기록한다. 자동 단독 승인을 금지한다.
5. 두 언어에서 화면·TalkBack·큰 글자·수량 0/1/10·긴 설명을 검사한다. 키 존재만으로 문화 적합성 합격 처리하지 않는다.

출시는 en/ja UI 필수 키·각 20개 해설 모두 승인 상태여야 한다. 런타임 일부 해설 손상 시 항목 전체를 en으로 fallback하고 영어 설명임을 현지 안내한다. meaning만 일본어·context만 영어로 섞지 않는다. 영어도 없으면 설명 오류·재시도·유효 Undo를 제공하고 pending을 임의 해제하지 않는다. UI 누락은 기본 영어 리소스로 복구하되 빌드 검사에서는 실패다.

두 언어를 최초 설치에 포함하도록 앱 번들 언어 분할을 끈다. 오프라인 일본어 전환에 다운로드가 없어야 한다. [앱 번들 설정](https://developer.android.com/guide/app-bundle/configure-base)을 기준으로 패키지 결과를 검증한다.

### 8.6 향후 언어 추가

manifest 등록→UI 리소스→20개 해설·분류·지역 문안→독립 감수→locale 목록→서식·fallback·레이아웃·음성 독립 검사→배포다. DB 열·CardId·선정 정책은 바꾸지 않는다. RTL 추가 때 start/end와 양방향 텍스트를 검증하되 좌 REVIEW/우 KNOWN은 별도 제품 결정 없이 반전하지 않는다.

## 9. TDD 수행·테스트 계층

### 9.1 RED → GREEN → REFACTOR

1. 구현 전에 요구 ID·실패 입력·기대 결과를 테스트로 적는다.
2. 의미 있는 실패를 실행 확인한다. 도구 부재·환경 오류만을 RED 증거로 삼지 않는다.
3. 해당 동작의 최소 구현을 작성한다. 테스트 편의를 위해 실제 저장 경계를 건너뛰지 않는다.
4. 새 테스트와 관련 회귀를 통과시킨다.
5. 중복·이름·경계를 정리한 뒤 재실행한다. 커밋/PR에 요구 ID·RED/GREEN 실행 결과를 남긴다.

예: QUIZ-03은 고정 시각 1,000ms·첫 g01·cursor 0에서 REVIEW 시 `cursor=1`, `results[g01]=REVIEW`, `pendingAnswer=g01`, `nextReviewAt=86,401,000`을 기대한다. DB-01은 같은 명령의 commit 실패 때 네 값 모두 원래 상태이고 답이 숨겨졌음을 기대한다. 기대값은 구현 함수를 재호출해 계산하지 않는다.

시간·지연·callback을 제어하고 임의 sleep을 금지한다. runTest와 공유 TestCoroutineScheduler로 코루틴 순서를 검증한다. 가상 스케줄러만으로 실제 스레드 경쟁을 증명하지 말고 실제 DB 동시 실행을 추가한다. [Kotlin 코루틴 테스트 문서](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-test/)를 따른다.

| 계층 | 검증 | 환경 |
| --- | --- | --- |
| 순수 단위 | 선정·Reducer·Resume·Swipe·언어 선택 | 고정 Clock·fixture, Android 없음 |
| 유스케이스/VM | 저장 실패·직렬화·UI·지연 응답 | 상태 있는 fake·Controlled Deferred·가상 시각 |
| 포트 계약 | fake/실제 구현의 같은 read/commit 의미 | 공통 suite를 각 구현에 실행 |
| 데이터 통합 | Room·codec·revision·receipt·migration·rollback | Android 실제 임시 DB·장애 지점 주입 |
| UI | 조작·팝업·Back·en/ja·큰 글자·선택 상태 | Compose semantics·Hilt test binding |
| 기기 인수 | process death·터치·오프라인·음원·포커스 | API 26/32/33/확정 target 기기·에뮬레이터 |
| 콘텐츠 | 20사진/40음원/언어별20·승인·용어·서식 | 빌드 검증+사람 감수 |

호출 횟수 mock만으로 행동 검증을 대신하지 않는다. fake 저장소는 실제 상태를 보관하며 실패·Conflict·응답 소실을 재현한다. 실제 Room·디코딩·폰트·앱 언어는 instrumented 검증이 필요하다. [Room 테스트](https://developer.android.com/training/data-storage/room/testing-db), [Compose 테스트](https://developer.android.com/develop/ui/compose/testing)를 참고한다.

### 9.2 불변식·생성 테스트

고정 seed로 유효/무효 명령을 수천 단계 섞고 매 단계 cursor/results/pending·ID 중복·revision 증가·summary 진입을 검사한다. 실패 seed와 최소 명령열을 보관한다. 언어 이벤트를 끼워도 학습 결과는 같고 저장 실패를 넣으면 성공 commit들만 남아야 한다. 독립 oracle·수작업 예제를 함께 사용해 구현과 같은 버그를 가진 기대값을 피한다.

## 10. 테스트 케이스 명세

아래 150개는 **앞으로 구현·실행해야 할 테스트**다. Android에서 통과한 결과가 아니다. 각 행을 개별 또는 입력별 parameterized 테스트로 구현하고 표 밖의 경계도 불변식으로 확장한다.

### 10.1 선정·시간 — SEL

| ID | 입력·상황 | 기대 결과 |
| --- | --- | --- |
| SEL-01 | due REVIEW·미학습·due KNOWN | REVIEW→미학습→KNOWN, 최대 10 |
| SEL-02 | nextReviewAt 직전/같음/직후 | 전 제외, 같음·후 포함 |
| SEL-03 | 후보 0/1/9/10/11 | 빈 세션 없음, 실제 수·최대 10 |
| SEL-04 | 다른 분류·삭제 ID·중복 요청 ID | 범위 밖 제외·중복 없음 |
| SEL-05 | 날짜 전 REVIEW | NEW 제외, 수동 REVIEW 포함 |
| SEL-06 | 날짜 전 KNOWN/REVIEW의 BROWSE | 선택 묶음·ID 순 |
| SEL-07 | 같은 복습 시각 | ID 순으로 재현 |
| SEL-08 | 세션 REVIEW이나 현재 KNOWN | 세션 복습 제외 |
| SEL-09 | 시간대·여름시간·기기 시각 변경 | 정확한 24/168시간, 표시만 변경 |
| SEL-10 | 켠 채 복습 경계·onResume | ready 갱신, 자동 세션/알림 없음 |

### 10.2 분류·답·덱 — QUIZ

| ID | 입력·상황 | 기대 결과 |
| --- | --- | --- |
| QUIZ-01 | 질문 진입 | en/ja 답·맥락·정답용 듣기 사전 미노출 |
| QUIZ-02 | 오른쪽 | 해제 시 KNOWN·7일 저장→답 팝업 없이 다음(누름 유지 미리보기는 QUIZ-13) |
| QUIZ-03 | 왼쪽 | REVIEW·24시간·pending 저장→같은 사진 답 |
| QUIZ-04 | pending 중 재분류/교체/skip | 거절·기록 한 번 |
| QUIZ-05 | 답 확인 | pending만 해제, 날짜 불변 |
| QUIZ-06 | 마지막 왼쪽 | COMPLETED여도 답→확인→결과 |
| QUIZ-07 | 사진 3/2/1개 남음 | 실제 뒷카드 2/1/0·순서 유지 |
| QUIZ-08 | 다른 cardId/sessionId·잘못된 상태 | 변경 없이 거절 |
| QUIZ-09 | KNOWN→왼쪽, REVIEW→오른쪽 | 동일 ID 최신 기록·날짜 |
| QUIZ-10 | 버튼과 스와이프 | 저장·진행 동등 |
| QUIZ-11 | 기록·상세·확대 | 분류·날짜·결과 불변 |
| QUIZ-12 | 일부 skip 포함 결과 | 분류=KNOWN+REVIEW, skip 별도 |
| QUIZ-13 | 오른쪽 기준선 넘겨 누름 유지 | 뜻 미리보기·저장 없음, 해제=KNOWN·되돌림=없음·왼쪽 끝=REVIEW, 왼쪽은 미리보기 없음 |
| QUIZ-14 | I know it 버튼 뒤 I didn’t know | 4초 확인, Undo+REVIEW 원자 저장·정답, 결과 1개, Undo는 KNOWN 이전, 마지막·스와이프는 확인 없음 |

### 10.3 Undo·Reset·세션 — UND

| ID | 입력·상황 | 기대 결과 |
| --- | --- | --- |
| UND-01 | 첫 분류 Undo | 새 record 제거·진행 복원 |
| UND-02 | 기존 기록 갱신 Undo | 이전 상태·두 날짜 복원 |
| UND-03 | pending 중/확인 뒤 Undo | 동일한 분류 전 질문 |
| UND-04 | 완료 직후 Undo | ACTIVE·마지막 질문 |
| UND-05 | 두 번 Undo·token 없음 | 두 번째 변경 없음 |
| UND-06 | 확대·홈 왕복·재생성 | 유효 token 유지 |
| UND-07 | 교체·skip·결과 종료·process death | token 만료 |
| UND-08 | 음성·언어 변경 후 Undo | 선택 불변 |
| UND-09 | 교체 취소/계속/새 시작 | 불변/기존 순서/새 세션+기존 기록 |
| UND-10 | Reset 취소/성공 | 불변/학습만 삭제·선호 유지 |
| UND-11 | Reset 뒤 예전 명령 Retry | 기록 부활 없음 |
| UND-12 | stale revision Undo | 덮어쓰기 거절·token 만료 |

### 10.4 저장·경쟁·마이그레이션 — DB

| ID | 입력·장애 지점 | 기대 결과 |
| --- | --- | --- |
| DB-01 | 분류 commit 전 실패 | record/결과/커서/pending 모두 불변 |
| DB-02 | 상태 쓰기 후 receipt 실패 | 전체 rollback |
| DB-03 | 확인·Undo·skip·Reset 실패 | 현 상태·재시도 유지 |
| DB-04 | 더블 탭·동일 명령 동시 제출 | 한 commit·한 결과 |
| DB-05 | commit 후 응답 소실→Retry | AlreadyApplied·중복 없음 |
| DB-06 | 같은 ID·다른 digest | 무조건 거절 |
| DB-07 | 두 명령의 동일 expectedRevision | 하나 적용·다른 Conflict |
| DB-08 | 새 변경 뒤 옛 receipt | 옛 snapshot 아닌 최신 상태 |
| DB-09 | receipt 200 경계·정리 후 old Retry | revision으로 재적용 차단 |
| DB-10 | Undo·Reset | revision 단조 증가 |
| DB-11 | read 실패→재시도 | 원본 보호·pending 우선 |
| DB-12 | JSON 파손·schema 미지원·모순 | 빈 저장·자동 삭제 없음 |
| DB-13 | 모든 과거 schema→현재 migration | 기록·세션·답·선호 보존 |
| DB-14 | migration 실패·경로 없음 | 보호 오류·destructive fallback 없음 |
| DB-15 | commit 전/완료 직후 취소 | 변경 없음/DB 결과 재조회 |
| DB-16 | 실제 DB 동시 coroutine 반복 | 원자성·경쟁·중복 방지 |

### 10.5 스와이프·사진 — GST

| ID | 입력·상황 | 기대 결과 |
| --- | --- | --- |
| GST-01 | 좌우 24.9%/25%/25.1% | 취소/분류/분류 |
| GST-02 | 10dp 이하/초과·dx=dy | 최초 축·가로 우세 조건 준수 |
| GST-03 | 세로 시작 뒤 큰 가로 | 미분류 |
| GST-04 | 유효/짧은 가로 경계 이탈 | 한 번 완료/취소 |
| GST-05 | 경계 뒤 이동·up | 재분류·반전 없음 |
| GST-06 | 다른 손가락 down/up/out | 주 포인터 결과 불변 |
| GST-07 | cancel·포인터 소실·시스템 edge 취소 | 미완료 취소 |
| GST-08 | 큰 dx·다양한 밀도 | ±45%·±8도·같은 비율 |
| GST-09 | drag 직후 탭·버튼 시작 | 확대 오작동/스와이프 없음 |
| GST-10 | 확대 pan/pinch·100/400% | 범위 제한·사진만 이동 |
| GST-11 | 사진 재시도·skip·전부 skip | 분류 차단·기존 기록 유지·빈 경로 |
| GST-12 | 확대·재생성·메모리 압박 | 학습 복원·큰 Bitmap Bundle 없음 |

### 10.6 음성·선호 — AUD

| ID | 입력·상황 | 기대 결과 |
| --- | --- | --- |
| AUD-01 | 최초·잘못된 VoiceId | 부끄 기본 |
| AUD-02 | 부끄 재생→Kore 선택 | 중지·새 자동 재생 없음 |
| AUD-03 | 같은 음성 재선택 | 재시작·중복 쓰기 없음 |
| AUD-04 | Kore 샘플·답·상세 | 모두 Kore 한국어·샘플 커피 |
| AUD-05 | 선택 저장→process death | 선택 복구 |
| AUD-06 | 선호 실패·빠른 연속 선택·old Retry·안내 동시 갱신 | 마지막 선택 저장·역전 없음·자기 열만 갱신·학습 불변 |
| AUD-07 | 누락/파손 파일 | unavailable/재시도·반대 음성 없음 |
| AUD-08 | Loading Cancel·Stop·끝난 뒤 Listen | 취소·처음 위치·처음부터 |
| AUD-09 | 준비 중 음성/카드/언어 변경 | 늦은 callback·유령 재생 없음 |
| AUD-10 | 분류·Undo·skip·확대·이동·홈키·잠금 | 모두 stop |
| AUD-11 | 일시/영구 focus 상실·이어폰 분리 | stop·자동 재개 없음 |
| AUD-12 | Play/Stop/Play·100회 | 활성 player 1·자원 누수 없음 |
| AUD-13 | en↔ja | 한국어 음원·선택 voice 불변 |
| AUD-14 | 오프라인 MP3/WAV 각 20 디코딩 | 실제 duration·시간 진행·종료 확인 |

### 10.7 언어·문화·서식 — LOC

| ID | 입력·상황 | 기대 결과 |
| --- | --- | --- |
| LOC-01 | en-US/en-GB/ja-JP | en/en/ja |
| LOC-02 | fr→ja 복수 목록/미지원만 | ja/en |
| LOC-03 | 앱 ja 명시·기기 en | ja 우선 |
| LOC-04 | System default | 명시 선택 해제·기기 재평가 |
| LOC-05 | 앱/OS 설정 각각 언어 변경 | 동기화·중복 저장 없음 |
| LOC-06 | API 26/32/33/target 재실행 | locale 유지 |
| LOC-07 | 학습 중 외부 변경·재생성·언어 응답 순서 역전 | 카드/진행/답/Undo 유지·drag/음성 중지·old 해설 무시 |
| LOC-08 | 결과·확대·기록 필터에서 변경 | route/카드/필터 유지·명령 재실행 없음 |
| LOC-09 | ja meaning 또는 context 누락 | 전체 항목 en+안내·혼합 없음 |
| LOC-10 | ja/en 모두 손상 | 설명 오류·pending 유지·무한 로딩 없음 |
| LOC-11 | 키·20해설 누락/미승인/원문 revision 차이 | 배포 검사 실패 |
| LOC-12 | 인자 순서/타입·XML 특수문자·줄바꿈 | 오류 검출·정상 형식 |
| LOC-13 | 0/1/2/10·긴 지명·긴 해설 | 자연스러운 수량·줄바꿈·조작 접근 |
| LOC-14 | 날짜·숫자·시간대 | 현재 locale 표시·Epoch 불변 |
| LOC-15 | 김밥·국수·한복대여·소품샵 | 편집 검수로 문화 오해·직역 방지 |
| LOC-16 | TalkBack 질문·뒷카드 | 답 선공개 없음 |
| LOC-17 | 오프라인 첫 일본어 전환 | 리소스·20해설 즉시 제공 |
| LOC-18 | 가상 새 언어 fixture | DB 변경 없는 registry·팩 확장 |
| LOC-19 | en-XA/ar-XB·200%·RTL | 잘림·조각 문장 검출·좌우 의미 유지 |
| LOC-20 | 감수 기록 없음·draft | 자동 테스트 통과해도 출시 불가 |

### 10.8 화면·생명주기·오프라인 — UI

| ID | 입력·상황 | 기대 결과 |
| --- | --- | --- |
| UI-01 | 안내 저장 성공/실패·재보기 | 홈/안내 유지·설정 복귀 |
| UI-02 | SC-01~09·DG-01~04 Back | PRD 전이표 일치 |
| UI-03 | pending Back·배경 탭 | 답·pending 유지 |
| UI-04 | 회전·크기·locale 재생성 | 같은 실행 화면·Undo·필터 유지 |
| UI-05 | 실제 process death 재실행 | pending 우선·아니면 홈/안내·Undo 없음 |
| UI-06 | 저장 후 UI 전 process death | 새 저장 복구·중복 없음 |
| UI-07 | 빈 기록·필터·복습·후보 | 각각 유효 경로 |
| UI-08 | 320/390/430dp·작은 높이·200% | 판단·음성·언어·답 확인 접근 |
| UI-09 | TalkBack·버튼·선택·오류 | 이름·상태·포커스·색 외 구분 |
| UI-10 | 백그라운드/잠금 복귀 | 자동 재생 없음·기록 유지·ready 갱신 |
| UI-11 | 설치 후 네트워크 끄고 전 흐름 | 사진·40음원·en/ja·복습·초기화 |
| UI-12 | Reset과 언어/음성 조합 | 학습만 비움·선택 보존 |
| UI-13 | 웹 행동 fixture↔Kotlin | 기존 규칙 동일·현지화만 확장 |
| UI-14 | merged manifest/APK/자산 | 키·런타임 TTS·불필요 권한 없음·두 언어 포함 |

### 10.9 구조·콘텐츠·성능 — QLT

| ID | 입력·상황 | 기대 결과 |
| --- | --- | --- |
| QLT-01 | domain imports/Gradle | Android·Room·Hilt·역방향 없음 |
| QLT-02 | UI/VM imports·직접 생성 | DAO·Player·실시각·GlobalScope 없음 |
| QLT-03 | fake/실제 adapter 계약 suite | read/commit/중복/실패 의미 동등 |
| QLT-04 | 20사진·40음원·locale별20·ID/hash | 매칭·포맷·무결성 검증 |
| QLT-05 | 수천 명령 seed·장애·locale | 불변식·실패 seed 보관 |
| QLT-06 | 카드/확대/음성/언어 장시간 반복 | 메모리·player·코루틴 누수 없음 |
| QLT-07 | 첫 진입·연속 스와이프·decode | main I/O·ANR·장시간 정지 없음·측정 기록 |
| QLT-08 | release 문안·자산·설정 | draft·누락·secret 시 배포 중단 |

### 10.10 연속 학습·하루 목표 — STK

| ID | 입력·상황 | 기대 결과 |
| --- | --- | --- |
| STK-01 | 오늘 첫 분류 저장 | 오늘 날짜 수 1, 연속은 어제까지+1 |
| STK-02 | 어제 학습·오늘 아직 없음 | 연속 유지, 오늘 칸은 미학습·테두리 |
| STK-03 | 마지막 학습일이 그제 이전 | 연속 0, 최고 연속은 유지 |
| STK-04 | 그날 유일한 분류를 Undo | 그날 수 0→학습일 아님, 연속 원래대로 |
| STK-05 | I know it 뒤 I didn’t know 정정 | 그날 수 불변, 결과 1개 |
| STK-06 | Reset learning progress | 학습일 전부 삭제, 안내·음성·언어 유지 |
| STK-07 | 현지 23:59와 00:01 분류, 시간대 변경 뒤 분류 | 서로 다른 날짜, 저장된 날짜는 재계산하지 않음 |
| STK-08 | 여러 구간이 있는 기록·필드 없는 예전 aggregate | 최고 연속 정확, 예전 행은 빈 학습일로 읽음 |

### 10.11 기억 단계·이력 — MEM

| ID | 입력·상황 | 기대 결과 |
| --- | --- | --- |
| MEM-01 | 미학습 스와이프 정답 | 3단계, +7일, 정답 1, 이력 1건(0→3) |
| MEM-02 | 미학습 스와이프/퀴즈 오답 | 1단계, +1일, 오답 1, everMissed |
| MEM-03 | 예정일 도래 후 정답(1~4단계) | 1단계 상승, 새 단계 간격 |
| MEM-04 | 예정일 전 정답 | 단계·nextReviewAt 불변, 정답 누적·이력은 기록 |
| MEM-05 | 5단계 예정일 후 정답 | 5단계 유지, +30일 |
| MEM-06 | 각 단계에서 오답 | 1단계, +1일 |
| MEM-07 | 간격·시작 단계 설정 변경 fixture | 규칙이 설정만 따름 |
| MEM-08 | 분류 후 Undo | 단계·날짜·누적·everMissed·이력·학습일 모두 이전 값 |
| MEM-09 | 버전 1 REVIEW/KNOWN 기록 | 1단계+everMissed / 3단계, 날짜 보존, 이력 0건 |
| MEM-10 | 마이그레이션 두 번 실행·버전 2 읽기 | 결과 동일, 중복 변환 없음 |

### 10.12 4지선다 퀴즈 — MCQ

| ID | 입력·상황 | 기대 결과 |
| --- | --- | --- |
| MCQ-01 | Random | 문제 있는 전체(미학습 포함), 같은 표현 정답 중복 없음 |
| MCQ-02 | Mistake | 1~2단계∧everMissed만, 3~5단계 제외 |
| MCQ-03 | Category | 해당 카테고리만, 카테고리별 가능 수 |
| MCQ-04 | 보기 생성 | 서로 다른 4개, 정답 1개, 위치 무작위 |
| MCQ-05 | 혼동 쌍 | 정답과 혼동 쌍인 표현은 보기에 없음 |
| MCQ-06 | 같은 표현의 두 유형 | 한 퀴즈에서 한 문제만 |
| MCQ-07 | 후보 10개 미만·0개 | 가능한 수만 출제·안내, 0이면 시작 불가 |
| MCQ-08 | 오답 보기 부족 | 다른 카테고리 사용, 그래도 부족하면 문제 제외 |
| MCQ-09 | 같은 문제 두 번 제출 | 단계·누적·이력·학습일 한 번만 |
| MCQ-10 | 중도 이탈 | 제출한 답은 저장, 나머지는 기록 없음 |
| MCQ-11 | 퀴즈 정답/오답 | 퀴즈 시작 단계(정답 2/오답 1)·상승·초기화·정답률 분리 |
| MCQ-12 | 채점 방식 | INSTANT 즉시 제출, CHECK는 확인 시 제출, Reset 후 유지 |

## 11. CI·릴리스·추적

### 11.1 필수 게이트

- 모든 변경에서 코어 JVM·아키텍처·Lint·현지화·자산 검사를 실행한다.
- Room·migration·Compose·언어 재생성·오프라인 패키지는 instrumented suite로 검증한다.
- PRD AC-01~24와 LOC/AP 추가 요구를 추적하고 관련 변경에 회귀를 추가한다.
- 치명/중요 결함·실패 테스트·누락/미승인 현지화·데이터 파괴 migration·키가 있으면 배포하지 않는다.
- 통과를 위해 assertion 삭제·임의 skip·실패 격리만 하고 완료 처리하지 않는다. 가상 시각·동기화 경계로 실제 원인을 고친다.

아래 명령은 향후 Android 프로젝트 기준이다. 현재 Gradle 앱이 생성됐다는 뜻은 아니다.

```powershell
.\gradlew.bat :domain:check :data:check :app:check
.\gradlew.bat :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest
.\gradlew.bat :app:assembleDebug
```

아키텍처·리소스·번들·편집 검증을 check task 의존에 연결한다. Room schemas·migration fixture를 버전 관리한다. 기기·seed·SDK·locale·명령·테스트 수/실패 수를 기록한다.

핵심 학습·저장 분기 커버리지 90% 이상은 보조 기준이며 핵심 누락 분기는 수치와 무관하게 막는다. 문화 감수·실제 저장·미디어·접근성을 커버리지로 대체하지 않는다. pseudolocale은 [공식 지침](https://developer.android.com/guide/topics/resources/pseudolocales)으로 debug에서 검사한다.

### 11.2 요구 추적

| 요구 | 설계 | 테스트 |
| --- | --- | --- |
| FR-01/02/12/14, 선정 | 4~6 | SEL, UI-01/07 |
| FR-03/04/06/07/08/11, 덱·분류·답 | 5~6 | QUIZ, DB-01~08 |
| FR-05/09, 확대·제스처 | 6.3 | GST |
| FR-10/13/16/19/23, Undo·복원·실패 | 5~6 | UND, DB, UI-02~06/12 |
| FR-15, 기록·상세 | 6.2 | QUIZ-11, UI-07/08 |
| FR-17/18/20/21/22, 음성·오프라인 | 7 | AUD, UI-11/14 |
| FR-24/25, 언어·문화 | 8 | LOC |
| FR-27, 연속 학습·하루 목표 | 4~6 | STK |
| FR-28, 기억 단계·이력 | 4~6 | MEM |
| FR-29/30, 4지선다 퀴즈·채점 | 4~6 | MCQ |
| AP-01~08, 필수 원칙 | 2~3/9/11 | QLT, DB, LOC-15/20 |
| NFR·AC-01~24 | 전 절 | 기존 흐름 Android 인수+LOC |

### 11.3 단계별 산출물

| 단계 | 검증 가능한 결과 |
| --- | --- |
| 1 | 모듈 경계·순수 규칙·고정 golden fixture, JVM TDD |
| 2 | 실제 Room atomic commit·revision·receipt·복구·migration |
| 3 | 덱·답·Undo·9화면·Android Back·process 복원 |
| 4 | 두 음성·선호·지연·focus·오프라인 |
| 5 | en/ja UI·언어 선택·20개씩 해설·감수·확장 |
| 6 | 전체 인수·접근성·실기기·release 패키지 |

이는 구현 순서 개요다. 이번 요청은 설계서이며 앱 코드·Gradle 프로젝트·일본어 번들을 만들지 않는다. 향후 구현은 각 단계의 실패 테스트부터 시작한다.

## 12. 기준·검증 경계

- HTML과 PRD의 현재 화면·규칙·자산을 확인했다. 기준 HTML SHA-256은 `1535c506cc894c2ac211f0e6cf6594f53a56c27fa9e46cfa5375340aaae2bec3`다. 이번 설계에서 HTML·학습 코드·음원을 바꾸지 않는다.
- 영어 HTML에는 아직 일본어 UI·언어 설정·일본어 해설이 없다. Android에 추가할 범위를 8절과 PRD 1.1에 명시한다.
- 일본어 예시·150개 케이스는 감수/실행 완료 증거가 아니다. 구현·콘텐츠 제작·기기 검증에서 충족할 기준이다.
- 이번 문서 작업의 확인 결과: 기존 Node 테스트 43개 통과, 설계 테스트 ID 118개 중복 없음, 문서 로컬 링크·코드 블록·프로토타입 해시 대조. Android 테스트를 실행한 결과와 구분한다.
- 정확 버전·applicationId·서명·배포 계정은 착수/배포 설정이다. SDK 호환성과 배포 조건은 시작 시 확인·기록한다.
- 이번 기준으로 설계를 진행하는 데 반드시 사용자 답변이 필요한 제품 결정을 남기지 않았다. 언어별 사람 감수는 출시 필수 조건으로 남는다.


## 13. 현장 미션·온라인 서버 추가 설계

PRD·SRS 1.4 FR-31~36/FM-01~12/AC-33~40의 구조·API·화면·저장·판정 계약은 [현장 미션 추가 설계](2026-10-27-field-mission-design.md)를 따른다. 기존 150개 테스트와 별도로 추가 계획의 T1~T6 테스트를 적용한다. Android 모듈/DI/언어 저장 원칙은 유지하며 server/의 TypeScript Worker만 별도 배포 단위다. 기존 오프라인 학습 범위는 유지한다. 신뢰도 0.9와 학습일 반영 등 작성자 기본안은 추가 설계에 명시되어 있고, 구현/독립 감수 완료를 의미하지 않는다.
