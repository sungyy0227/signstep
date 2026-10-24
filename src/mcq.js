// Four-choice vocabulary quiz (SRS 5.6): English prompt, four Korean words, one correct answer.
(function(root,factory){
  if(typeof module==='object'&&module.exports)module.exports=factory(require('./learning.js'));
  else root.SignMCQ=factory(root.SignLearning);
})(typeof window!=='undefined'?window:this,function(L){
  'use strict';
  const MODES=['RANDOM','MISTAKE','CATEGORY'];
  const DEFAULT_LENGTH=10;
  const OPTIONS=4;
  const shuffle=(items,rng)=>{
    const out=[...items];
    for(let i=out.length-1;i>0;i--){const j=Math.floor(rng()*(i+1));[out[i],out[j]]=[out[j],out[i]];}
    return out;
  };
  const questionsFor=(bank,id)=>bank.questions.filter(q=>q.cardId===id);
  const isConfusable=(bank,a,b)=>bank.confusable.some(([x,y])=>(x===a&&y===b)||(x===b&&y===a));
  // A distractor must be a different word with a different meaning that the prompt cannot also describe.
  function distractorPool(card,cards,bank){
    return cards.filter(other=>other.id!==card.id&&other.korean!==card.korean&&other.meaning!==card.meaning&&!isConfusable(bank,card.id,other.id));
  }
  // Same-category words first, then other categories; null when four distinct options cannot be made.
  function pickDistractors(card,cards,bank,rng=Math.random){
    const pool=distractorPool(card,cards,bank);
    const same=shuffle(pool.filter(c=>c.category===card.category),rng);
    const others=shuffle(pool.filter(c=>c.category!==card.category),rng);
    const picked=[];
    for(const c of [...same,...others]){
      if(picked.length===OPTIONS-1)break;
      if(!picked.some(p=>p.korean===c.korean))picked.push(c);
    }
    return picked.length===OPTIONS-1?picked:null;
  }
  function candidates(cards,bank,records,request){
    if(!MODES.includes(request.mode))throw new Error('Invalid quiz mode');
    return cards.filter(card=>{
      if(!questionsFor(bank,card.id).length)return false;
      if(request.mode==='CATEGORY'&&card.category!==request.category)return false;
      if(request.mode==='MISTAKE'&&!(L.isReview(records[card.id])&&records[card.id].everMissed))return false;
      return new Set(distractorPool(card,cards,bank).map(c=>c.korean)).size>=OPTIONS-1;
    }).map(card=>card.id);
  }
  // One question per card; the answer lands in a random position.
  function buildQuiz(cards,bank,records,request,rng=Math.random){
    const length=request.length||DEFAULT_LENGTH;
    const byId=Object.fromEntries(cards.map(c=>[c.id,c]));
    const questions=[];
    for(const id of shuffle(candidates(cards,bank,records,request),rng)){
      if(questions.length===length)break;
      const card=byId[id];
      const distractors=pickDistractors(card,cards,bank,rng);
      if(!distractors)continue;
      const prompts=questionsFor(bank,id);
      const q=prompts[Math.floor(rng()*prompts.length)];
      const answerIndex=Math.floor(rng()*OPTIONS);
      const choices=[...distractors];choices.splice(answerIndex,0,card);
      questions.push({cardId:id,type:q.type,prompt:q.prompt,options:choices.map(c=>c.korean),optionIds:choices.map(c=>c.id),answerIndex});
    }
    return {mode:request.mode,category:request.category||null,questions,answers:[],index:0,shortfall:Math.max(0,length-questions.length)};
  }
  // An answer is saved the moment it is confirmed; the quiz has no undo.
  function answer(run,state,choice,now){
    if(run.answers.length!==run.index||run.index>=run.questions.length)throw new Error('This question was already answered');
    if(!Number.isInteger(choice)||choice<0||choice>=OPTIONS)throw new Error('Invalid choice');
    const q=run.questions[run.index];
    const correct=choice===q.answerIndex;
    const nextRun={...run,answers:[...run.answers,{cardId:q.cardId,choice,correct}]};
    return {run:nextRun,state:L.study(state,q.cardId,correct,'QUIZ',now),correct};
  }
  function advance(run){
    if(run.answers.length!==run.index+1)throw new Error('Answer the question first');
    return {...run,index:run.index+1};
  }
  const finished=run=>run.index>=run.questions.length;
  // Accuracy comes from this quiz's answers only; memory levels change separately.
  function summary(run){
    const correct=run.answers.filter(a=>a.correct).length;
    return {total:run.answers.length,correct,rate:run.answers.length?Math.round(correct/run.answers.length*100):0,
      wrongIds:run.answers.filter(a=>!a.correct).map(a=>a.cardId)};
  }
  // Content checks: every prompt links to a card and is English only, without its Korean answer.
  function validateBank(cards,bank){
    const errors=[];const ids=new Set(cards.map(c=>c.id));const seen=new Set();
    for(const q of bank.questions){
      if(seen.has(q.id))errors.push(`${q.id}: duplicate id`);
      seen.add(q.id);
      if(!ids.has(q.cardId)){errors.push(`${q.id}: unknown card`);continue;}
      if(!['DEFINITION','SITUATION'].includes(q.type))errors.push(`${q.id}: unknown type`);
      if(!q.prompt||/[가-힣]/.test(q.prompt))errors.push(`${q.id}: prompt must be English without Korean`);
    }
    for(const pair of bank.confusable)if(pair.length!==2||!pair.every(id=>ids.has(id)))errors.push(`confusable ${pair}: unknown card`);
    const words=cards.map(c=>c.korean);
    if(new Set(words).size!==words.length)errors.push('two cards share a Korean word');
    return errors;
  }
  return {MODES,DEFAULT_LENGTH,candidates,pickDistractors,buildQuiz,answer,advance,finished,summary,validateBank};
});
