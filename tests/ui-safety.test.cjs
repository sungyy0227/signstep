const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const vm=require('node:vm');
const path=require('node:path');
const L=require('../src/learning.js');
const A=require('../src/audio.js');
const Q=require('../src/quiz.js');
const M=require('../src/mcq.js');

// Only the platform boundary is simulated; this executes the real UI event handler.
function harness(storage,options={}) {
  const handlers={};
  const modal={showModal(){},close(){},addEventListener(){},querySelector(){return {addEventListener(){}};}};
  const scroll={scrollTop:0};
  let imageFailure;
  const screen={innerHTML:'',dataset:{},querySelector(selector){return selector==='.content'?scroll:null;},querySelectorAll(selector){return selector==='[data-image]'&&this.innerHTML.includes('data-image=')?[{dataset:{image:'shelter'},addEventListener(name,callback){imageFailure=callback;}}]:[];},addEventListener(name,handler){handlers[name]=handler;}};
  const overlay={innerHTML:'',querySelector(){return modal;},querySelectorAll(){return [];},addEventListener(name,handler){handlers[name]=handler;}};
  const document={activeElement:null,querySelector(selector){return selector==='#screen'?screen:overlay;}};
  const players=[];let speech;
  const audioBoundary={createController(input){speech=A.createController({...input,createAudio(){const listeners={};const player={paused:true,currentTime:0,play(){this.paused=false;listeners.playing?.();return Promise.resolve();},pause(){this.paused=true;},addEventListener(name,callback){listeners[name]=callback;},removeEventListener(name){delete listeners[name];}};players.push(player);return player;}});return speech;}};
  const context={window:{SignLearning:L,SignQuiz:Q,SignMCQ:M,SignQuizBank:options.bank||{questions:[],confusable:[]},SignAudio:audioBoundary,SignSpeech:options.speech||{cards:options.assets||{}},SignPhotos:{shelter:{data:'data:image/jpeg;base64,'}},SignContent:options.content||{cards:[],categories:[]},addEventListener(){}},document,localStorage:storage,history:{pushState(){},replaceState(){}},setTimeout:(callback,ms=0)=>{if(ms<1000)callback();},Intl,Date,Set,console};
  vm.runInNewContext(fs.readFileSync(path.join(__dirname,'../src/app.js'),'utf8'),context);
  return {click(action,data={}){handlers.click({target:{closest:()=>({dataset:{action,...data},disabled:false})}});},failPhoto(){imageFailure();},screen,overlay,scroll,players,getSpeechState:()=>speech.getState()};
}

test('기록 읽기 실패 상태에서 안내 완료 동작이 원본을 덮어쓰지 않음',()=>{
  const saved=[];
  const app=harness({getItem(){throw new Error('temporary read failure');},setItem(key,value){saved.push(value);}});
  app.click('onboarding-done');
  assert.deepEqual(saved,[]);
});

test('화면 이동 후 돌아오면 이전 목록 스크롤 위치를 복원',()=>{
  const app=harness({getItem:()=>JSON.stringify({...L.createState(),onboarding:true}),setItem(){}});
  app.scroll.scrollTop=240;
  app.click('records');
  assert.equal(app.scroll.scrollTop,0);
  app.scroll.scrollTop=70;
  app.click('home');
  assert.equal(app.scroll.scrollTop,240);
});

test('사진 오류 카드를 듣다가 건너뛰면 음성이 중지되고 다음 카드로 이동',()=>{
  const cards=[{id:'t01',category:'transport',photo:'shelter',korean:'커피'},{id:'t02',category:'transport',photo:'shelter',korean:'약국'}];
  const initial=L.startSession({...L.createState(),onboarding:true},cards,{mode:'NEW',category:'transport'},Date.now());
  const app=harness({getItem:()=>JSON.stringify(initial),setItem(){}},{content:{cards,categories:[{id:'transport',name:'Transport'}]},assets:{t01:{data:'data:audio/mpeg;base64,test'}}});
  app.click('continue');app.failPhoto();assert.ok(app.screen.innerHTML.includes('Image unavailable'));
  app.click('audio',{audioId:'t01'});
  assert.equal(app.players[0].paused,false);
  app.click('skip');
  assert.ok(app.screen.innerHTML.includes('Sign 1 of 1'));
  assert.equal(app.players[0].paused,true);
  assert.deepEqual(app.getSpeechState(),{cardId:null,status:'IDLE'});
});

function quizHarness(count=3){
  const cards=Array.from({length:count},(_,i)=>({id:'q'+i,photo:'shelter',category:'food',korean:'표현'+i,meaning:'SECRET_MEANING_'+i,context:'SECRET_CONTEXT_'+i,location:'Seoul'}));
  let saved=L.startSession({...L.createState(),onboarding:true},cards,{mode:'NEW',category:'food'},1),fail=false;
  const storage={getItem:()=>JSON.stringify(saved),setItem(key,value){if(fail)throw new Error('full');saved=JSON.parse(value);}};
  const content={cards,categories:[{id:'food',name:'Food'}]};
  const app=harness(storage,{content});app.click('continue');
  return {app,storage,content,getSaved:()=>saved,setFailure:value=>fail=value};
}

test('학습은 정답을 숨기고 실제 다음 카드 두 장을 덱으로 제공; 왼쪽 후에만 답 표시',()=>{
  const h=quizHarness();
  assert.doesNotMatch(h.app.screen.innerHTML,/SECRET_MEANING|SECRET_CONTEXT|Show meaning/);
  assert.equal((h.app.screen.innerHTML.match(/class="deck-preview"/g)||[]).length,2);
  h.app.click('mark-review');
  assert.equal(h.getSaved().pendingAnswer,'q0');
  assert.match(h.app.overlay.innerHTML,/SECRET_MEANING_0/);
  const before=JSON.stringify(h.getSaved());h.app.click('mark-known');
  assert.equal(JSON.stringify(h.getSaved()),before);
  h.app.click('answer-continue');
  assert.equal(h.getSaved().pendingAnswer,null);assert.match(h.app.screen.innerHTML,/Sign 2 of 3/);
  assert.equal((h.app.screen.innerHTML.match(/class="deck-preview"/g)||[]).length,1);
});

test('왼쪽 저장 실패는 정답 팝업 없이 같은 카드 유지; 답 확인 저장 실패는 팝업 유지',()=>{
  const h=quizHarness();h.setFailure(true);h.app.click('mark-review');
  assert.equal(h.getSaved().session.cursor,0);assert.doesNotMatch(h.app.overlay.innerHTML,/answer-dialog/);
  h.setFailure(false);h.app.click('retry');
  assert.equal(h.getSaved().pendingAnswer,'q0');
  h.setFailure(true);h.app.click('answer-continue');
  assert.equal(h.getSaved().pendingAnswer,'q0');assert.match(h.app.overlay.innerHTML,/SECRET_MEANING_0/);
  h.setFailure(false);h.app.click('retry');
  assert.equal(h.getSaved().pendingAnswer,null);assert.equal(h.getSaved().session.cursor,1);
});

test('마지막 왼쪽의 답 확인 전에는 요약을 제공하지 않고 재시작해도 답을 복구',()=>{
  const h=quizHarness(1);h.app.click('mark-review');
  assert.equal(h.app.screen.dataset.route,'learn');assert.match(h.app.overlay.innerHTML,/See my results/);
  const restarted=harness(h.storage,{content:h.content});
  assert.equal(restarted.screen.dataset.route,'learn');assert.match(restarted.overlay.innerHTML,/SECRET_MEANING_0/);
  restarted.click('answer-continue');
  assert.equal(restarted.screen.dataset.route,'summary');assert.equal(h.getSaved().pendingAnswer,null);
});

test('읽기 실패 재시도 후 미확인 답을 복구하고 확인하면 다음 카드로 진행',()=>{
  const h=quizHarness();h.app.click('mark-review');
  let failed=false;
  const storage={...h.storage,getItem(){if(!failed){failed=true;throw new Error('temporary read failure');}return h.storage.getItem();}};
  const restarted=harness(storage,{content:h.content});
  assert.equal(restarted.screen.dataset.route,'home');
  restarted.click('read-retry');
  assert.equal(restarted.screen.dataset.route,'learn');
  assert.match(restarted.overlay.innerHTML,/SECRET_MEANING_0/);
  restarted.click('answer-continue');
  assert.equal(restarted.screen.dataset.route,'learn');
  assert.match(restarted.screen.innerHTML,/Sign 2 of 3/);
  assert.equal(h.getSaved().pendingAnswer,null);
});

test('설정에서 Gemini 목소리를 고르면 재생을 멈추고 그 목소리 음원만 사용하며 선택을 기억',()=>{
  const cards=[{id:'t01',category:'transport',photo:'shelter',korean:'커피'},{id:'t02',category:'transport',photo:'shelter',korean:'약국'}];
  const speech={voices:[{id:'typecast',provider:'Typecast',voice_name:'부끄',cards:{t01:{data:'data:audio/mpeg;base64,tc'},t02:{data:'data:audio/mpeg;base64,tc2'}}},{id:'gemini',provider:'Gemini',voice_name:'Kore',cards:{t01:{data:'data:audio/wav;base64,gm'}}}]};
  const stored={};
  const storage={getItem:key=>key in stored?stored[key]:JSON.stringify({...L.createState(),onboarding:true}),setItem(key,value){stored[key]=value;}};
  const app=harness(storage,{content:{cards,categories:[{id:'transport',name:'Transport'}]},speech});
  app.click('settings');
  assert.match(app.screen.innerHTML,/Korean voice/);assert.match(app.screen.innerHTML,/aria-pressed="true">부끄 · Typecast/);
  app.click('audio',{audioId:'t01'});assert.equal(app.players[0].paused,false);
  app.click('voice',{voice:'gemini'});
  assert.equal(app.players[0].paused,true);
  assert.match(app.screen.innerHTML,/aria-pressed="true">Kore · Gemini/);
  assert.match(app.screen.innerHTML,/1 of 2 signs have audio in this voice/);
  assert.equal(stored['korean-sign-swipe-voice'],'gemini');
  app.click('audio',{audioId:'t02'});
  assert.equal(app.players.length,1,'Typecast audio must not fill a missing Gemini clip');
  assert.equal(app.getSpeechState().status,'ERROR');
  const restarted=harness(storage,{content:{cards,categories:[{id:'transport',name:'Transport'}]},speech});
  restarted.click('settings');
  assert.match(restarted.screen.innerHTML,/aria-pressed="true">Kore · Gemini/);
});

test('버튼으로 아는 표현을 고르면 뜻을 잠깐 보여주고, 몰랐다고 바꾸면 REVIEW 저장 후 답 확인',()=>{
  const h=quizHarness();
  h.app.click('mark-known');
  assert.equal(L.statusOf(h.getSaved().records.q0),'KNOWN');
  assert.match(h.app.screen.innerHTML,/check-toast[\s\S]*SECRET_MEANING_0/);
  h.app.click('not-known');
  assert.equal(L.statusOf(h.getSaved().records.q0),'REVIEW');
  assert.equal(h.getSaved().pendingAnswer,'q0');
  assert.match(h.app.overlay.innerHTML,/SECRET_MEANING_0/);
  assert.doesNotMatch(h.app.screen.innerHTML,/check-toast/);
});

test('모른다고 고른 표현은 확인 토스트 없이 기존 답 확인 흐름을 따름',()=>{
  const h=quizHarness();
  h.app.click('mark-review');h.app.click('answer-continue');
  assert.doesNotMatch(h.app.screen.innerHTML,/check-toast/);
});

function studyHarness(studyDays){
  const cards=Array.from({length:3},(_,i)=>({id:'q'+i,photo:'shelter',category:'food',korean:'표현'+i,meaning:'M'+i,context:'C'+i,location:'Seoul'}));
  let saved={...L.createState(),onboarding:true,studyDays};
  const storage={getItem:()=>JSON.stringify(saved),setItem(key,value){saved=JSON.parse(value);}};
  const app=harness(storage,{content:{cards,categories:[{id:'food',name:'Food'}]}});
  return {app,getSaved:()=>saved};
}

test('홈은 연속 학습 일수·이번 주·오늘 목표를 저장된 학습일로 보여주고 달력 화면으로 이동', () => {
  const today=L.dayKey(Date.now()),yesterday=L.addDays(today,-1),twoAgo=L.addDays(today,-2);
  const h=studyHarness({[twoAgo]:10,[yesterday]:4,[today]:3});
  assert.match(h.app.screen.innerHTML,/3-day streak/);
  assert.match(h.app.screen.innerHTML,/Today<\/strong> 3 \/ 10 words/);
  assert.match(h.app.screen.innerHTML,/7 to go/);
  h.app.click('streak');
  assert.equal(h.app.screen.dataset.screen,'SC-10');
  assert.match(h.app.screen.innerHTML,/3 days/);
  assert.match(h.app.screen.innerHTML,/class="cal-day goal[^"]*"/);
});

test('세션에서 분류하면 오늘 학습 수가 늘고 결과 화면에 연속 학습이 보임', () => {
  const h=studyHarness({});
  h.app.click('category',{category:'food'});
  for(let i=0;i<3;i++) h.app.click('mark-known');
  assert.equal(h.getSaved().studyDays[L.dayKey(Date.now())],3);
  assert.equal(h.app.screen.dataset.screen,'SC-05');
  assert.match(h.app.screen.innerHTML,/1-day streak!/);
  assert.match(h.app.screen.innerHTML,/3 of 10 today/);
});

test('I didn’t know 정정은 오늘 학습 수를 늘리지 않음', () => {
  const h=studyHarness({});
  h.app.click('category',{category:'food'});
  h.app.click('mark-known');
  h.app.click('not-known');
  assert.equal(h.getSaved().studyDays[L.dayKey(Date.now())],1);
  assert.equal(L.statusOf(h.getSaved().records.q0),'REVIEW');
});

test('Settings는 하단 탭으로 열리고 탭 목록에 Learn·My words·Settings가 있음', () => {
  const h=studyHarness({});
  assert.match(h.app.screen.innerHTML,/<span>Learn<\/span>[\s\S]*<span>My words<\/span>[\s\S]*<span>Settings<\/span>/);
  h.app.click('settings');
  assert.match(h.app.screen.innerHTML,/aria-current="page"><svg[^>]*><path[^>]*\/><\/svg><span>Settings<\/span>/);
});

// ---- Four-choice quiz (SC-11 to SC-13) ----
function mcqHarness({records={},grading=null,session=null}={}){
  const cards=Array.from({length:6},(_,i)=>({id:'q'+i,photo:'shelter',category:'food',korean:'표현'+i,meaning:'Meaning '+i,context:'C'+i,location:'Seoul'}));
  const bank={questions:cards.map(c=>({id:c.id+'-def',cardId:c.id,type:'DEFINITION',prompt:'PROMPT_'+c.id,reviewStatus:'draft'})),confusable:[]};
  const KEY_GRADING='korean-sign-swipe-quiz-grading';
  const store={[L.KEY]:JSON.stringify({...L.createState(),onboarding:true,records,session})};
  if(grading)store[KEY_GRADING]=grading;
  const storage={getItem:key=>store[key]??null,setItem(key,value){store[key]=value;}};
  const app=harness(storage,{content:{cards,categories:[{id:'food',name:'Food'}]},bank});
  const saved=()=>JSON.parse(store[L.KEY]);
  // Reads the rendered question to find the correct choice without exposing quiz internals.
  const correctIndex=()=>{
    const id=app.screen.innerHTML.match(/PROMPT_(q\d)/)[1];
    const words=[...app.screen.innerHTML.matchAll(/data-index="(\d)" lang="ko"[^>]*>(표현\d)/g)].map(m=>m[2]);
    return words.indexOf(cards.find(c=>c.id===id).korean);
  };
  return {app,store,saved,correctIndex,KEY_GRADING};
}
const rec=(level,extra={})=>({level,nextReviewAt:Date.now()+86400000,lastStudiedAt:Date.now()-1,correctCount:0,wrongCount:1,everMissed:true,...extra});

test('홈의 Quiz 카드로 퀴즈 시작 화면을 열고 모드별 출제 가능 수를 보여줌',()=>{
  const h=mcqHarness({records:{q1:rec(1)}});
  assert.match(h.app.screen.innerHTML,/<strong>Quiz<\/strong>/);
  assert.match(h.app.screen.innerHTML,/<span>Learn<\/span>[\s\S]*<span>My words<\/span>[\s\S]*<span>Settings<\/span>/);
  h.app.click('quiz');
  assert.equal(h.app.screen.dataset.screen,'SC-11');
  assert.match(h.app.screen.innerHTML,/Only 6 words available, so this quiz has 6 questions/);
  h.app.click('quiz-mode',{mode:'MISTAKE'});
  assert.match(h.app.screen.innerHTML,/Only 1 word available/);
});

test('Mistake Quiz 대상이 없으면 안내를 보여주고 시작할 수 없음',()=>{
  const h=mcqHarness({records:{q1:rec(3)}});
  h.app.click('quiz');h.app.click('quiz-mode',{mode:'MISTAKE'});
  assert.match(h.app.screen.innerHTML,/No mistakes to practise right now/);
  assert.match(h.app.screen.innerHTML,/data-action="quiz-start" disabled/);
  h.app.click('quiz-start');
  assert.equal(h.app.screen.dataset.screen,'SC-11');
});

test('즉시 채점은 보기를 누르는 순간 저장하고 같은 문제를 다시 제출할 수 없음',()=>{
  const h=mcqHarness();
  h.app.click('quiz');h.app.click('quiz-start');
  assert.equal(h.app.screen.dataset.screen,'SC-12');
  assert.match(h.app.screen.innerHTML,/1 \/ 6/);
  const right=h.correctIndex();
  h.app.click('quiz-option',{index:String(right)});
  const after=h.saved();
  assert.equal(after.history.length,1);assert.equal(after.history[0].method,'QUIZ');
  assert.equal(Object.values(after.records)[0].level,2);
  assert.equal(after.studyDays[L.dayKey(Date.now())],1);
  assert.match(h.app.screen.innerHTML,/Correct/);
  h.app.click('quiz-option',{index:String((right+1)%4)});
  assert.deepEqual(h.saved(),after);
  h.app.click('quiz-next');
  assert.match(h.app.screen.innerHTML,/2 \/ 6/);
});

test('확인 후 채점은 고른 뒤 Check answer를 눌러야 저장되고 그 전에는 선택을 바꿀 수 있음',()=>{
  const h=mcqHarness({grading:'CHECK'});
  h.app.click('quiz');h.app.click('quiz-start');
  const right=h.correctIndex(),wrong=(right+1)%4;
  h.app.click('quiz-option',{index:String(wrong)});
  assert.equal(h.saved().history.length,0);
  assert.match(h.app.screen.innerHTML,/quiz-option picked" data-action="quiz-option" data-index="\d" lang="ko"  aria-pressed="true">/);
  h.app.click('quiz-option',{index:String(right)});
  h.app.click('quiz-check');
  assert.equal(h.saved().history.length,1);assert.equal(h.saved().history[0].correct,true);
});

test('채점 방식 설정은 따로 저장되고 학습 기록 초기화 후에도 유지됨',()=>{
  const h=mcqHarness({records:{q1:rec(2)}});
  h.app.click('settings');
  assert.match(h.app.screen.innerHTML,/Quiz grading/);
  h.app.click('grading',{grading:'CHECK'});
  assert.equal(h.store[h.KEY_GRADING],'CHECK');
  h.app.click('reset');
  assert.equal(h.store[h.KEY_GRADING],'CHECK');
});

test('퀴즈에 답하면 직전 스와이프 Undo는 사라짐',()=>{
  const h=mcqHarness();
  h.app.click('category',{category:'food'});h.app.click('mark-known');
  assert.match(h.app.screen.innerHTML,/data-action="undo" >Undo/);
  h.app.click('back');h.app.click('quiz');h.app.click('quiz-start');
  h.app.click('quiz-option',{index:String(h.correctIndex())});
  const before=JSON.stringify(h.saved());
  h.app.click('quiz-next');h.app.click('back');h.app.click('modal-0');
  h.app.click('continue');h.app.click('undo');
  assert.equal(JSON.stringify(h.saved()),before);
});

test('결과는 정답률과 틀린 단어를 보여주고 Review wrong words는 그 단어로 복습 세션을 시작',()=>{
  const h=mcqHarness();
  h.app.click('quiz');h.app.click('quiz-start');
  const missed=[];
  for(let i=0;i<6;i++){
    const right=h.correctIndex();
    if(i<2)missed.push(h.app.screen.innerHTML.match(/PROMPT_(q\d)/)[1]);
    h.app.click('quiz-option',{index:String(i<2?(right+1)%4:right)});
    h.app.click('quiz-next');
  }
  assert.equal(h.app.screen.dataset.screen,'SC-13');
  assert.match(h.app.screen.innerHTML,/4 of 6 correct/);
  assert.match(h.app.screen.innerHTML,/67%/);
  for(const id of missed)assert.match(h.app.screen.innerHTML,new RegExp('표현'+id.slice(1)));
  h.app.click('quiz-review-wrong');
  assert.equal(h.app.screen.dataset.screen,'SC-04');
  assert.deepEqual([...h.saved().session.cardIds].sort(),missed.sort());
  assert.equal(h.saved().session.mode,'REVIEW');
});

test('My words는 기억 단계 이름과 점으로 표시하고 상세에서 누적 정답·오답을 보여줌',()=>{
  const h=mcqHarness({records:{q1:rec(1),q2:rec(4,{correctCount:3,wrongCount:0,everMissed:false}),q3:rec(5,{correctCount:6,wrongCount:0,everMissed:false})}});
  h.app.click('records');
  assert.match(h.app.screen.innerHTML,/To review 1/);assert.match(h.app.screen.innerHTML,/Known 2/);
  assert.match(h.app.screen.innerHTML,/>Learning</);assert.match(h.app.screen.innerHTML,/>Almost there</);assert.match(h.app.screen.innerHTML,/>Mastered</);
  assert.match(h.app.screen.innerHTML,/Level 4 of 5/);
  h.app.click('detail',{id:'q2'});
  assert.match(h.app.screen.innerHTML,/Almost there · 4 of 5/);
  assert.match(h.app.screen.innerHTML,/<dt>Correct<\/dt><dd>3<\/dd>/);
});
