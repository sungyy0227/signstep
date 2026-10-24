(function(root,factory){
  if(typeof module==='object'&&module.exports)module.exports=factory();
  else root.SignSwipe=factory();
})(typeof window!=='undefined'?window:this,function(){
  'use strict';
  // onPeek(true) fires while a right swipe is held past the threshold; nothing is saved until release.
  function bind(node,{frame,onCommit,onTap,onPeek=()=>{},canStart=()=>true}) {
    const ownerWindow=node.ownerDocument.defaultView;
    const label=node.querySelector('.drag-label');
    let gesture=null,suppressClick=false;
    function reset(){node.style.transform='';node.style.transition='';label.style.opacity='0';}
    function ready(g){return g.axis==='horizontal' && Math.abs(g.dx)>=g.width*.25 && Math.abs(g.dx)>Math.abs(g.dy);}
    function peek(g,on){if(!!g.peeking!==on){g.peeking=on;onPeek(on);}}
    function finish(commit=false){
      if(!gesture)return;
      const g=gesture;gesture=null;
      suppressClick=Math.abs(g.dx)>8||Math.abs(g.dy)>8;
      peek(g,false);
      reset();
      if(node.hasPointerCapture(g.id))node.releasePointerCapture(g.id);
      if(commit)onCommit(g.dx>0?'KNOWN':'REVIEW');
    }
    function cancel(){if(gesture){suppressClick=true;finish();suppressClick=true;}}
    function down(e){
      if(gesture||!canStart()||e.isPrimary===false||e.button!==0||e.target.closest('button'))return;
      const bounds=frame.getBoundingClientRect();
      gesture={id:e.pointerId,x:e.clientX,y:e.clientY,dx:0,dy:0,axis:null,width:node.clientWidth,left:Math.max(0,bounds.left),right:Math.min(ownerWindow.innerWidth,bounds.right),top:Math.max(0,bounds.top),bottom:Math.min(ownerWindow.innerHeight,bounds.bottom)};
      suppressClick=false;node.style.transition='none';node.setPointerCapture(e.pointerId);
    }
    function move(e){
      const g=gesture;if(!g||e.pointerId!==g.id)return;
      g.dx=e.clientX-g.x;g.dy=e.clientY-g.y;
      if(!g.axis&&Math.max(Math.abs(g.dx),Math.abs(g.dy))>10)
        g.axis=Math.abs(g.dx)>Math.abs(g.dy)?'horizontal':'vertical';
      // Crossing the fixed app frame completes a valid swipe immediately.
      // The dragged card's changing bounds must not become the screen bounds.
      if(e.clientX<=g.left||e.clientX>=g.right||e.clientY<=g.top||e.clientY>=g.bottom){finish(ready(g));return;}
      if(g.axis!=='horizontal')return;
      const shift=Math.max(-g.width*.45,Math.min(g.width*.45,g.dx*.65));
      const angle=Math.max(-8,Math.min(8,g.dx/25));
      node.style.transform=`translateX(${shift}px) rotate(${angle}deg)`;
      // The stamp sits on the edge the card leaves from, tilted against the card.
      const known=g.dx>0;
      label.textContent=known?'I know it':'Don’t know';
      label.style.color=known?'#2a7853':'#b83229';
      label.style.left=known?'18px':'auto';label.style.right=known?'auto':'18px';
      label.style.transform=`rotate(${known?-10:10}deg)`;
      label.style.opacity=ready(g)?'1':'.45';
      peek(g,known&&ready(g));
    }
    function up(e){if(!gesture||e.pointerId!==gesture.id)return;move(e);if(gesture)finish(ready(gesture));}
    function pointerCancel(e){if(gesture&&e.pointerId===gesture.id)cancel();}
    function exit(e){if(gesture&&e.pointerId===gesture.id&&e.relatedTarget===null){move(e);if(gesture)finish(ready(gesture));}}
    function click(e){if(!suppressClick&&!gesture&&!e.target.closest('button'))onTap();}
    function key(e){if(e.key==='Enter'&&!gesture){e.preventDefault();onTap();}}
    const handlers={pointerdown:down,pointermove:move,pointerup:up,pointercancel:pointerCancel,lostpointercapture:pointerCancel,click,keydown:key};
    for(const [name,handler]of Object.entries(handlers))node.addEventListener(name,handler);
    ownerWindow.addEventListener('pointerout',exit);ownerWindow.addEventListener('blur',cancel);
    return ()=>{
      cancel();
      for(const [name,handler]of Object.entries(handlers))node.removeEventListener(name,handler);
      ownerWindow.removeEventListener('pointerout',exit);ownerWindow.removeEventListener('blur',cancel);
    };
  }
  return {bind};
});
