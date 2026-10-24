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

test('복습 정각에 REVIEW → 미학습 → KNOWN 순으로 새 학습 선정', () => {
  const records = {t01:{status:'KNOWN',nextReviewAt:NOW}, t03:{status:'REVIEW',nextReviewAt:NOW}};
  assert.deepEqual(L.selectCards(cards,records,{mode:'NEW',category:'transport'},NOW), ['t03','t02','t01']);
  assert.deepEqual(L.selectCards(cards,records,{mode:'NEW',category:'transport'},NOW-1), ['t02']);
});
test('수동 복습은 기간 전 카드도 포함하며 세션 결과로 범위를 좁힐 수 있음', () => {
  const records = {t01:{status:'REVIEW',nextReviewAt:NOW+1},s01:{status:'REVIEW',nextReviewAt:NOW+2}};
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
  old.records.t01={status:'KNOWN',lastClassifiedAt:NOW-1,nextReviewAt:NOW+1};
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
  assert.equal(saved.records.t01.status,'REVIEW');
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
