const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const file=path.join(__dirname,'../src/audio.js');
const audioModule=fs.existsSync(file)?require(file):{};

function harness() {
  assert.equal(typeof audioModule.createController,'function','Audio controller must exist');
  const players=[];
  const controller=audioModule.createController({
    assets:{f01:{data:'data:audio/mpeg;base64,one'},s01:{data:'data:audio/mpeg;base64,two'}},
    createAudio(src){
      const handlers={};let resolve,reject;
      const player={src,currentTime:0,paused:true,
        play(){this.paused=false;return new Promise((yes,no)=>{resolve=yes;reject=no;});},
        pause(){this.paused=true;},
        addEventListener(name,fn){handlers[name]=fn;},
        removeEventListener(name){delete handlers[name];},
        emit(name){handlers[name]?.();},resolve(){resolve();},reject(){reject(new Error('blocked'));}
      };
      players.push(player);return player;
    }
  });
  return {controller,players};
}

test('표현을 재생하고 다시 누르면 중지하며 다음 표현과 겹치지 않음',async()=>{
  const {controller,players}=harness();
  controller.play('f01');players[0].emit('playing');players[0].resolve();
  assert.equal(controller.getState().status,'PLAYING');
  controller.play('f01');assert.equal(players[0].paused,true);
  assert.equal(controller.getState().status,'IDLE');
  controller.play('f01');controller.play('s01');
  assert.equal(players[1].paused,true);
  assert.equal(players[2].src,'data:audio/mpeg;base64,two');
  players[1].resolve();players[2].resolve();await Promise.resolve();
  assert.equal(players[1].paused,true);
  assert.equal(controller.getState().cardId,'s01');
});

test('화면 이동 후 이전 재생의 늦은 완료 또는 오류가 현재 상태를 바꾸지 않음',async()=>{
  const {controller,players}=harness();
  controller.play('f01');controller.stop();
  players[0].resolve();await Promise.resolve();
  assert.equal(players[0].paused,true);
  assert.deepEqual(controller.getState(),{cardId:null,status:'IDLE'});
  controller.play('f01');controller.play('s01');
  players[1].reject();await Promise.resolve();await Promise.resolve();
  assert.equal(controller.getState().cardId,'s01');
  assert.equal(controller.getState().status,'LOADING');
});

test('재생 실패는 재시도할 수 있고 끝나면 초기 상태로 돌아옴',async()=>{
  const {controller,players}=harness();
  controller.play('f01');players[0].reject();await Promise.resolve();await Promise.resolve();
  assert.equal(controller.getState().status,'ERROR');
  controller.play('f01');assert.equal(players.length,2);
  players[1].emit('playing');players[1].emit('ended');
  assert.deepEqual(controller.getState(),{cardId:null,status:'IDLE'});
});

test('음원 없는 카드는 다른 목소리나 네트워크 호출로 대체하지 않음',()=>{
  const {controller,players}=harness();
  controller.play('missing');
  assert.equal(players.length,0);
  assert.equal(controller.getState().status,'ERROR');
});
