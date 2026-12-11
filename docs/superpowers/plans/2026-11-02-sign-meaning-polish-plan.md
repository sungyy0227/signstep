# 간판 해석 상세 화면 정리 Implementation Plan

> **For agentic workers:** Use superpowers:executing-plans to implement this small plan inline. Steps use checkbox syntax.

**Goal:** 해석 화면의 정보 위계를 완성하고 실제 화면을 발표 자료에 반영한다.

**Architecture:** 기존 Compose 공유 SignMeaning 표시만 정리한다. 저장 상세 사진 높이를 조정하고 도메인·데이터·서버는 유지한다.

**Tech Stack:** Kotlin, Compose, 기존 SignSwipeTheme.

**Spec:** docs/superpowers/specs/2026-11-02-sign-meaning-polish-design.md

## Global Constraints
- 기존 미커밋 변경 보존, 커밋·푸시·배포 없음.
- 의미·단어·문맥·언어 안내·저장/삭제 동작을 유지.
- UI 생성 문구를 새로 넣지 않음. 다국어 metadata draft 유지.

## Review Focus
- 긴 원문·상호명이 320dp·200%에서 잘리지 않는다.
- 일본어 설명과 기존 해석 언어 안내가 유지된다.
- 사진이 없는 기록도 설명을 볼 수 있다.
- 삭제와 뒤로 가기 동작이 유지된다.
- PPT 캡처에 원래 사진과 실제 API 응답을 사용하고 실시간/실기기로 오인시키지 않는다.

### Task 1: 공유 의미 표시와 저장 사진
**Files:** Modify android/app/src/main/kotlin/com/koreansignswipe/ui/interpret/InterpretScreen.kt and SavedSignsScreen.kt.
**Interfaces:** SignMeaning(SignInterpretation, String, Boolean), SignDetailScreen 유지.
- [x] 기존 InterpretResultLayoutTest / SavedSignsTest를 회귀 기준으로 삼아 시각적 재배치. RED 없음(가역적 순수 UI 변경).
- [x] :app:check :app:assembleDebug 및 해석·저장 관련 3클래스 계측 검사.
- [x] 20:9 상세 화면을 직접 확인하고 PPT 8페이지 두 이미지를 교체.
- [x] 새 APK·실행 증거·변경 보고서 보관, PPT 최종 확인, 실행 프로세스 종료.
