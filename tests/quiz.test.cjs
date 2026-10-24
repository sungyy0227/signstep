const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const L=require('../src/learning.js');
const quizFile=require('node:path').join(__dirname,'../src/quiz.js');
const Q=fs.existsSync(quizFile)?require(quizFile):{};
const cards=['a','b','c','d'].map(id=>({id,category:'food',korean:id}));
const fresh=()=>L.startSession(L.createState(),cards,{mode:'NEW',category:'food'},1);

test('왼쪽은 REVIEW 저장 후 답 확인 대기; 확인 전 다음 카드를 분류할 수 없음',()=>{
  assert.equal(typeof Q.choose,'function','Quiz state transitions must exist');
  const result=Q.choose(fresh(),'a','REVIEW',10);
  assert.equal(L.statusOf(result.state.records.a),'REVIEW');
  assert.equal(result.state.pendingAnswer,'a');
  assert.throws(()=>Q.choose(result.state,'b','KNOWN',20));
  assert.deepEqual(Q.deck(result.state,cards).map(card=>card.id),['a','b','c']);
  const next=Q.acknowledge(result.state);
  assert.equal(next.pendingAnswer,null);
  assert.deepEqual(Q.deck(next,cards).map(card=>card.id),['b','c','d']);
  assert.equal(next.session.cursor,1);
});

test('오른쪽은 답 대기 없이 다음 카드로; 덱 끝에서 가짜 뒷카드를 만들지 않음',()=>{
  assert.equal(typeof Q.choose,'function','Quiz state transitions must exist');
  let state=fresh();
  for(const id of ['a','b','c'])state=Q.choose(state,id,'KNOWN',20).state;
  assert.equal(state.pendingAnswer,null);
  assert.deepEqual(Q.deck(state,cards).map(card=>card.id),['d']);
  state=Q.choose(state,'d','KNOWN',30).state;
  assert.deepEqual(Q.deck(state,cards),[]);
});

test('마지막 왼쪽 카드도 답을 확인한 뒤 완료; Undo는 대기와 분류를 함께 복원',()=>{
  assert.equal(typeof Q.choose,'function','Quiz state transitions must exist');
  let state=fresh();
  for(const id of ['a','b','c'])state=Q.choose(state,id,'KNOWN',20).state;
  const result=Q.choose(state,'d','REVIEW',30);
  assert.equal(result.state.session.state,'COMPLETED');
  assert.equal(result.state.pendingAnswer,'d');
  assert.deepEqual(Q.deck(result.state,cards).map(card=>card.id),['d']);
  assert.equal(Q.acknowledge(result.state).session.state,'COMPLETED');
  const restored=L.undo(result.undo);
  assert.equal(restored.session.state,'ACTIVE');assert.equal(restored.pendingAnswer,null);
  assert.equal(restored.records.d,undefined);
});

test('답 확인 대기는 재시작 후 보존하며 잘못 연결된 답은 손상된 기록으로 처리',()=>{
  assert.equal(typeof Q.choose,'function','Quiz state transitions must exist');
  const result=Q.choose(fresh(),'a','REVIEW',20);
  const restored=L.load({getItem:()=>JSON.stringify(result.state)});
  assert.equal(restored.pendingAnswer,'a');
  const damaged={...restored,pendingAnswer:'d'};
  assert.throws(()=>L.load({getItem:()=>JSON.stringify(damaged)}));
});
