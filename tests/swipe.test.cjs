const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const file=path.join(__dirname,'../src/swipe.js');
const swipe=fs.existsSync(file)?require(file):{};

// DOM and native pointer input are the only simulated boundary.
function harness() {
  assert.equal(typeof swipe.bind,'function','Bounded swipe handler must exist');
  const events={},windowEvents={},commits=[],captures=new Set();
  let taps=0;
  const label={style:{},textContent:''};
  const frame={getBoundingClientRect:()=>({left:100,right:490,top:100,bottom:744})};
  const ownerWindow={innerWidth:1304,innerHeight:844,addEventListener:(type,fn)=>windowEvents[type]=fn,removeEventListener:type=>delete windowEvents[type]};
  const node={clientWidth:320,style:{},ownerDocument:{defaultView:ownerWindow},
    addEventListener:(type,fn)=>events[type]=fn,removeEventListener:type=>delete events[type],
    setPointerCapture:id=>captures.add(id),hasPointerCapture:id=>captures.has(id),releasePointerCapture:id=>captures.delete(id),querySelector:()=>label};
  const peeks=[];
  const dispose=swipe.bind(node,{frame,onCommit:value=>commits.push(value),onTap:()=>taps++,onPeek:on=>peeks.push(on),canStart:()=>true});
  function event(type,x,y=300,extra={}) {
    const e={clientX:x,clientY:y,pointerId:1,isPrimary:true,button:0,relatedTarget:null,target:{closest:()=>null},preventDefault(){},...extra};
    (events[type]||windowEvents[type])?.(e);
  }
  return {event,node,label,commits,captures,dispose,windowEvents,peeks,getTaps:()=>taps};
}

test('오른쪽 기준선을 넘겨 누르고 있으면 뜻을 보여주고 손을 뗄 때만 KNOWN 저장',()=>{
  const h=harness();h.event('pointerdown',200);h.event('pointermove',300);
  assert.deepEqual(h.peeks,[true]);assert.deepEqual(h.commits,[]);
  h.event('pointermove',320);assert.deepEqual(h.peeks,[true]);
  h.event('pointerup',320);
  assert.deepEqual(h.commits,['KNOWN']);assert.deepEqual(h.peeks,[true,false]);
});

test('뜻을 본 뒤 가운데로 되돌리면 저장하지 않고, 왼쪽 끝까지 가면 REVIEW로 바뀜',()=>{
  const back=harness();back.event('pointerdown',200);back.event('pointermove',300);back.event('pointermove',210);
  assert.deepEqual(back.peeks,[true,false]);back.event('pointerup',210);assert.deepEqual(back.commits,[]);
  const flip=harness();flip.event('pointerdown',300);flip.event('pointermove',400);flip.event('pointermove',200);
  assert.deepEqual(flip.peeks,[true,false]);flip.event('pointerup',200);assert.deepEqual(flip.commits,['REVIEW']);
});

test('왼쪽 드래그는 뜻을 미리 보여주지 않음',()=>{
  const h=harness();h.event('pointerdown',300);h.event('pointermove',180);h.event('pointerup',180);
  assert.deepEqual(h.peeks,[]);assert.deepEqual(h.commits,['REVIEW']);
});

test('오른쪽 화면 경계를 넘으면 손을 놓기 전에 한 번만 KNOWN 처리',()=>{
  const h=harness();h.event('pointerdown',290);h.event('pointermove',510);
  assert.deepEqual(h.commits,['KNOWN']);
  assert.equal(h.node.style.transform,'');assert.equal(h.captures.size,0);
  h.event('pointermove',80);h.event('pointerup',80);h.event('click',80);
  assert.deepEqual(h.commits,['KNOWN']);assert.equal(h.getTaps(),0);
});

test('왼쪽 화면 경계를 넘으면 즉시 REVIEW 처리',()=>{
  const h=harness();h.event('pointerdown',290);h.event('pointermove',70);
  assert.deepEqual(h.commits,['REVIEW']);
});

test('화면 안의 큰 드래그에서도 카드 이동과 회전은 제한됨',()=>{
  const h=harness();h.event('pointerdown',110);h.event('pointermove',480);
  assert.equal(h.commits.length,0);
  const values=h.node.style.transform.match(/translateX\(([-\d.]+)px\) rotate\(([-\d.]+)deg\)/);
  assert.ok(values);assert.ok(Math.abs(Number(values[1]))<=320*.45);assert.ok(Math.abs(Number(values[2]))<=8);
  h.event('pointerup',480);assert.deepEqual(h.commits,['KNOWN']);
});

test('25% 미만의 짧은 드래그는 화면 경계에서도 분류하지 않음',()=>{
  const h=harness();h.event('pointerdown',470);h.event('pointermove',495);
  assert.equal(h.captures.size,0);assert.equal(h.node.style.transform,'');
  h.event('pointermove',600);h.event('pointerup',600);
  assert.deepEqual(h.commits,[]);assert.equal(h.node.style.transform,'');
});

test('세로 스크롤로 시작하면 나중에 가로로 움직여도 분류하지 않음',()=>{
  const h=harness();h.event('pointerdown',290);h.event('pointermove',295,330);h.event('pointermove',510,340);h.event('pointerup',510,340);
  assert.deepEqual(h.commits,[]);assert.equal(h.node.style.transform,'');
});

test('다른 포인터·오른쪽 버튼은 현재 스와이프를 변경하지 않음',()=>{
  const h=harness();h.event('pointerdown',290,300,{button:2});
  assert.equal(h.captures.size,0);
  h.event('pointerdown',290);h.event('pointermove',510,300,{pointerId:2,isPrimary:false});
  assert.deepEqual(h.commits,[]);
  h.event('pointermove',400);h.event('pointerup',400);assert.deepEqual(h.commits,['KNOWN']);
});

test('터치 취소·캡처 소실·창 비활성화는 복귀하며 화면 재렌더링 시 이벤트를 정리',()=>{
  for(const reason of ['pointercancel','lostpointercapture','blur']) {
    const h=harness();h.event('pointerdown',290);h.event('pointermove',400);h.event(reason,400);
    assert.deepEqual(h.commits,[]);assert.equal(h.node.style.transform,'');assert.equal(h.captures.size,0);
    h.event('pointerup',400);assert.deepEqual(h.commits,[]);
    h.dispose();assert.equal(Object.keys(h.windowEvents).length,0);
  }
});

test('브라우저를 벗어나 pointerup이 없어도 유효한 가로 드래그는 완료',()=>{
  const h=harness();h.event('pointerdown',290);h.event('pointermove',400);h.event('pointerout',1304);
  assert.deepEqual(h.commits,['KNOWN']);assert.equal(h.captures.size,0);
});

test('다른 손가락의 pointerout은 활성 스와이프를 완료하지 않음',()=>{
  const h=harness();h.event('pointerdown',290);h.event('pointermove',400);
  h.event('pointerout',400,300,{pointerId:2,isPrimary:false});
  assert.deepEqual(h.commits,[]);assert.equal(h.captures.size,1);
  h.event('pointerup',400);assert.deepEqual(h.commits,['KNOWN']);
});

test('유효한 가로 드래그는 화면 위·아래 경계에서도 즉시 완료',()=>{
  for(const [fromY,toY]of [[150,90],[650,750]]) {
    const h=harness();h.event('pointerdown',110,fromY);h.event('pointermove',260,toY);
    assert.deepEqual(h.commits,['KNOWN']);assert.equal(h.captures.size,0);
  }
});
