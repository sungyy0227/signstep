(function(root,factory){
  if(typeof module==='object'&&module.exports)module.exports=factory();
  else root.SignAudio=factory();
})(typeof window!=='undefined'?window:this,function(){
  'use strict';
  function createController({assets={},createAudio=source=>new Audio(source),onChange=()=>{}}={}) {
    let player=null,epoch=0,state={cardId:null,status:'IDLE'},detach=()=>{};
    const update=(cardId,status)=>{state={cardId,status};onChange({...state});};
    function stop() {
      epoch++;detach();detach=()=>{};
      if(player){player.pause();try{player.currentTime=0;}catch{}player.remove?.();player=null;}
      update(null,'IDLE');
    }
    function play(cardId) {
      if(state.cardId===cardId&&['LOADING','PLAYING'].includes(state.status)){stop();return;}
      stop();
      const source=assets[cardId]?.data;
      if(!source){update(cardId,'ERROR');return;}
      const token=epoch;
      update(cardId,'LOADING');
      try {
        const active=createAudio(source);player=active;
        const playing=()=>{if(token===epoch)update(cardId,'PLAYING');};
        const ended=()=>{if(token===epoch)stop();};
        const failed=()=>{if(token===epoch){stop();update(cardId,'ERROR');}};
        active.addEventListener('playing',playing);
        active.addEventListener('ended',ended);
        active.addEventListener('error',failed);
        detach=()=>{
          active.removeEventListener('playing',playing);
          active.removeEventListener('ended',ended);
          active.removeEventListener('error',failed);
        };
        Promise.resolve(active.play()).then(()=>{if(token!==epoch)active.pause();},failed);
      } catch {if(token===epoch){stop();update(cardId,'ERROR');}}
    }
    return {play,stop,getState:()=>({...state})};
  }
  return {createController};
});
