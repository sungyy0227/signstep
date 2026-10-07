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
