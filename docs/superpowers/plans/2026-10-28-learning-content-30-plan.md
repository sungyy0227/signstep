# Phase 22 — 30단어 완결 학습 묶음 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Android에 자주 쓰는 30단어를 사진·새 음성·4언어 해설·문제로 완결한다.

**Architecture:** 기존 카탈로그·설명·문제·오디오 포트를 재사용한다. 단어 ID를 안정적으로 유지하고, 음원 하나의 두 재생 속도를 제공한다. 삭제된 학습 카드는 영속 기록을 보존하며 세션만 안전하게 정합화한다.

**Tech Stack:** Kotlin, Room, Media3, JSON assets, 내장 imagegen, Gemini 3.8 Flash-Lite TTS.

**Spec:** [설계](../specs/2026-10-28-learning-content-30-design.md)

## Global Constraints

- Android 전용, HTML 기존 데이터와 독립. 서버·결제 정책·미션 내용은 바꾸지 않는다.
- 3분류×10단어, 1사진/1물리 음원, 4언어 각 2문제/단어.
- 일반 1.0/느림 0.8·피치 1.0. 사람 감수는 draft 유지.
- API 키·토큰은 산출물에 포함하지 않는다. 커밋·푸시는 요청 전 수행하지 않는다.

## Review Focus

- 삭제된 단어가 현재 질문/해설 대기인 구버전 세션: 막힘·오저장 없이 복구.
- 비슷한 뜻의 보기: 정답이 둘인 문제 방지.
- 간판 긴 한글 단어: 오자/잘림을 시각 검수.
- 짧은 TTS: 형식 통과와 발음 정확도를 구분.
- 기존 음성 선택값과 오프라인 최초 실행: 파일 중복 없이 호환.

## 22A 카탈로그와 문제

- [x] `LearningCatalog30ContractTest`로 기존 20자산 RED 확인 후 원천30·자산·4언어 문제를 구현한다.
- [x] `BundledCatalogAdapterTest`, `QuizBankValidatorTest`, `ChineseContentTest`를 현재 카탈로그 기준으로 검증하고 도메인 fixture20은 보존한다.
- [x] 설치된 APK의 `LocalizationAssetsTest`에서 30카드·60문제·4언어 오프라인을 검증한다.

## 22B 생성 사진과 음성

- [x] 내장 이미지 생성 30장을 생성·시각 검수하고 `assets/scenes` JPEG와 카탈로그 해시를 갱신한다.
- [x] 단일 새 음성30·일반/느림 공유 파일을 생성한다. 오디오 포트·설정 문구·재생률을 바꾸고 RED/GREEN·디코딩을 검증한다.
- [x] 패키지 검사를 30사진·30물리 음원과 각 카드 연결 기준으로 수정하고 실제 APK/AAB를 검사한다.

## 22C 업그레이드·최종 회귀

- [x] 삭제 ID가 pending/current인 활성 세션을 RED로 재현 후 최소 정합화를 구현한다. 완료 요약과 재학습도 검증한다.
- [x] `:domain:check :data:check :app:check :app:assembleDebug` 및 API26 data/app 계측을 실행한다.
- [x] 감수 CSV를 실제 바이트에 맞춰 draft로 갱신하고 PRD·README·AGENTS·Phase22보고서에 실제 결과와 미완료 gate를 기록한다.
- [x] 최종 APK·해시·사진 검토 갤러리를 전달한다. 커밋은 사용자 요청 전 보류한다.

## 이전 실행 상태 (2026-10-28)

콘텐츠·사진·업그레이드·UI검사는 완료했고 최종 C음원은8/30개에서 무료 일일 한도로 대기한다. 사용자 선택대로 10월29일16:10KST 후속자동실행(c-22)에서 같은C로22개를 이어 생성한다. 묶음생성과무음분리 원본/프레임/해시검증을 사용해 호출을 줄인다. 음원30완결 계약·최종APK/AAB검사는 아직완료하지않았으므로 해당체크박스는 열어둔다. 부분검사와최종검사를 구분한 결과는 Phase22보고서에 있다.

## 최종 상태 (2026-10-29)

C30 생성·적용, Node107·0/JVM386·0/API26data49·0/관련앱4·0/패키지3·0 완료. 이전8개 대기 기록은 이력이며 c-22는 삭제했다. 사용자 요청으로 추가작업·프로세스는종료한다. 보고서에 실제 검증 범위를 구분했다.
