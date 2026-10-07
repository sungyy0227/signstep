const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const vm=require('node:vm');
const path=require('node:path');
const L=require('../src/learning.js');

// Only the platform boundary is simulated; this executes the real UI event handler.
function harness(storage) {
  const handlers={};
  const modal={showModal(){},close(){},addEventListener(){},querySelector(){return {addEventListener(){}};}};
  const scroll={scrollTop:0};
  const screen={innerHTML:'',dataset:{},querySelector(selector){return selector==='.content'?scroll:null;},querySelectorAll(){return [];},addEventListener(name,handler){handlers[name]=handler;}};
  const overlay={innerHTML:'',querySelector(){return modal;},querySelectorAll(){return [];}};
  const document={activeElement:null,querySelector(selector){return selector==='#screen'?screen:overlay;}};
  const context={window:{SignLearning:L,SignPhotos:{shelter:{data:'data:image/jpeg;base64,'}},SignContent:{cards:[],categories:[]},addEventListener(){}},document,localStorage:storage,history:{pushState(){},replaceState(){}},setTimeout:callback=>callback(),Intl,Date,Set,console};
  vm.runInNewContext(fs.readFileSync(path.join(__dirname,'../src/app.js'),'utf8'),context);
  return {click(action){handlers.click({target:{closest:()=>({dataset:{action},disabled:false})}});},screen,scroll};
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
