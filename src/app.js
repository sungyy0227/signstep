(() => {
  'use strict';
  const L=window.SignLearning, Q=window.SignQuiz, M=window.SignMCQ, bank=window.SignQuizBank, {cards,categories}=window.SignContent, photos=window.SignPhotos;
  const screen=document.querySelector('#screen'), overlay=document.querySelector('#overlay');
  const paths={arrow:'M5 12h14m-5-5 5 5-5 5',back:'m14 6-6 6 6 6',close:'m6 6 12 12M18 6 6 18',check:'m5 12 4 4L19 6',repeat:'M4 10a8 8 0 1 1 1 8M4 4v6h6',book:'M4 4h6l2 2 2-2h6v15h-6l-2 2-2-2H4zM12 6v15',home:'m3 10 9-7 9 7v10h-6v-7H9v7H3z',settings:'M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8M12 2v3m0 14v3M2 12h3m14 0h3M5 5l2 2m10 10 2 2M5 19l2-2M17 7l2-2',train:'M6 4h12v13H6zM8 2h8M6 9h12M9 4v5M8 14h.1M16 14h.1M8 17l-3 4m11-4 3 4M8 20h8',cup:'M4 8h12v9a3 3 0 0 1-3 3H7a3 3 0 0 1-3-3zM16 9h2a3 3 0 0 1 0 6h-2M7 2v3m5-3v3',shop:'M3 9h18l-2-6H5zM5 9v12h14V9M10 21v-7h4v7',expand:'M8 3H3v5m13-5h5v5M3 16v5h5m13-5v5h-5',eye:'M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12zM12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6',plus:'M12 5v14M5 12h14',minus:'M5 12h14',leaf:'M20 3C6 2 2 9 6 16s14 1 14-13zM5 21 17 7',spark:'m12 2 3 7 7 3-7 3-3 7-3-7-7-3 7-3z',play:'M8 5v14l11-7z',chev:'m9 6 6 6-6 6'};
  const flame='<svg class="icon flame" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3c1 3 5 5.5 5 10a5 5 0 0 1-10 0c0-2.5 1.3-3.8 2.5-5 .2 1.8 1 3 2.5 3 0-3.2-1.2-5.5 0-8z"/></svg>';
  const icon=(name)=>`<svg class="icon" viewBox="0 0 24 24" aria-hidden="true"><path d="${paths[name]||paths.arrow}"/></svg>`;
  const esc=v=>String(v??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
  const cat=id=>categories.find(c=>c.id===id), card=id=>cards.find(c=>c.id===id);
  const photo=key=>photos[key].data;
  const creditLine=key=>`<p class="photo-credit">${esc(photos[key].license)} · ${esc(photos[key].author)}</p>`;
  const btn=(text,action,style='primary',attrs='')=>`<button class="${style}" data-action="${action}" ${attrs}>${text}</button>`;
  // Round actions carry the swipe colours: review = left/red, known = right/green, ink = neutral.
  const roundBtn=({glyph,label,action,tone,attrs='',aria=label})=>`<div class="round-action ${tone}">${btn(glyph,action,'round-btn',`aria-label="${esc(aria)}" ${attrs}`)}<span aria-hidden="true">${esc(label)}</span></div>`;
  const statusOf=id=>L.statusOf(state.records[id]);
  // SRS 5.5 display names: 1–2 Learning, 3–4 Almost there, 5 Mastered.
  const levelName=level=>['New','Learning','Learning','Almost there','Almost there','Mastered'][level];
  const levelChip=r=>`<span class="chip-tag ${L.isReview(r)?'review':'known'}">${levelName(r.level)}</span>`;
  const levelDots=level=>`<span class="level-dots" role="img" aria-label="Level ${level} of 5">${[1,2,3,4,5].map(i=>`<span class="${i<=level?'on':''}"></span>`).join('')}</span>`;
  function dueText(record){
    const ms=record.nextReviewAt-Date.now();if(ms<=0)return 'Due now';
    const hours=Math.ceil(ms/3600000);if(hours<24)return `In ${hours} h`;
    const days=Math.round(ms/86400000);return `In ${days} day${days===1?'':'s'}`;
  }
  // Each voice is a full set of pre-generated clips; a card missing from the chosen voice is never filled from another one.
  const voices=window.SignSpeech?.voices||[{id:'typecast',provider:'Typecast',voice_name:'부끄',cards:window.SignSpeech?.cards||{}}];
  const voiceKey='korean-sign-swipe-voice';
  let voice=voices[0];
  let speechAssets=voice.cards;
  const createSpeech=()=>window.SignAudio.createController({assets:speechAssets,onChange:syncSpeechUI,createAudio:source=>{
    const audio=new Audio(source);audio.preload='auto';audio.hidden=true;
    document.querySelector('#app').append(audio);return audio;
  }});
  let speech=createSpeech();
  // Quiz grading is a device preference kept apart from learning progress, so resetting progress keeps it.
  const gradingKey='korean-sign-swipe-quiz-grading';
  let grading='INSTANT';
  function chooseGrading(value){
    if(!['INSTANT','CHECK'].includes(value))return;
    grading=value;quizPick=null;
    try { localStorage.setItem(gradingKey,value); } catch {}
    render();
  }
  function chooseVoice(id){
    const next=voices.find(v=>v.id===id);if(!next||next===voice)return;
    speech.stop();voice=next;speechAssets=voice.cards;speech=createSpeech();
    try { localStorage.setItem(voiceKey,id); } catch {}
    render();
  }
  const speakerIcon='<svg class="icon" viewBox="0 0 24 24" aria-hidden="true"><path d="M4 9h4l5-4v14l-5-4H4zM16 8a6 6 0 0 1 0 8M19 5a10 10 0 0 1 0 14"/></svg>';
  function speechControl(c){return '<div class="speech-control">'+btn(speakerIcon+'<span class="speech-label">Listen</span>','audio','speech-button',`data-audio-id="${c.id}" aria-label="Listen to ${esc(c.korean)}" ${speechAssets[c.id]?'':'disabled'}`)+'<span class="speech-status" data-audio-status="'+c.id+'" role="status"></span></div>';}
  function syncSpeechUI(){
    const active=speech.getState();
    for(const root of [screen,overlay])root.querySelectorAll('[data-audio-id]').forEach(button=>{
      const id=button.dataset.audioId,status=active.cardId===id?active.status:'IDLE';
      const text={IDLE:'Listen',LOADING:'Cancel',PLAYING:'Stop audio',ERROR:'Retry audio'}[status];
      button.querySelector('.speech-label').textContent=text;
      button.classList.toggle('playing',status==='PLAYING');
      button.setAttribute('aria-label',status==='PLAYING'||status==='LOADING'?'Stop Korean audio':'Listen to '+card(id).korean);
      const hint=root.querySelector('[data-audio-status="'+id+'"]');
      hint.textContent=!speechAssets[id]?'Audio unavailable':{IDLE:voice.voice_name+' · '+voice.provider,LOADING:'Loading audio…',PLAYING:'Playing Korean',ERROR:'Couldn’t play. Tap to retry.'}[status];
    });
  }
  let state,readError=false;
  try { state=L.load(localStorage); } catch { state=L.createState();readError=true; }
  try { const saved=voices.find(v=>v.id===localStorage.getItem(voiceKey));if(saved){voice=saved;speechAssets=voice.cards;speech=createSpeech();} } catch {}
  try { if(localStorage.getItem(gradingKey)==='CHECK')grading='CHECK'; } catch {}
  let route=readError?'home':state.pendingAnswer?'learn':state.onboarding?'home':'onboarding', previousRoute=route, meaning=false, undoSnapshot=null;
  let browseCategory=categories[0]?.id||'food', homeIndex=0, streakMonth=0, recordFilter='ALL', detailId=null, onboardingReplay=false;
  let busy=false, errorMessage='', retryAction=null, notice='', emptyCategory=null, resetScroll=false, knownCheck=null;
  let quizRun=null, quizPick=null, quizSetup={mode:'RANDOM',category:categories[0]?.id};
  const scrolls={}, missingPhotos=new Set();
  let detachSwipe=()=>{};
  const current=()=>card(state.session?.cardIds[state.session.cursor]);
  const reviewIds=()=>cards.filter(c=>L.isReview(state.records[c.id])).map(c=>c.id);
  function nav(next) {
    speech.stop();
    const content=screen.querySelector('.content');
    if(content)scrolls[route]=content.scrollTop;
    if(route==='summary' && next!=='learn')undoSnapshot=null;
    previousRoute=route;route=next;notice='';errorMessage='';retryAction=null;knownCheck=null;
    history.pushState(null,'','#'+next);render();
  }
  function appbar(title,back='home',right='') {
    return `<header class="appbar">${btn(icon(back==='close'?'close':'back'),'back','icon-btn',`aria-label="${back==='close'?'Close learning':'Go back'}" ${busy?'disabled':''}`)}<h1>${esc(title)}</h1>${right}</header>`;
  }
  function tabs(active) {
    const tab=(label,action,name)=>btn(`${icon(name)}<span>${label}</span>`,action,active===action?'active':'',active===action?'aria-current="page"':'');
    return `<nav class="nav" aria-label="Main navigation">${tab('Learn','home','home')}${tab('My words','records','book')}${tab('Settings','settings','settings')}</nav>`;
  }
  function errorBlock(){return errorMessage?`<div class="error" role="alert">${esc(errorMessage)}<div class="error-actions">${btn('Retry','retry','text-btn')}${btn('Cancel','cancel-error','text-btn')}</div></div>`:'';}
  function perform(makeNext,onSuccess,message='Couldn’t save your choice.') {
    if(busy)return;
    busy=true;errorMessage='';retryAction=null;render();
    setTimeout(()=>{
      try { const next=makeNext(); L.persist(localStorage,next);state=next;busy=false;onSuccess(); }
      catch {busy=false;errorMessage=message;retryAction=()=>perform(makeNext,onSuccess,message);}
      render();
    },140);
  }
  function requestSession(request) {
    if(readError){progressError();return;}
    const ids=L.selectCards(cards,state.records,request,Date.now());
    if(!ids.length){emptyCategory=request.category;render();return;}
    const start=()=>perform(()=>L.startSession(state,cards,request,Date.now()),()=>{undoSnapshot=null;meaning=false;closeOverlay();nav('learn');},'Couldn’t start a new session.');
    if(state.session?.state==='ACTIVE') {
      dialog('You have a session in progress.','Continue it, or start a new session? Your saved choices will be kept.',[
        {text:'Continue session',action:()=>{closeOverlay();meaning=false;nav('learn');}},
        {text:'Start new session',style:'secondary',action:start},
        {text:'Cancel',style:'text-btn',action:closeOverlay}
      ]);
    } else start();
  }
  // A button "I know it" has no hold-to-peek, so the meaning shows briefly afterwards with a way to change the answer.
  function mark(status,fromButton=false) {
    if(!current()||busy||errorMessage||state.pendingAnswer||missingPhotos.has(current().photo))return;
    speech.stop();clearKnownCheck();
    const id=current().id;let result;
    perform(()=>{result=Q.choose(state,id,status,Date.now());return result.state;},()=>{
      undoSnapshot=result.undo;meaning=false;
      if(state.session.state==='COMPLETED'&&!state.pendingAnswer){nav('summary');return;}
      if(status==='KNOWN'&&fromButton){
        knownCheck={id,snapshot:result.undo};
        const shown=knownCheck;setTimeout(()=>{if(knownCheck===shown)clearKnownCheck();},4000);
      }
    });
  }
  function clearKnownCheck(){knownCheck=null;screen.querySelector('.check-toast')?.remove();}
  function changeToReview(){
    const check=knownCheck;if(!check||busy)return;clearKnownCheck();
    let result;
    perform(()=>{result=Q.choose(L.undo(check.snapshot),check.id,'REVIEW',Date.now());return result.state;},()=>{undoSnapshot=result.undo;},'Couldn’t change your answer.');
  }
  function showPeek(on){
    // Held still on screen (not on the moving card) so it stays readable while the card is tilted aside.
    const node=screen.querySelector('.quiz-body'),c=current();if(!node||!c)return;
    node.querySelector('.peek')?.remove();
    if(!on)return;
    const panel=document.createElement('div');panel.className='peek';panel.setAttribute('aria-hidden','true');
    panel.innerHTML=`<strong lang="ko">${esc(c.korean)}</strong><span>${esc(c.meaning)}</span><small>Let go: I know it · Drag back: cancel · Far left: I didn’t</small>`;
    node.append(panel);
  }
  function undoLast(){if(!undoSnapshot||busy)return;speech.stop();const snapshot=undoSnapshot;perform(()=>L.undo(snapshot),()=>{undoSnapshot=null;meaning=false;closeOverlay();nav('learn');},'Couldn’t undo your last choice.');}
  function acknowledgeAnswer(){
    if(!state.pendingAnswer||busy)return;speech.stop();
    perform(()=>Q.acknowledge(state),()=>{closeOverlay();if(state.session.state==='COMPLETED')nav('summary');},'Couldn’t save your answer confirmation.');
  }
  function showAnswer(){
    const c=card(state.pendingAnswer);if(!c)return;
    closeOverlay();
    const next=state.session.state==='COMPLETED'?'See my results':'Got it, next sign';
    overlay.innerHTML=`<dialog class="dialog answer-dialog" aria-labelledby="answer-title"><div class="answer-scroll">${missingPhotos.has(c.photo)?'':`<img class="answer-photo" src="${photo(c.photo)}" alt="">`}<section class="answer-card"><span class="chip-tag review">Learning · review tomorrow</span><span class="small">${esc(c.location)}</span><h2 id="answer-title" lang="ko">${esc(c.korean)}</h2><h3>${esc(c.meaning)}</h3><p class="answer-context">${esc(c.context)}</p>${speechControl(c)}</section>${errorBlock()}</div><div class="answer-actions">${btn(next,'answer-continue','primary',busy?'disabled':'')}${undoSnapshot?btn('Undo this swipe','undo','text-btn',busy?'disabled':''):''}</div></dialog>`;
    const dlg=overlay.querySelector('dialog');
    positionAnswer();dlg.showModal();
    dlg.addEventListener('cancel',e=>{e.preventDefault();acknowledgeAnswer();});
    if(busy)overlay.querySelectorAll('button').forEach(button=>button.disabled=true);
    syncSpeechUI();
  }
  // The answer covers the learning screen inside the phone frame rather than the whole browser window.
  function positionAnswer(){
    const dlg=overlay.querySelector('.answer-dialog');
    if(!dlg||!screen.getBoundingClientRect)return;
    const r=screen.getBoundingClientRect();
    dlg.style.setProperty('--sheet-left',r.left+'px');dlg.style.setProperty('--sheet-top',r.top+'px');
    dlg.style.setProperty('--sheet-width',r.width+'px');dlg.style.setProperty('--sheet-height',Math.min(r.height,window.innerHeight-r.top)+'px');
  }
  function quizLearning(){
    const s=state.session,deck=Q.deck(state,cards),c=deck[0];
    if(!s){route='home';return home();}
    if(!c){if(s.cardIds.length){route='summary';return summary();}return `${appbar('Learning','close')}<div class="content"><div class="empty"><h2>No available signs in this session.</h2>${btn('Back to home','home')}</div></div>`;}
    const index=state.pendingAnswer?s.cursor:s.cursor+1;
    const preview=deck.slice(1).map((next,i)=>`<div class="deck-preview" data-depth="${i+1}" aria-hidden="true"><img src="${photo(next.photo)}" alt="" draggable="false"></div>`).reverse().join('');
    const fresh=!state.records[c.id]?'<span class="photo-chip new">New word</span>':'';
    const front=missingPhotos.has(c.photo)?imageView(c,'learn'):`<div class="photo-wrap" id="swipe-card" tabindex="0" role="button" aria-label="Open sign photo"><span class="drag-label" aria-hidden="true"></span><img src="${photo(c.photo)}" alt="Korean storefront sign" data-image="${c.photo}" draggable="false">${fresh}<span class="photo-chip location">${esc(c.location||'Korean street scene')}</span><button class="expand" data-action="photo" aria-label="Expand photo">${icon('expand')}</button></div>`;
    const locked=busy||errorMessage||missingPhotos.has(c.photo)?'disabled':'';
    const checked=knownCheck&&card(knownCheck.id);
    const check=checked?`<div class="check-toast" role="status"><span><strong lang="ko">${esc(checked.korean)}</strong> ${esc(checked.meaning)}</span>${btn('I didn’t know','not-known','text-btn')}</div>`:'';
    return `<header class="appbar quiz-bar">${btn(icon('close'),'back','icon-btn',`aria-label="Close learning" ${busy?'disabled':''}`)}<span class="count" aria-label="Sign ${index} of ${s.cardIds.length}">${index} / ${s.cardIds.length}</span>${btn('Undo','undo','icon-btn text',!undoSnapshot||busy?'disabled':'')}</header><div class="session-track" role="progressbar" aria-label="Session completion" aria-valuenow="${s.cursor}" aria-valuemin="0" aria-valuemax="${s.cardIds.length}"><span style="width:${s.cursor/s.cardIds.length*100}%"></span></div><section class="quiz-body"><p class="question">What does this sign mean?</p><div class="card-deck">${preview}${front}</div>${check}${errorBlock()}</section><footer class="learn-footer"><div class="classify-actions">${roundBtn({glyph:icon('close'),label:'Don’t know',aria:'Don’t know — show the meaning',action:'mark-review',tone:'review',attrs:locked})}${roundBtn({glyph:icon('check'),label:'I know it',action:'mark-known',tone:'known',attrs:locked})}</div><p class="quiz-hint">Not sure? Swipe right and hold to check</p></footer>`;
  }
  const greeting=()=>{const hour=new Date().getHours();return hour<12?'morning':hour<18?'afternoon':'evening';};
  const readyIn=c=>cards.filter(x=>x.category===c.id&&(!state.records[x.id]||state.records[x.id].nextReviewAt<=Date.now())).length;
  // Monday-first week; studied days are filled, today is outlined, days still ahead are dashed.
  function weekStrip(){
    const now=Date.now(),today=L.dayKey(now),days=state.studyDays||{},keys=L.weekKeys(now);
    const studied=keys.filter(k=>(days[k]||0)>0).length;
    return `<span class="week" role="img" aria-label="Studied ${studied} of 7 days this week">${keys.map((k,i)=>{
      const done=(days[k]||0)>0,kind=[done?'done':k>today?'ahead':'missed',k===today?'today':''].join(' ');
      return `<span class="day"><span class="day-label">${'MTWTFSS'[i]}</span><span class="day-dot ${kind}">${done?icon('check'):''}</span></span>`;
    }).join('')}</span>`;
  }
  function home(){
    const review=reviewIds().length,active=state.session?.state==='ACTIVE'?state.session:null;
    const info=L.streak(state.studyDays,Date.now()),selected=categories[homeIndex]||categories[0];
    const streakCard=`<button class="streak-card" data-action="streak" aria-label="${info.current}-day streak. Open your study calendar"><span class="streak-head">${flame}<strong>${info.current?`${info.current}-day streak`:'Start a streak today'}</strong><span class="small">Best ${info.best}</span>${icon('chev')}</span>${weekStrip()}<span class="today-goal"><span class="today-row"><span><strong>Today</strong> ${info.todayCount} / ${info.goal} words</span><span class="to-go">${info.goalMet?'Goal met':`${info.goal-info.todayCount} to go`}</span></span><span class="meter"><span style="width:${Math.min(100,info.todayCount/info.goal*100)}%"></span></span></span></button>`;
    const learn=active
      ?`<button class="learn-card" data-action="continue" ${readError?'disabled':''}><span class="play">${icon('play')}</span><span><strong>Continue learning</strong><span class="small">${esc(active.mode==='REVIEW'?'Review':cat(active.category)?.name||'All signs')} · word ${active.cursor+1} of ${active.cardIds.length}</span></span></button>`
      :selected?`<section class="learn-card start"><span class="start-head"><span class="play">${icon('play')}</span><span><strong>Start learning</strong><span class="small">Up to 10 signs per session</span></span></span><span class="chips" role="group" aria-label="Category">${categories.map((c,i)=>btn(`${esc(c.name)} <span class="chip-count">${readError?'—':readyIn(c)}</span>`,'home-cat',`chip ${c===selected?'active':''}`,`data-index="${i}" aria-pressed="${c===selected}"`)).join('')}</span>${btn(`Start ${esc(selected.name)}`,'category','primary',`data-category="${selected.id}" ${readError?'disabled':''}`)}</section>`:'';
    const empty=emptyCategory?`<div class="toast">No signs are ready in ${esc(cat(emptyCategory)?.name)}. You can still browse all signs. ${btn('Browse this category','browse-category','text-btn',`data-category="${emptyCategory}"`)}</div>`:'';
    const tiles=`<div class="tile-grid">${btn(`<span class="tile-icon review">${icon('repeat')}</span><span><strong>Review ${readError?'—':review}</strong><span class="small">Words to go over</span></span>`,'review','tile',!review||readError?'disabled':'')}${btn(`<span class="tile-icon">${icon('book')}</span><span><strong>All signs</strong><span class="small">${categories.length} decks · ${cards.length} words</span></span>`,'browse','tile')}${btn(`<span class="tile-icon quiz">${icon('spark')}</span><span><strong>Quiz</strong><span class="small">Pick the word that fits · 4 choices</span></span>`,'quiz','tile wide',readError?'disabled':'')}</div>`;
    return `<header class="appbar brand"><span class="logo" aria-hidden="true">간</span><span class="brand-name">Sign Swipe</span></header><div class="content home"><h1 class="greeting">Good <em>${greeting()}!</em></h1>${readError?`<div class="error" role="alert">We couldn’t open your progress.${btn('Try again','read-retry','text-btn')}${btn('Reset progress','reset','text-btn')}</div>`:streakCard}${learn}${empty}${tiles}${errorBlock()}</div>${tabs('home')}`;
  }
  function onboarding(){const example=cards[0];return `<div class="intro"><div class="intro-head"><span class="logo" aria-hidden="true">간</span><h1>Read the sign.<br>Swipe your answer.</h1><p>20 AI-created Korean street scenes</p></div><figure class="intro-card"><img src="${photo(example?.photo||'shelter')}" alt="Example street scene with a Korean sign"><figcaption>Example</figcaption></figure><div class="intro-guide"><div class="guide review"><span class="guide-icon">${icon('close')}</span><span><strong>Swipe left</strong><span>Don’t know it. See the meaning.</span></span></div><div class="guide known"><span class="guide-icon">${icon('check')}</span><span><strong>Swipe right</strong><span>You know it. Hold to check the meaning.</span></span></div></div>${errorBlock()}</div><footer class="intro-footer">${btn(onboardingReplay?'Done':'Start','onboarding-done','primary',busy?'disabled':'')}</footer>`;}
  function browse(){
    const items=cards.filter(c=>c.category===browseCategory),sets=[];for(let i=0;i<items.length;i+=10)sets.push(items.slice(i,i+10));
    const kind=id=>statusOf(id)==='KNOWN'?['known','Known']:statusOf(id)==='REVIEW'?['review','Review again']:['new','New'];
    const legend=`<div class="legend" aria-hidden="true"><span><span class="dot known"></span>Known</span><span><span class="dot review"></span>Review</span><span><span class="dot new"></span>New</span></div>`;
    return `${appbar('All signs')}<div class="content"><div class="chips" role="group" aria-label="Category">${categories.map(c=>btn(esc(c.name),'browse-filter',`chip ${c.id===browseCategory?'active':''}`,`data-category="${c.id}" aria-pressed="${c.id===browseCategory}"`)).join('')}</div>${sets.map((set,i)=>`<section class="set-card"><div class="set-head"><strong>Set ${i+1}</strong><span class="small">${set.length} signs · known ones included</span></div><div class="word-grid">${set.map(c=>{const [k,name]=kind(c.id);return `<span class="word-cell"><span lang="ko">${esc(c.korean)}</span><span class="dot ${k}" aria-hidden="true"></span><span class="sr-only">${name}</span></span>`;}).join('')}</div>${legend}${btn('Start this set','set','primary',`data-set="${i}" ${busy||readError?'disabled':''}`)}</section>`).join('')}${errorBlock()}</div>`;
  }
  function imageView(c,kind){
    if(missingPhotos.has(c.photo))return `<div class="photo-error">${icon('eye')}<strong>Image unavailable</strong>${btn('Try again','image-retry','secondary',`data-photo="${c.photo}"`)}${kind==='learn'?btn('Skip this sign','skip','text-btn'):''}</div>`;
    return `<div class="${kind==='learn'?'photo-wrap':'detail-photo'}" id="${kind==='learn'?'swipe-card':'detail-photo'}" tabindex="0" role="button" aria-label="Open photo: ${esc(c.korean)}"><span class="drag-label" aria-hidden="true"></span><img src="${photo(c.photo)}" alt="${esc(c.korean)} — photographed sign" data-image="${c.photo}" draggable="false"><button class="expand" data-action="photo" aria-label="Expand photo">${icon('expand')}</button></div>${kind==='learn'?creditLine(c.photo):''}`;
  }
  function summary(){
    const s=state.session;if(!s){route='home';return home();}
    const values=Object.values(s.results),known=values.filter(v=>v==='KNOWN').length,review=values.filter(v=>v==='REVIEW').length;
    const toReview=Object.keys(s.results).filter(id=>s.results[id]==='REVIEW').map(card).filter(Boolean);
    const info=L.streak(state.studyDays,Date.now());
    const goal=info.goalMet?'today’s goal met':`${info.todayCount} of ${info.goal} today`;
    const list=toReview.length?`<section class="word-list" aria-label="Signs to review">${toReview.map(c=>`<div><strong lang="ko">${esc(c.korean)}</strong><span>${esc(c.meaning)}</span></div>`).join('')}</section>`:'<p class="small center">No signs marked for review in this session.</p>';
    return `<header class="appbar">${btn(icon('close'),'back','icon-btn','aria-label="Close results"')}</header><div class="content summary"><div class="summary-head">${flame}<h1>${info.current?`${info.current}-day streak!`:'Session complete'}</h1><p>${info.current?`Session complete · ${goal}`:goal} · ${values.length} signs</p></div><div class="week-card">${weekStrip()}</div><div class="stat-pair"><div class="stat known"><strong>${known}</strong><span>I know it</span></div><div class="stat review"><strong>${review}</strong><span>Review tomorrow</span></div></div>${s.excludedCards.length?`<p class="small center">Unavailable signs skipped: ${s.excludedCards.length}</p>`:''}${list}${errorBlock()}</div><footer class="summary-actions"><div class="action-pair">${review?btn(`Review ${review} again`,'session-review','secondary review'):''}${btn('Back to home','home','primary')}</div>${undoSnapshot?btn('Undo last swipe','undo','text-btn'):''}</footer>`;
  }
  function records(){
    const met=Object.keys(state.records),toReview=met.filter(id=>L.isReview(state.records[id])).length,known=met.length-toReview;
    const items=cards.filter(c=>state.records[c.id]&&(recordFilter==='ALL'||statusOf(c.id)===recordFilter));
    items.sort((a,b)=>state.records[b.id].lastStudiedAt-state.records[a.id].lastStudiedAt||a.id.localeCompare(b.id));
    const row=c=>{const r=state.records[c.id];return `<button class="word-card" data-action="detail" data-id="${c.id}">${levelChip(r)}<strong lang="ko">${esc(c.korean)}</strong><span class="word-card-foot">${levelDots(r.level)}<span class="small">${esc(cat(c.category).name)} · ${dueText(r)}</span></span></button>`;};
    const filters=[['ALL','All',met.length],['REVIEW','To review',toReview],['KNOWN','Known',known]].map(([value,name,n])=>btn(`${name} ${n}`,'record-filter',`tab ${recordFilter===value?'active':''}`,`data-filter="${value}" aria-pressed="${recordFilter===value}"`)).join('');
    const empty=`<div class="empty"><div class="empty-icon">${icon('book')}</div><h2>${met.length?'Nothing in this filter.':'Your collection starts here.'}</h2><p>${met.length?'No signs in this filter.':'Signs you swipe will appear here.'}</p>${btn(met.length?'Show all':'Start learning',met.length?'show-all':'home')}</div>`;
    return `<header class="appbar page-title"><h1>My words</h1></header><div class="tab-row" role="group" aria-label="Filter">${filters}</div><div class="content">${readError?`<div class="error">We couldn’t open your progress.${btn('Try again','read-retry','text-btn')}</div>`:items.length?`<div class="word-cards">${items.map(row).join('')}</div>`:empty}</div>${tabs('records')}`;
  }
  const date=value=>new Intl.DateTimeFormat('en-GB',{day:'numeric',month:'short',year:'numeric',hour:'2-digit',minute:'2-digit'}).format(value);
  function detail(){
    const c=card(detailId),r=state.records[detailId];if(!c||!r){route='records';return records();}
    const credit=photos[c.photo];
    const source=credit.kind==='generated'?`<p>AI-generated fictional storefront.<br>Inspired by ${esc(c.location)}.<br>${esc(credit.modification)}<br>This is a learning scene, not a real business listing.</p>`:`<p>Photo: ${esc(credit.author)}<br>${esc(credit.license)}</p><a href="${esc(credit.source)}" target="_blank" rel="noopener">View original photograph ↗</a>`;
    const due=L.isDue(r,Date.now());
    return `${appbar(cat(c.category).name,'home',levelChip(r))}<div class="content detail">${imageView(c,'detail')}<section class="word-panel"><span class="small">${esc(c.location)}</span><h2 lang="ko">${esc(c.korean)}</h2><h3>${esc(c.meaning)}</h3><p>${esc(c.context)}</p>${speechControl(c)}</section><section class="level-panel"><div class="level-head"><span><span class="small">Memory level</span><strong>${levelName(r.level)} · ${r.level} of 5</strong></span>${levelDots(r.level)}</div><dl class="detail-stats"><div><dt>Correct</dt><dd>${r.correctCount}</dd></div><div><dt>Wrong</dt><dd>${r.wrongCount}</dd></div></dl></section><dl class="detail-stats"><div><dt>Last studied</dt><dd>${date(r.lastStudiedAt)}</dd></div><div><dt>Next review</dt><dd class="${due?'due':''}">${date(r.nextReviewAt)}${due?'<br>Ready to revisit':''}</dd></div></dl><details class="source"><summary>About this scene</summary>${source}</details></div>`;
  }
  function voiceSettings(){
    if(voices.length<2)return '';
    const covered=cards.filter(c=>speechAssets[c.id]).length;
    const sample=cards.find(c=>speechAssets[c.id]);
    return `<section class="settings-section"><h2>Korean voice</h2><div class="chips" role="group" aria-label="Korean voice">${voices.map(v=>`<button class="chip${v===voice?' active':''}" data-action="voice" data-voice="${esc(v.id)}" aria-pressed="${v===voice}">${esc(v.voice_name)} · ${esc(v.provider)}</button>`).join('')}</div><p class="small">Choose who reads the Korean words aloud.${covered<cards.length?` ${covered} of ${cards.length} signs have audio in this voice.`:''}</p>${sample?speechControl(sample):''}</section>`;
  }
  function settings(){
    const nothing=!Object.keys(state.records).length&&!state.session&&!readError;
    return `<header class="appbar page-title"><h1>Settings</h1></header><div class="content">${voiceSettings()}<section class="settings-section"><h2>Quiz grading</h2><div class="chips" role="group" aria-label="Quiz grading">${[['INSTANT','Instant'],['CHECK','Check first']].map(([value,name])=>`<button class="chip${grading===value?' active':''}" data-action="grading" data-grading="${value}" aria-pressed="${grading===value}">${name}</button>`).join('')}</div><p class="small">${grading==='INSTANT'?'Tapping a choice submits it right away.':'Tap a choice, then press Check answer. You can change your choice before checking.'}</p></section><section class="settings-card"><button class="link-row" data-action="tutorial"><span>How swiping works</span>${icon('chev')}</button>${btn('Reset learning progress','reset','link-row danger-row',nothing||busy?'disabled':'')}</section>${nothing?'<p class="small">No learning progress to reset.</p>':''}<p class="small">Your progress is stored only on this device. It is not synced to an account.</p>${notice?`<div class="toast" role="status">${esc(notice)}</div>`:''}${errorBlock()}</div>${tabs('settings')}`;
  }
  // SC-10: the month calendar reads the same study-day counts that drive the streak.
  function streakScreen(){
    const now=Date.now(),days=state.studyDays||{},info=L.streak(days,now),today=info.today;
    const base=new Date(now),view=new Date(base.getFullYear(),base.getMonth()-streakMonth,1);
    const y=view.getFullYear(),m=view.getMonth(),prefix=`${y}-${String(m+1).padStart(2,'0')}`;
    const studied=Object.keys(days).filter(k=>k.startsWith(prefix)&&days[k]>0),signs=studied.reduce((n,k)=>n+days[k],0);
    const lead=(view.getDay()+6)%7,length=new Date(y,m+1,0).getDate();
    const cells=[...Array(lead).fill('<span class="cal-day blank"></span>'),...Array.from({length},(_,i)=>{
      const k=`${prefix}-${String(i+1).padStart(2,'0')}`,n=days[k]||0;
      const cls=[n>=info.goal?'goal':n>0?'studied':'',k===today?'today':'',k>today?'future':''].join(' ');
      return `<span class="cal-day ${cls}" aria-label="${i+1}${n?`: ${n} sign${n===1?'':'s'}`:''}">${i+1}</span>`;
    })];
    const month=new Intl.DateTimeFormat('en-GB',{month:'long',year:'numeric'}).format(view),short=new Intl.DateTimeFormat('en-GB',{month:'short'}).format(view);
    const message=!info.current?'Study 1 sign today to start a streak.':info.todayCount?`Study 1 more sign tomorrow to make it ${info.current+1}.`:'Study 1 sign today to keep it going.';
    const earliest=Object.keys(days).sort()[0],canPrev=!!earliest&&earliest.slice(0,7)<prefix;
    return `${appbar('Study streak')}<div class="content streak-page"><section class="streak-hero">${flame}<div><strong>${info.current} day${info.current===1?'':'s'}</strong><span>${message}</span></div></section><div class="stat-row"><div><strong>${info.best}</strong><span>Best streak</span></div><div><strong>${studied.length}</strong><span>Days in ${short}</span></div><div><strong>${signs}</strong><span>Signs in ${short}</span></div></div><section class="calendar" aria-label="${month} study days"><div class="cal-head">${btn(icon('back'),'month-prev','icon-btn',`aria-label="Previous month" ${canPrev?'':'disabled'}`)}<strong>${month}</strong>${btn(icon('chev'),'month-next','icon-btn',`aria-label="Next month" ${streakMonth>0?'':'disabled'}`)}</div><div class="cal-grid">${'MTWTFSS'.split('').map(d=>`<span class="cal-dow" aria-hidden="true">${d}</span>`).join('')}${cells.join('')}</div><div class="legend" aria-hidden="true"><span><span class="dot goal"></span>Goal met (10+)</span><span><span class="dot studied"></span>Studied</span><span><span class="dot today"></span>Today</span></div></section><p class="small">A day counts when you mark a sign or answer a quiz question. Days follow your phone’s local time.</p></div>`;
  }
  // SC-11 to SC-13: four-choice quiz. Answers are saved as they are submitted; the quiz itself has no undo.
  const quizRequest=()=>({mode:quizSetup.mode,category:quizSetup.mode==='CATEGORY'?quizSetup.category:undefined});
  const quizAvailable=request=>readError?0:M.candidates(cards,bank,state.records,request).length;
  function quizStart(){
    const modes=[['RANDOM','Random','Any word, new ones included'],['MISTAKE','Mistakes','Words you missed and are still learning'],['CATEGORY','Category','Words from one deck']];
    const n=quizAvailable(quizRequest()),length=Math.min(M.DEFAULT_LENGTH,n);
    const list=modes.map(([mode,name,hint])=>{const count=quizAvailable({mode,category:mode==='CATEGORY'?quizSetup.category:undefined});return btn(`<span><strong>${name}</strong><span class="small">${hint}</span></span><span class="mode-count">${count}</span>`,'quiz-mode',`mode-option ${quizSetup.mode===mode?'active':''}`,`data-mode="${mode}" aria-pressed="${quizSetup.mode===mode}"`);}).join('');
    const catChips=quizSetup.mode==='CATEGORY'?`<div class="chips" role="group" aria-label="Quiz category">${categories.map(c=>btn(`${esc(c.name)} <span class="chip-count">${quizAvailable({mode:'CATEGORY',category:c.id})}</span>`,'quiz-cat',`chip ${c.id===quizSetup.category?'active':''}`,`data-category="${c.id}" aria-pressed="${c.id===quizSetup.category}"`)).join('')}</div>`:'';
    const info=!n?(quizSetup.mode==='MISTAKE'?'No mistakes to practise right now. Words you miss in a swipe or a quiz show up here while you are still learning them.':'No questions are available here yet.')
      :n<M.DEFAULT_LENGTH?`Only ${n} word${n===1?'':'s'} available, so this quiz has ${n} question${n===1?'':'s'}.`:`${length} questions · one per word`;
    return `${appbar('Quiz')}<div class="content quiz-start"><p class="quiz-lead">Read the English clue and pick the Korean word that fits.</p><div class="mode-list" role="group" aria-label="Quiz mode">${list}</div>${catChips}<p class="small quiz-info" role="status">${info}</p><p class="small">Grading: ${grading==='INSTANT'?'Instant':'Check first'} · change it in Settings.</p>${errorBlock()}</div><footer class="summary-actions">${btn('Start quiz','quiz-start','primary',n?'':'disabled')}</footer>`;
  }
  function quizScreen(){
    if(!quizRun||M.finished(quizRun)){route='quiz-start';return quizStart();}
    const q=quizRun.questions[quizRun.index],done=quizRun.answers.length>quizRun.index,given=done?quizRun.answers[quizRun.index]:null;
    const total=quizRun.questions.length,c=card(q.cardId);
    const options=q.options.map((word,i)=>{
      const look=done?(i===q.answerIndex?'correct':i===given.choice?'wrong':'dim'):(quizPick===i?'picked':'');
      const mark=done&&i===q.answerIndex?icon('check'):done&&i===given.choice?icon('close'):'';
      return `<button class="quiz-option ${look}" data-action="quiz-option" data-index="${i}" lang="ko" ${done?'disabled':''} aria-pressed="${quizPick===i||given?.choice===i}">${esc(word)}${mark}</button>`;
    }).join('');
    const feedback=done?`<section class="quiz-feedback ${given.correct?'known':'review'}" role="status"><strong>${given.correct?'Correct':'Not quite'}</strong><span><span lang="ko">${esc(c.korean)}</span> · ${esc(c.meaning)}</span>${speechControl(c)}</section>`:'';
    const last=quizRun.index+1===total;
    const action=done?btn(last?'See results':'Next question','quiz-next','primary'):grading==='CHECK'?btn('Check answer','quiz-check','primary',quizPick===null?'disabled':''):'';
    return `<header class="appbar quiz-bar">${btn(icon('close'),'back','icon-btn','aria-label="Leave quiz"')}<span class="count" aria-label="Question ${quizRun.index+1} of ${total}">${quizRun.index+1} / ${total}</span><span class="appbar-spacer"></span></header><div class="session-track" role="progressbar" aria-label="Quiz progress" aria-valuenow="${quizRun.answers.length}" aria-valuemin="0" aria-valuemax="${total}"><span style="width:${quizRun.answers.length/total*100}%"></span></div><div class="content quiz-question"><p class="quiz-type">${q.type==='SITUATION'?'Situation':'Definition'}</p><h2 class="quiz-prompt">${esc(q.prompt)}</h2><div class="quiz-options" role="group" aria-label="Choices">${options}</div>${feedback}${errorBlock()}</div><footer class="summary-actions">${action}</footer>`;
  }
  function quizResult(){
    if(!quizRun){route='quiz-start';return quizStart();}
    const s=M.summary(quizRun),wrong=s.wrongIds.map(card).filter(Boolean);
    const list=wrong.length?`<section class="word-list" aria-label="Words you missed">${wrong.map(c=>`<div><strong lang="ko">${esc(c.korean)}</strong><span>${esc(c.meaning)}</span></div>`).join('')}</section>`:'<p class="small center">No wrong answers this time.</p>';
    return `<header class="appbar">${btn(icon('close'),'back','icon-btn','aria-label="Close results"')}</header><div class="content summary"><div class="summary-head"><h1>Quiz complete</h1><p>${s.correct} of ${s.total} correct</p></div><div class="stat-pair"><div class="stat known"><strong>${s.rate}%</strong><span>Accuracy</span></div><div class="stat review"><strong>${wrong.length}</strong><span>To review</span></div></div>${list}${errorBlock()}</div><footer class="summary-actions"><div class="action-pair">${wrong.length?btn('Review wrong words','quiz-review-wrong','secondary review'):''}${btn('Play again','quiz-again','primary')}</div>${btn('Back to home','home','text-btn')}</footer>`;
  }
  function startQuiz(){
    if(readError){progressError();return;}
    const run=M.buildQuiz(cards,bank,state.records,quizRequest());
    if(!run.questions.length){render();return;}
    quizRun=run;quizPick=null;nav('quiz');
  }
  function submitQuiz(choice){
    if(!quizRun||busy||quizRun.answers.length>quizRun.index)return;
    speech.stop();
    let out;
    perform(()=>{out=M.answer(quizRun,state,choice,Date.now());return out.state;},()=>{
      // A quiz answer changes the records, so the last swipe can no longer be undone.
      quizRun=out.run;quizPick=null;undoSnapshot=null;clearKnownCheck();
    },'Couldn’t save your answer.');
  }
  function pickQuiz(choice){
    if(!quizRun||busy||quizRun.answers.length>quizRun.index)return;
    if(grading==='INSTANT')submitQuiz(choice);else{quizPick=choice;render();}
  }
  function nextQuiz(){
    if(!quizRun||busy||quizRun.answers.length===quizRun.index)return;
    speech.stop();quizRun=M.advance(quizRun);
    if(M.finished(quizRun))nav('quiz-result');else{resetScroll=true;render();}
  }
  function leaveQuiz(){
    const answered=quizRun.answers.length;
    if(!answered||M.finished(quizRun)){quizRun=null;nav('home');return;}
    dialog('Leave this quiz?',`Your ${answered} answer${answered===1?' is':'s are'} saved. The remaining questions will be dropped.`,[
      {text:'Leave quiz',action:()=>{closeOverlay();quizRun=null;nav('home');}},
      {text:'Keep going',style:'text-btn',action:closeOverlay}
    ]);
  }
  function render(){
    detachSwipe();detachSwipe=()=>{};
    const focusAction=document.activeElement?.dataset?.action;
    const old=screen.querySelector('.content');
    if(old && screen.dataset.route && !resetScroll)scrolls[screen.dataset.route]=old.scrollTop;
    if(resetScroll){scrolls[route]=0;resetScroll=false;}
    screen.innerHTML=({home,onboarding,browse,learn:quizLearning,summary,records,detail,settings,streak:streakScreen,'quiz-start':quizStart,quiz:quizScreen,'quiz-result':quizResult}[route]||home)();
    screen.dataset.screen={onboarding:'SC-01',home:'SC-02',browse:'SC-03',learn:'SC-04',summary:'SC-05',records:'SC-06',detail:'SC-07',settings:'SC-08',streak:'SC-10','quiz-start':'SC-11',quiz:'SC-12','quiz-result':'SC-13'}[route];
    screen.dataset.route=route;
    syncSpeechUI();
    const content=screen.querySelector('.content');if(content)content.scrollTop=scrolls[route]||0;
    screen.querySelectorAll('[data-image]').forEach(img=>img.addEventListener('error',()=>{missingPhotos.add(img.dataset.image);render();},{once:true}));
    if(focusAction&&previousRoute===route)screen.querySelector(`[data-action="${focusAction}"]`)?.focus({preventScroll:true});
    if(busy)screen.querySelectorAll('button').forEach(b=>b.disabled=true);
    const swipe=screen.querySelector('#swipe-card');if(swipe)bindSwipe(swipe);
    const detailPhoto=screen.querySelector('#detail-photo');if(detailPhoto){detailPhoto.addEventListener('click',openPhoto);detailPhoto.addEventListener('keydown',e=>{if(e.key==='Enter'){e.preventDefault();openPhoto();}});}
    if(state.pendingAnswer)showAnswer();
  }
  function bindSwipe(node){
    detachSwipe=window.SignSwipe.bind(node,{frame:document.querySelector('#app'),onCommit:status=>mark(status),onTap:openPhoto,onPeek:showPeek,canStart:()=>!busy&&!errorMessage&&!state.pendingAnswer});
  }
  function closeOverlay(){overlay.querySelector('dialog')?.close();overlay.innerHTML='';}
  function dialog(title,message,buttons){
    closeOverlay();overlay.innerHTML=`<dialog class="dialog"><h2>${esc(title)}</h2><p>${esc(message)}</p><div class="modal-actions">${buttons.map((b,i)=>btn(b.text,'modal-'+i,b.style||'primary')).join('')}</div></dialog>`;
    const dlg=overlay.querySelector('dialog');dlg.showModal();dlg.addEventListener('cancel',e=>{e.preventDefault();closeOverlay();});
    buttons.forEach((b,i)=>dlg.querySelector(`[data-action="modal-${i}"]`).addEventListener('click',()=>{if(!busy)b.action();}));
    dlg.addEventListener('click',e=>{if(e.target===dlg){const r=dlg.getBoundingClientRect();if(e.clientX<r.left||e.clientX>r.right||e.clientY<r.top||e.clientY>r.bottom)closeOverlay();}});
  }
  function progressError(){dialog('We couldn’t open your progress.','Try again, or reset your learning progress to start over.',[{text:'Try again',action:readAgain},{text:'Reset progress',style:'danger',action:resetDialog},{text:'Cancel',style:'text-btn',action:closeOverlay}]);}
  function readAgain(){try{state=L.load(localStorage);readError=false;route=state.pendingAnswer?'learn':state.onboarding?'home':'onboarding';closeOverlay();render();}catch{readError=true;progressError();}}
  function resetDialog(){dialog('Reset learning progress?','This removes your saved choices and current session from this device. The sign photos will stay.',[{text:'Reset progress',style:'danger',action:()=>{
    overlay.querySelectorAll('button').forEach(b=>b.disabled=true);
    perform(()=>({...L.createState(),onboarding:readError?true:state.onboarding}),()=>{readError=false;undoSnapshot=null;quizRun=null;recordFilter='ALL';for(const key in scrolls)delete scrolls[key];closeOverlay();notice='Learning progress reset.';if(route==='learn'||route==='summary')nav('home');},'Couldn’t reset your progress.');
    closeOverlay();
  }},{text:'Cancel',style:'text-btn',action:closeOverlay}]);}
  function openPhoto(){if(busy)return;speech.stop();const c=route==='learn'?current():card(detailId);if(!c||missingPhotos.has(c.photo))return;closeOverlay();overlay.innerHTML=`<dialog class="dialog photo-dialog" data-screen="SC-09">${appbar('Photo','close','<span class="zoom-label">100%</span>')}<div class="zoom-canvas"><img src="${photo(c.photo)}" alt="${esc(c.korean)}"/></div><div class="zoom-controls">${roundBtn({glyph:icon('minus'),label:'Zoom out',action:'zoom-out',tone:'ink'})}${roundBtn({glyph:icon('repeat'),label:'Reset view',action:'zoom-reset',tone:'ink'})}${roundBtn({glyph:icon('plus'),label:'Zoom in',action:'zoom-in',tone:'ink'})}</div></dialog>`;const dlg=overlay.querySelector('dialog');dlg.querySelector('[data-action="back"]').setAttribute('aria-label','Close photo');dlg.showModal();dlg.addEventListener('cancel',e=>{e.preventDefault();closeOverlay();});dlg.querySelector('[data-action="back"]').addEventListener('click',e=>{e.stopPropagation();closeOverlay();});
    const canvas=dlg.querySelector('.zoom-canvas'),img=canvas.querySelector('img'),pointers=new Map();let scale=1,x=0,y=0,pinch=null;
    function draw(){x=Math.max(-canvas.clientWidth*(scale-1)/2,Math.min(canvas.clientWidth*(scale-1)/2,x));y=Math.max(-canvas.clientHeight*(scale-1)/2,Math.min(canvas.clientHeight*(scale-1)/2,y));img.style.transform=`translate(${x}px,${y}px) scale(${scale})`;dlg.querySelector('.zoom-label').textContent=Math.round(scale*100)+'%';}
    dlg.querySelector('[data-action="zoom-in"]').onclick=()=>{scale=Math.min(4,scale+.5);draw();};dlg.querySelector('[data-action="zoom-out"]').onclick=()=>{scale=Math.max(1,scale-.5);draw();};dlg.querySelector('[data-action="zoom-reset"]').onclick=()=>{scale=1;x=y=0;draw();};
    canvas.addEventListener('pointerdown',e=>{canvas.setPointerCapture(e.pointerId);pointers.set(e.pointerId,{x:e.clientX,y:e.clientY});if(pointers.size===2){const [a,b]=[...pointers.values()];pinch={distance:Math.hypot(a.x-b.x,a.y-b.y),scale};}});
    canvas.addEventListener('pointermove',e=>{const old=pointers.get(e.pointerId);if(!old)return;pointers.set(e.pointerId,{x:e.clientX,y:e.clientY});if(pointers.size===2&&pinch){const[a,b]=[...pointers.values()];scale=Math.max(1,Math.min(4,pinch.scale*Math.hypot(a.x-b.x,a.y-b.y)/pinch.distance));}else if(scale>1){x+=e.clientX-old.x;y+=e.clientY-old.y;}draw();});
    for(const event of ['pointerup','pointercancel'])canvas.addEventListener(event,e=>{pointers.delete(e.pointerId);pinch=null;});
  }
  function handleAction(e){
    const b=e.target.closest('[data-action]');if(!b||b.disabled||busy)return;
    const action=b.dataset.action;
    if(state.pendingAnswer&&!['answer-continue','undo','audio','retry','cancel-error'].includes(action))return;
    const actions={
      home:()=>nav('home'),records:()=>nav('records'),settings:()=>nav('settings'),browse:()=>nav('browse'),
      back:()=>route==='quiz'?leaveQuiz():nav(({detail:'records',learn:'home',summary:'home',settings:'home',browse:'home','quiz-start':'home','quiz-result':'home'})[route]||'home'),
      'onboarding-done':()=>{if(readError){progressError();return;}if(onboardingReplay){onboardingReplay=false;nav('settings');}else perform(()=>({...state,onboarding:true}),()=>nav('home'),'Couldn’t save your preference.');},
      tutorial:()=>{onboardingReplay=true;nav('onboarding');},
      category:()=>requestSession({mode:'NEW',category:b.dataset.category}),
      review:()=>requestSession({mode:'REVIEW'}),
      'session-review':()=>requestSession({mode:'REVIEW',ids:Object.keys(state.session.results).filter(id=>state.session.results[id]==='REVIEW'),scope:'SESSION_REVIEW'}),
      continue:()=>{meaning=false;nav('learn');},
      'browse-category':()=>{browseCategory=b.dataset.category;nav('browse');},
      'home-cat':()=>{homeIndex=Number(b.dataset.index);emptyCategory=null;render();},
      streak:()=>{streakMonth=0;nav('streak');},'month-prev':()=>{streakMonth++;render();},'month-next':()=>{streakMonth=Math.max(0,streakMonth-1);render();},
      'browse-filter':()=>{browseCategory=b.dataset.category;resetScroll=true;render();},
      set:()=>{const index=Number(b.dataset.set),ids=cards.filter(c=>c.category===browseCategory).slice(index*10,index*10+10).map(c=>c.id);requestSession({mode:'BROWSE',category:browseCategory,ids,set:index});},
      meaning:()=>{meaning=!meaning;render();},photo:openPhoto,audio:()=>speech.play(b.dataset.audioId),voice:()=>chooseVoice(b.dataset.voice),
      'mark-review':()=>mark('REVIEW'),'mark-known':()=>mark('KNOWN',true),'not-known':changeToReview,undo:()=>{clearKnownCheck();undoLast();},
      'answer-continue':acknowledgeAnswer,
      quiz:()=>nav('quiz-start'),'quiz-mode':()=>{quizSetup={...quizSetup,mode:b.dataset.mode};render();},'quiz-cat':()=>{quizSetup={...quizSetup,category:b.dataset.category};render();},
      'quiz-start':startQuiz,'quiz-option':()=>pickQuiz(Number(b.dataset.index)),'quiz-check':()=>{if(quizPick!==null)submitQuiz(quizPick);},'quiz-next':nextQuiz,
      'quiz-again':()=>{quizRun=null;nav('quiz-start');},
      'quiz-review-wrong':()=>{const ids=M.summary(quizRun).wrongIds;requestSession({mode:'REVIEW',ids});},
      grading:()=>chooseGrading(b.dataset.grading),
      'record-filter':()=>{recordFilter=b.dataset.filter;resetScroll=true;render();},
      'show-all':()=>{recordFilter='ALL';render();},detail:()=>{detailId=b.dataset.id;nav('detail');},
      reset:resetDialog,'read-retry':readAgain,
      retry:()=>retryAction?.(),'cancel-error':()=>{errorMessage='';retryAction=null;render();},
      'image-retry':()=>{missingPhotos.delete(b.dataset.photo);render();},
      skip:()=>{speech.stop();perform(()=>L.skip(state,current().id),()=>{undoSnapshot=null;meaning=false;if(state.session.state==='COMPLETED'&&state.session.cardIds.length)nav('summary');},'Couldn’t skip this sign.');}
    };actions[action]?.();
  }
  screen.addEventListener('click',handleAction);overlay.addEventListener('click',handleAction);
  window.addEventListener('popstate',()=>{if(busy)return;speech.stop();closeOverlay();if(route==='summary')undoSnapshot=null;route=state.pendingAnswer?'learn':location.hash.slice(1)||'home';if(route==='learn'&&!state.session)route='home';if((route==='quiz'||route==='quiz-result')&&!quizRun)route='quiz-start';render();});
  window.addEventListener('resize',positionAnswer);
  window.addEventListener('pagehide',()=>speech.stop());
  window.addEventListener('visibilitychange',()=>{if(document.hidden)speech.stop();});
  history.replaceState(null,'','#'+route);render();if(readError)progressError();
})();
