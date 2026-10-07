const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const vm=require('node:vm');
const path=require('node:path');
const L=require('../src/learning.js');
const A=require('../src/audio.js');

// Only the platform boundary is simulated; this executes the real UI event handler.
function harness(storage,options={}) {
  const handlers={};
  const modal={showModal(){},close(){},addEventListener(){},querySelector(){return {addEventListener(){}};}};
  const scroll={scrollTop:0};
  let imageFailure;
  const screen={innerHTML:'',dataset:{},querySelector(selector){return selector==='.content'?scroll:null;},querySelectorAll(selector){return selector==='[data-image]'&&this.innerHTML.includes('data-image=')?[{dataset:{image:'shelter'},addEventListener(name,callback){imageFailure=callback;}}]:[];},addEventListener(name,handler){handlers[name]=handler;}};
  const overlay={innerHTML:'',querySelector(){return modal;},querySelectorAll(){return [];}};
  const document={activeElement:null,querySelector(selector){return selector==='#screen'?screen:overlay;}};
  const players=[];let speech;
  const audioBoundary={createController(input){speech=A.createController({...input,createAudio(){const listeners={};const player={paused:true,currentTime:0,play(){this.paused=false;listeners.playing?.();return Promise.resolve();},pause(){this.paused=true;},addEventListener(name,callback){listeners[name]=callback;},removeEventListener(name){delete listeners[name];}};players.push(player);return player;}});return speech;}};
  const context={window:{SignLearning:L,SignAudio:audioBoundary,SignSpeech:{cards:options.assets||{}},SignPhotos:{shelter:{data:'data:image/jpeg;base64,'}},SignContent:options.content||{cards:[],categories:[]},addEventListener(){}},document,localStorage:storage,history:{pushState(){},replaceState(){}},setTimeout:callback=>callback(),Intl,Date,Set,console};
  vm.runInNewContext(fs.readFileSync(path.join(__dirname,'../src/app.js'),'utf8'),context);
  return {click(action,data={}){handlers.click({target:{closest:()=>({dataset:{action,...data},disabled:false})}});},failPhoto(){imageFailure();},screen,scroll,players,getSpeechState:()=>speech.getState()};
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
  assert.ok(app.screen.innerHTML.includes('약국'));
  assert.equal(app.players[0].paused,true);
  assert.deepEqual(app.getSpeechState(),{cardId:null,status:'IDLE'});
});
