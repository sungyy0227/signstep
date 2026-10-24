const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const vm=require('node:vm');
const L=require('../src/learning.js');
const M=require('../src/mcq.js');
const bank=require('../src/quiz-bank.js');
const ctx={window:{}};vm.createContext(ctx);vm.runInContext(fs.readFileSync(path.join(__dirname,'../src/content.js'),'utf8'),ctx);
const cards=JSON.parse(JSON.stringify(ctx.window.SignContent.cards));
const NOW=Date.UTC(2026,9,7,0);
const DAY=86400000;
const seeded=seed=>()=>((seed=(seed*1103515245+12345)%2147483648)/2147483648);
const rec=(level,nextReviewAt,extra={})=>({level,nextReviewAt,lastStudiedAt:NOW-1,correctCount:0,wrongCount:0,everMissed:false,...extra});
const byId=Object.fromEntries(cards.map(c=>[c.id,c]));

test('문항 은행은 모든 단어에 정의형·상황형 영어 문항이 있고 한국어 정답을 노출하지 않음',()=>{
  assert.deepEqual(M.validateBank(cards,bank),[]);
  for(const card of cards)assert.deepEqual(bank.questions.filter(q=>q.cardId===card.id).map(q=>q.type).sort(),['DEFINITION','SITUATION']);
  assert.ok(bank.questions.every(q=>q.reviewStatus==='draft'),'AI 초안은 사람 검수 전까지 draft');
});

test('문항 검사는 한국어가 섞인 문항과 없는 단어를 연결한 문항을 잡아냄',()=>{
  const broken={questions:[{id:'x',cardId:'g01',type:'DEFINITION',prompt:'커피 sign'},{id:'y',cardId:'zz',type:'DEFINITION',prompt:'Hi'}],confusable:[['g01','nope']]};
  assert.equal(M.validateBank(cards,broken).length,3);
});

test('기본 10문항, 한 퀴즈에 같은 단어는 한 번, 서로 다른 보기 4개 중 정답 하나',()=>{
  for(let seed=1;seed<=30;seed++){
    const quiz=M.buildQuiz(cards,bank,{},{mode:'RANDOM'},seeded(seed));
    assert.equal(quiz.questions.length,M.DEFAULT_LENGTH);
    assert.equal(new Set(quiz.questions.map(q=>q.cardId)).size,quiz.questions.length);
    for(const q of quiz.questions){
      assert.equal(q.options.length,4);assert.equal(new Set(q.options).size,4);
      assert.equal(q.optionIds[q.answerIndex],q.cardId);
      assert.equal(q.options.filter(word=>word===byId[q.cardId].korean).length,1);
      assert.ok(!/[가-힣]/.test(q.prompt));
    }
  }
});

test('정답 위치는 무작위로 네 자리 모두에 나옴',()=>{
  const positions=new Set();
  for(let seed=1;seed<=20;seed++)for(const q of M.buildQuiz(cards,bank,{},{mode:'RANDOM'},seeded(seed)).questions)positions.add(q.answerIndex);
  assert.deepEqual([...positions].sort(),[0,1,2,3]);
});

test('오답 보기는 같은 카테고리에서 먼저 고르고 혼동 단어는 넣지 않음',()=>{
  for(let seed=1;seed<=50;seed++){
    const picked=M.pickDistractors(byId.g01,cards,bank,seeded(seed));
    assert.ok(picked.every(c=>c.category==='food'));
    assert.ok(!picked.some(c=>c.id==='g09'),'커피와 찻집은 서로의 오답 보기가 아님');
    const gifts=M.pickDistractors(byId.g12,cards,bank,seeded(seed)).map(c=>c.id);
    assert.ok(!gifts.includes('g13')&&!gifts.includes('g20'));
  }
});

test('같은 카테고리 단어가 모자라면 다른 카테고리에서 채움',()=>{
  const picked=M.pickDistractors(byId.g20,cards,bank,seeded(3));
  assert.deepEqual(picked.filter(c=>c.category==='places').map(c=>c.id).sort(),['g15','g18']);
  assert.equal(picked.filter(c=>c.category!=='places').length,1);
  assert.ok(!picked.some(c=>c.id==='g12'));
});

test('보기 4개를 만들 수 없는 문제는 출제하지 않고 모자란 수를 알림',()=>{
  const few=cards.slice(0,3);
  const quiz=M.buildQuiz(few,bank,{},{mode:'RANDOM'},seeded(1));
  assert.deepEqual(quiz.questions,[]);
  assert.equal(quiz.shortfall,10);
  assert.equal(M.pickDistractors(few[0],few,bank,seeded(1)),null);
});

test('Mistake Quiz는 오답 이력이 있는 1~2단계 단어만, 기존 REVIEW 이전분도 포함',()=>{
  const migrated=L.migrateV1({version:1,onboarding:true,records:{g03:{status:'REVIEW',lastClassifiedAt:NOW,nextReviewAt:NOW+DAY}},session:null,pendingAnswer:null});
  const records={...migrated.records,g04:rec(2,NOW,{everMissed:true}),g05:rec(2,NOW),g06:rec(3,NOW,{everMissed:true})};
  assert.deepEqual(M.candidates(cards,bank,records,{mode:'MISTAKE'}).sort(),['g03','g04']);
  const quiz=M.buildQuiz(cards,bank,records,{mode:'MISTAKE'},seeded(2));
  assert.equal(quiz.questions.length,2);assert.equal(quiz.shortfall,8);
  assert.deepEqual(M.candidates(cards,bank,{},{mode:'MISTAKE'}),[]);
});

test('카테고리 퀴즈는 그 카테고리 단어만 문제로 냄',()=>{
  const quiz=M.buildQuiz(cards,bank,{},{mode:'CATEGORY',category:'shops'},seeded(4));
  assert.equal(quiz.questions.length,7);
  assert.ok(quiz.questions.every(q=>byId[q.cardId].category==='shops'));
  assert.throws(()=>M.candidates(cards,bank,{},{mode:'WHATEVER'}));
});

const oneQuestion=(state,id)=>({...M.buildQuiz(cards,bank,state.records,{mode:'RANDOM'},seeded(1)),questions:[{cardId:id,type:'DEFINITION',prompt:'x',options:['a','b','c','d'],optionIds:[id,'x','y','z'],answerIndex:0}]});

test('퀴즈 정답·오답은 기억 단계 규칙(첫 정답 2단계, 첫 오답 1단계, 예정일 정답 +1, 이른 정답 유지)을 따름',()=>{
  const fresh=L.createState();
  assert.equal(M.answer(oneQuestion(fresh,'g01'),fresh,0,NOW).state.records.g01.level,2);
  assert.equal(M.answer(oneQuestion(fresh,'g01'),fresh,1,NOW).state.records.g01.level,1);
  const due={...fresh,records:{g01:rec(2,NOW)}};
  const raised=M.answer(oneQuestion(due,'g01'),due,0,NOW).state.records.g01;
  assert.deepEqual([raised.level,raised.nextReviewAt],[3,NOW+7*DAY]);
  const early={...fresh,records:{g01:rec(4,NOW+DAY)}};
  const kept=M.answer(oneQuestion(early,'g01'),early,0,NOW).state.records.g01;
  assert.deepEqual([kept.level,kept.nextReviewAt],[4,NOW+DAY]);
  const top={...fresh,records:{g01:rec(5,NOW)}};
  const max=M.answer(oneQuestion(top,'g01'),top,0,NOW).state.records.g01;
  assert.deepEqual([max.level,max.nextReviewAt],[5,NOW+30*DAY]);
  const missed=M.answer(oneQuestion(top,'g01'),top,2,NOW).state.records.g01;
  assert.deepEqual([missed.level,missed.nextReviewAt,missed.everMissed],[1,NOW+DAY,true]);
});

test('답은 확정 즉시 이력·학습일에 저장되고 같은 문제에 두 번 답할 수 없음',()=>{
  const state=L.createState();
  const out=M.answer(oneQuestion(state,'g02'),state,0,NOW);
  assert.deepEqual([out.state.history.length,out.state.history[0].method,out.state.studyDays[L.dayKey(NOW)]],[1,'QUIZ',1]);
  assert.throws(()=>M.answer(out.run,out.state,0,NOW),/already answered/);
  assert.throws(()=>M.advance(oneQuestion(state,'g02')),/Answer the question first/);
  assert.throws(()=>M.answer(oneQuestion(state,'g02'),state,4,NOW),/Invalid choice/);
  const done=M.advance(out.run);
  assert.equal(M.finished(done),true);
});

test('정답률은 이번 퀴즈 답만으로 계산하고 단계 변화와 무관',()=>{
  let state={...L.createState(),records:{g01:rec(5,NOW+DAY)}};
  let run=M.buildQuiz(cards,bank,state.records,{mode:'RANDOM',length:4},seeded(9));
  const choices=run.questions.map((q,i)=>i===0?(q.answerIndex+1)%4:q.answerIndex);
  for(const choice of choices){const out=M.answer(run,state,choice,NOW);state=out.state;run=M.advance(out.run);}
  const s=M.summary(run);
  assert.deepEqual([s.total,s.correct,s.rate],[4,3,75]);
  assert.deepEqual(s.wrongIds,[run.questions[0].cardId]);
});

test('단어 수를 20개로 고정하지 않음: 늘어난 데이터와 원하는 문항 수를 그대로 처리',()=>{
  const many=Array.from({length:30},(_,i)=>({id:'w'+i,category:i%2?'a':'b',korean:'단어'+i,meaning:'Word '+i}));
  const bigBank={questions:many.map(c=>({id:c.id+'-def',cardId:c.id,type:'DEFINITION',prompt:'Meaning '+c.id})),confusable:[]};
  assert.deepEqual(M.validateBank(many,bigBank),[]);
  assert.equal(M.buildQuiz(many,bigBank,{},{mode:'RANDOM'},seeded(5)).questions.length,10);
  assert.equal(M.buildQuiz(many,bigBank,{},{mode:'RANDOM',length:25},seeded(5)).questions.length,25);
});
