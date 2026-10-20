(function(root,factory){
  if(typeof module==='object'&&module.exports)module.exports=factory(require('./learning.js'));
  else root.SignQuiz=factory(root.SignLearning);
})(typeof window!=='undefined'?window:this,function(L){
  'use strict';
  function choose(state,id,status,now){
    if(state.pendingAnswer)throw new Error('Read the previous answer first');
    const result=L.classify(state,id,status,now);
    result.state.pendingAnswer=status==='REVIEW'?id:null;
    return result;
  }
  function acknowledge(state){
    if(!state.pendingAnswer)throw new Error('No answer to acknowledge');
    const next=L.copy(state);next.pendingAnswer=null;return next;
  }
  function deck(state,cards){
    const session=state.session;if(!session)return [];
    const start=state.pendingAnswer?session.cardIds.indexOf(state.pendingAnswer):session.cursor;
    if(start<0)return [];
    return session.cardIds.slice(start,start+3).map(id=>cards.find(card=>card.id===id)).filter(Boolean);
  }
  return {choose,acknowledge,deck};
});
