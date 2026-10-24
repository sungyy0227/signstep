const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const file = path.join(__dirname, '../src/learning.js');
const L = fs.existsSync(file) ? require(file) : {};
const NOW = Date.UTC(2026, 9, 7, 0);
const cards = [
  {id:'t01',category:'transport'}, {id:'t02',category:'transport'},
  {id:'t03',category:'transport'}, {id:'s01',category:'shops'}
];

// Records in the level model (SRS 5.5); Review = level 1–2, Known = level 3–5.
const rec = (level,nextReviewAt,extra={}) => ({level,nextReviewAt,lastStudiedAt:nextReviewAt-1,correctCount:0,wrongCount:0,everMissed:false,...extra});
test('새 학습은 복습 예정 단어를 낮은 단계부터 먼저, 그다음 미학습 순으로 선정', () => {
  const records = {t01:rec(3,NOW), t03:rec(1,NOW)};
  assert.deepEqual(L.selectCards(cards,records,{mode:'NEW',category:'transport'},NOW), ['t03','t01','t02']);
  assert.deepEqual(L.selectCards(cards,records,{mode:'NEW',category:'transport'},NOW-1), ['t02']);
});
test('수동 복습은 기간 전 카드도 포함하며 세션 결과로 범위를 좁힐 수 있음', () => {
  const records = {t01:rec(1,NOW+1),s01:rec(2,NOW+2),t02:rec(3,NOW-5)};
  assert.deepEqual(L.selectCards(cards,records,{mode:'REVIEW'},NOW), ['t01','s01']);
  assert.deepEqual(L.selectCards(cards,records,{mode:'REVIEW',ids:['s01']},NOW), ['s01']);
});
test('후보가 10개 이상이어도 중복 없이 최대 10개만 선정', () => {
  const many = Array.from({length:15},(_,i)=>({id:`c${String(i).padStart(2,'0')}`,category:'transport'}));
  assert.equal(L.selectCards(many,{}, {mode:'NEW',category:'transport'},NOW).length,10);
  assert.deepEqual(L.selectCards(cards,{}, {mode:'BROWSE',ids:['t01','t01','s01','missing']},NOW),['s01','t01']);
});
test('분류는 24시간/7일 복습 시점과 세션 진행을 함께 갱신', () => {
  const initial = L.startSession(L.createState(),cards,{mode:'BROWSE',ids:['t01','t02']},NOW);
  const first = L.classify(initial,'t01','REVIEW',NOW);
  assert.equal(first.state.records.t01.nextReviewAt,NOW+86400000);
  assert.equal(first.state.session.cursor,1);
  const second = L.classify(first.state,'t02','KNOWN',NOW);
  assert.equal(second.state.records.t02.nextReviewAt,NOW+604800000);
  assert.equal(second.state.session.state,'COMPLETED');
  assert.deepEqual(second.state.session.results,{t01:'REVIEW',t02:'KNOWN'});
  assert.deepEqual(initial.records,{});
});
test('Undo는 마지막 카드 완료까지 복원하고 이전 기록도 보존', () => {
  const old = L.createState();
  old.records.t01=rec(3,NOW+1);
  const active = L.startSession(old,cards,{mode:'BROWSE',ids:['t01']},NOW);
  const result = L.classify(active,'t01','REVIEW',NOW);
  assert.deepEqual(L.undo(result.undo),active);
  assert.equal(result.state.session.state,'COMPLETED');
});
test('잘못된 카드 또는 분류 값으로는 상태를 변경할 수 없음', () => {
  const active = L.startSession(L.createState(),cards,{mode:'BROWSE',ids:['t01','t02']},NOW);
  assert.throws(()=>L.classify(active,'t02','KNOWN',NOW));
  assert.throws(()=>L.classify(active,'t01','PASS',NOW));
  assert.equal(active.session.cursor,0);
});
test('사진 건너뛰기는 학습 기록 없이 제외 사유를 보존', () => {
  const active = L.startSession(L.createState(),cards,{mode:'BROWSE',ids:['t01','t02']},NOW);
  const next = L.skip(active,'t01');
  assert.deepEqual(next.records,{});
  assert.deepEqual(next.session.cardIds,['t02']);
  assert.equal(next.session.cursor,0);
  assert.deepEqual(next.session.excludedCards,[{id:'t01',reason:'IMAGE_UNAVAILABLE'}]);
});
test('저장 실패는 기존 기록과 세션을 변형하지 않음; 성공은 단일 JSON 저장', () => {
  const before = L.startSession(L.createState(),cards,{mode:'BROWSE',ids:['t01']},NOW);
  const next = L.classify(before,'t01','REVIEW',NOW).state;
  assert.throws(()=>L.persist({setItem(){throw new Error('quota');}},next));
  assert.equal(before.session.cursor,0);
  assert.deepEqual(before.records,{});
  let saved;
  L.persist({setItem(key,value){saved=JSON.parse(value);}},next);
  assert.equal(saved.records.t01.level,1);assert.equal(L.statusOf(saved.records.t01),'REVIEW');
  assert.equal(saved.session.cursor,1);
});

test('필수 필드 또는 진행 결과가 손상된 세션은 읽기 오류로 처리', () => {
  const active=L.startSession(L.createState(),cards,{mode:'BROWSE',ids:['t01','t02']},NOW);
  for (const mutate of [s=>delete s.origin,s=>delete s.excludedCards,s=>{s.cursor=1;},s=>{s.cardIds=['t01','t01'];}]) {
    const broken=L.copy(active); mutate(broken.session);
    assert.throws(()=>L.load({getItem:()=>JSON.stringify(broken)}),'손상된 세션을 정상 상태로 읽으면 안 됨');
  }
  assert.deepEqual(L.load({getItem:()=>JSON.stringify(active)}),active);
});

// Study days use the device's local calendar, so fixtures are built from local dates.
const at = (y,m,d,h=12,min=0) => new Date(y,m-1,d,h,min).getTime();
function classifyOn(state,id,status,when){ return L.classify(L.startSession(state,cards,{mode:'BROWSE',ids:[id]},when),id,status,when); }

test('그날 첫 분류가 학습일을 만들고 같은 날 분류는 수만 늘림', () => {
  let s=classifyOn(L.createState(),'t01','KNOWN',at(2026,10,24,9)).state;
  s=classifyOn(s,'t02','REVIEW',at(2026,10,24,21)).state;
  assert.deepEqual(s.studyDays,{'2026-10-24':2});
  const info=L.streak(s.studyDays,at(2026,10,24,22));
  assert.equal(info.current,1);assert.equal(info.todayCount,2);assert.equal(info.goalMet,false);
});

test('현지 자정을 기준으로 날짜가 나뉨', () => {
  let s=classifyOn(L.createState(),'t01','KNOWN',at(2026,10,23,23,59)).state;
  s=classifyOn(s,'t02','KNOWN',at(2026,10,24,0,1)).state;
  assert.deepEqual(s.studyDays,{'2026-10-23':1,'2026-10-24':1});
});

test('어제까지 이어졌으면 오늘 학습 전에도 연속 유지, 이틀 비면 0', () => {
  const days={'2026-10-20':3,'2026-10-21':1,'2026-10-22':10,'2026-10-23':2};
  assert.equal(L.streak(days,at(2026,10,24,8)).current,4);
  assert.equal(L.streak({...days,'2026-10-24':1},at(2026,10,24,8)).current,5);
  assert.equal(L.streak(days,at(2026,10,25,8)).current,0);
});

test('최고 연속은 여러 구간 중 가장 긴 구간이며 달·해 경계를 넘어도 이어짐', () => {
  const days={'2025-12-30':1,'2025-12-31':1,'2026-01-01':1,'2026-01-02':1,'2026-03-05':1,'2026-03-06':1};
  assert.equal(L.streak(days,at(2026,3,6)).best,4);
  assert.equal(L.streak(days,at(2026,3,6)).current,2);
});

test('Undo는 그날 수까지 되돌려 유일한 분류였다면 학습일이 사라짐', () => {
  const before=L.startSession(L.createState(),cards,{mode:'BROWSE',ids:['t01']},at(2026,10,24));
  const result=L.classify(before,'t01','KNOWN',at(2026,10,24));
  assert.equal(result.state.studyDays['2026-10-24'],1);
  const restored=L.undo(result.undo);
  assert.equal(restored.studyDays['2026-10-24'],undefined);
  assert.equal(L.streak(restored.studyDays,at(2026,10,24)).current,0);
});

test('하루 목표 10장을 채우면 목표 달성', () => {
  assert.equal(L.streak({'2026-10-24':10},at(2026,10,24)).goalMet,true);
  assert.equal(L.streak({'2026-10-24':9},at(2026,10,24)).goalMet,false);
});

test('이번 주는 월요일부터 7일', () => {
  assert.deepEqual(L.weekKeys(at(2026,10,24)),['2026-10-19','2026-10-20','2026-10-21','2026-10-22','2026-10-23','2026-10-24','2026-10-25']);
  assert.equal(L.weekKeys(at(2026,10,19))[0],'2026-10-19');
  assert.equal(L.weekKeys(at(2026,10,25))[0],'2026-10-19');
});

test('학습일이 없던 예전 저장은 빈 기록으로 읽고, 형식이 깨진 학습일은 읽기 오류', () => {
  const old=L.createState();delete old.studyDays;
  assert.deepEqual(L.load({getItem:()=>JSON.stringify(old)}).studyDays,{});
  for (const bad of [[],{'24-10-2026':1},{'2026-10-24':0},{'2026-10-24':1.5}]) {
    assert.throws(()=>L.load({getItem:()=>JSON.stringify({...L.createState(),studyDays:bad})}));
  }
});

test('초기화 상태에는 학습일이 없음', () => {
  assert.deepEqual(L.createState().studyDays,{});
});

// ---- Memory levels (SRS 5.5) ----
const DAY=86400000;
test('스와이프 최초 정답은 3단계·7일, 최초 오답은 1단계·1일', () => {
  const known=L.applyAnswer(undefined,true,'SWIPE',NOW);
  assert.deepEqual([known.record.level,known.record.nextReviewAt,known.record.correctCount,known.record.everMissed],[3,NOW+7*DAY,1,false]);
  assert.deepEqual([known.entry.fromLevel,known.entry.toLevel,known.entry.previousNextReviewAt],[0,3,null]);
  const missed=L.applyAnswer(undefined,false,'SWIPE',NOW);
  assert.deepEqual([missed.record.level,missed.record.nextReviewAt,missed.record.wrongCount,missed.record.everMissed],[1,NOW+DAY,1,true]);
});

test('퀴즈 최초 정답은 2단계·3일(우연히 맞힐 수 있음), 최초 오답은 1단계', () => {
  assert.deepEqual([L.applyAnswer(undefined,true,'QUIZ',NOW).record.level,L.applyAnswer(undefined,true,'QUIZ',NOW).record.nextReviewAt],[2,NOW+3*DAY]);
  assert.equal(L.applyAnswer(undefined,false,'QUIZ',NOW).record.level,1);
});

test('예정일이 된 뒤 정답이면 한 단계씩 오르고 간격은 1·3·7·14·30일', () => {
  const expected=[[2,3],[3,7],[4,14],[5,30],[5,30]];
  let record=L.applyAnswer(undefined,false,'SWIPE',NOW).record, at=NOW;
  for (const [level,days] of expected) {
    at=record.nextReviewAt;
    record=L.applyAnswer(record,true,'SWIPE',at).record;
    assert.deepEqual([record.level,record.nextReviewAt],[level,at+days*DAY]);
  }
});

test('예정일 전 정답은 단계·다음 복습을 바꾸지 않지만 정답 횟수·이력은 남김(같은 날 부풀림 방지)', () => {
  let record=L.applyAnswer(undefined,true,'SWIPE',NOW).record;
  for (let i=1;i<=3;i++) {
    const out=L.applyAnswer(record,true,'QUIZ',NOW+i*1000);
    assert.deepEqual([out.record.level,out.record.nextReviewAt],[3,NOW+7*DAY]);
    assert.deepEqual([out.entry.fromLevel,out.entry.toLevel],[3,3]);
    record=out.record;
  }
  assert.equal(record.correctCount,4);
});

test('어느 단계에서든 오답이면 1단계·1일로 초기화하고 오답 이력을 남김', () => {
  for (const level of [1,2,3,4,5]) {
    const out=L.applyAnswer(rec(level,NOW+DAY),false,'QUIZ',NOW);
    assert.deepEqual([out.record.level,out.record.nextReviewAt,out.record.everMissed,out.record.wrongCount],[1,NOW+DAY,true,1]);
  }
});

test('간격과 시작 단계는 한 곳의 설정에서 나옴', () => {
  assert.deepEqual([...L.MEMORY.intervalsDays],[0,1,3,7,14,30]);
  assert.deepEqual({...L.MEMORY.startOnCorrect},{SWIPE:3,QUIZ:2});
  assert.equal(L.MEMORY.startOnWrong,1);
  assert.ok(Object.isFrozen(L.MEMORY));
});

test('분류는 이력 한 건을 남기고 Undo는 단계·누적·이력·학습일을 함께 되돌림', () => {
  const active=L.startSession(L.createState(),cards,{mode:'BROWSE',ids:['t01']},NOW);
  const result=L.classify(active,'t01','REVIEW',NOW);
  assert.equal(result.state.history.length,1);
  assert.deepEqual({...result.state.history[0]},{cardId:'t01',method:'SWIPE',correct:false,at:NOW,fromLevel:0,toLevel:1,previousNextReviewAt:null,nextReviewAt:NOW+DAY});
  const restored=L.undo(result.undo);
  assert.deepEqual(restored.records,{});assert.deepEqual(restored.history,[]);assert.deepEqual(restored.studyDays,{});
});

test('퀴즈 답(study)은 세션을 건드리지 않고 단계·이력·학습일만 갱신', () => {
  const active=L.startSession(L.createState(),cards,{mode:'BROWSE',ids:['t01','t02']},NOW);
  const after=L.study(active,'s01',true,'QUIZ',NOW);
  assert.deepEqual(after.session,active.session);
  assert.equal(after.records.s01.level,2);
  assert.equal(after.history.at(-1).method,'QUIZ');
  assert.equal(after.studyDays[L.dayKey(NOW)],1);
  assert.deepEqual(active.records,{});
});

test('Review는 1~2단계, Known은 3~5단계로 계산', () => {
  assert.deepEqual([1,2,3,4,5].map(level=>L.statusOf(rec(level,NOW))),['REVIEW','REVIEW','KNOWN','KNOWN','KNOWN']);
  assert.equal(L.statusOf(undefined),null);
});

// ---- Migration from version 1 (SRS 7, AC-30) ----
const v1={version:1,onboarding:true,session:null,pendingAnswer:null,studyDays:{'2026-10-20':3},
  records:{t01:{status:'REVIEW',lastClassifiedAt:NOW-5,nextReviewAt:NOW+DAY},t02:{status:'KNOWN',lastClassifiedAt:NOW-9,nextReviewAt:NOW+7*DAY}}};

test('버전 1의 REVIEW는 1단계·오답 이력, KNOWN은 3단계로 날짜를 보존하고 이력은 만들지 않음', () => {
  const loaded=L.load({getItem:()=>JSON.stringify(v1)});
  assert.equal(loaded.version,2);
  assert.deepEqual(loaded.records.t01,{level:1,nextReviewAt:NOW+DAY,lastStudiedAt:NOW-5,correctCount:0,wrongCount:0,everMissed:true});
  assert.deepEqual(loaded.records.t02,{level:3,nextReviewAt:NOW+7*DAY,lastStudiedAt:NOW-9,correctCount:0,wrongCount:0,everMissed:false});
  assert.deepEqual(loaded.history,[]);
  assert.deepEqual(loaded.studyDays,{'2026-10-20':3});
});

test('마이그레이션 결과를 다시 읽어도 변환이 반복되지 않음', () => {
  const once=L.load({getItem:()=>JSON.stringify(v1)});
  const twice=L.load({getItem:()=>JSON.stringify(once)});
  assert.deepEqual(twice,once);
});

test('손상된 단계·이력은 읽기 오류로 처리', () => {
  const good=L.load({getItem:()=>JSON.stringify(v1)});
  for (const mutate of [s=>{s.records.t01.level=6;},s=>{s.records.t01.everMissed='yes';},s=>{s.history=[{cardId:'t01'}];},s=>{delete s.history;}]) {
    const broken=L.copy(good);mutate(broken);
    assert.throws(()=>L.load({getItem:()=>JSON.stringify(broken)}));
  }
});
