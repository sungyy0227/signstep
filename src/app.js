(() => {
  'use strict';
  const L=window.SignLearning, Q=window.SignQuiz, {cards,categories}=window.SignContent, photos=window.SignPhotos;
  const screen=document.querySelector('#screen'), overlay=document.querySelector('#overlay');
  const paths={arrow:'M5 12h14m-5-5 5 5-5 5',back:'m14 6-6 6 6 6',close:'m6 6 12 12M18 6 6 18',check:'m5 12 4 4L19 6',repeat:'M4 10a8 8 0 1 1 1 8M4 4v6h6',book:'M4 4h6l2 2 2-2h6v15h-6l-2 2-2-2H4zM12 6v15',home:'m3 10 9-7 9 7v10h-6v-7H9v7H3z',settings:'M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8M12 2v3m0 14v3M2 12h3m14 0h3M5 5l2 2m10 10 2 2M5 19l2-2M17 7l2-2',train:'M6 4h12v13H6zM8 2h8M6 9h12M9 4v5M8 14h.1M16 14h.1M8 17l-3 4m11-4 3 4M8 20h8',cup:'M4 8h12v9a3 3 0 0 1-3 3H7a3 3 0 0 1-3-3zM16 9h2a3 3 0 0 1 0 6h-2M7 2v3m5-3v3',shop:'M3 9h18l-2-6H5zM5 9v12h14V9M10 21v-7h4v7',expand:'M8 3H3v5m13-5h5v5M3 16v5h5m13-5v5h-5',eye:'M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12zM12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6',plus:'M12 5v14M5 12h14',minus:'M5 12h14',leaf:'M20 3C6 2 2 9 6 16s14 1 14-13zM5 21 17 7',spark:'m12 2 3 7 7 3-7 3-3 7-3-7-7-3 7-3z'};
  const icon=(name)=>`<svg class="icon" viewBox="0 0 24 24" aria-hidden="true"><path d="${paths[name]||paths.arrow}"/></svg>`;
  const esc=v=>String(v??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
  const cat=id=>categories.find(c=>c.id===id), card=id=>cards.find(c=>c.id===id);
  const photo=key=>photos[key].data;
  const creditLine=key=>`<p class="photo-credit">${esc(photos[key].license)} · ${esc(photos[key].author)}</p>`;
  const btn=(text,action,style='primary',attrs='')=>`<button class="${style}" data-action="${action}" ${attrs}>${text}</button>`;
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
  let route=readError?'home':state.pendingAnswer?'learn':state.onboarding?'home':'onboarding', previousRoute=route, meaning=false, undoSnapshot=null;
  let browseCategory=categories[0]?.id||'food', recordFilter='ALL', detailId=null, onboardingReplay=false;
  let busy=false, errorMessage='', retryAction=null, notice='', emptyCategory=null, resetScroll=false;
  const scrolls={}, missingPhotos=new Set();
  let detachSwipe=()=>{};
  const current=()=>card(state.session?.cardIds[state.session.cursor]);
  const reviewIds=()=>cards.filter(c=>state.records[c.id]?.status==='REVIEW').map(c=>c.id);
  function nav(next) {
    speech.stop();
    const content=screen.querySelector('.content');
    if(content)scrolls[route]=content.scrollTop;
    if(route==='summary' && next!=='learn')undoSnapshot=null;
    previousRoute=route;route=next;notice='';errorMessage='';retryAction=null;
    history.pushState(null,'','#'+next);render();
  }
  function appbar(title,back='home',right='') {
    return `<header class="appbar">${btn(icon(back==='close'?'close':'back'),'back','icon-btn',`aria-label="${back==='close'?'Close learning':'Go back'}" ${busy?'disabled':''}`)}<h1>${esc(title)}</h1>${right}</header>`;
  }
  function tabs(active) {return `<nav class="nav" aria-label="Main navigation">${btn(`${icon('home')}<span>Learn</span>`,'home',active==='home'?'active':'')}${btn(`${icon('book')}<span>My signs</span>`,'records',active==='records'?'active':'')}</nav>`;}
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
  function mark(status) {
    if(!current()||busy||errorMessage||state.pendingAnswer||missingPhotos.has(current().photo))return;
    speech.stop();
    let result;
    perform(()=>{result=Q.choose(state,current().id,status,Date.now());return result.state;},()=>{
      undoSnapshot=result.undo;meaning=false;if(state.session.state==='COMPLETED'&&!state.pendingAnswer)nav('summary');
    });
  }
  function undoLast(){if(!undoSnapshot||busy)return;speech.stop();const snapshot=undoSnapshot;perform(()=>L.undo(snapshot),()=>{undoSnapshot=null;meaning=false;closeOverlay();nav('learn');},'Couldn’t undo your last choice.');}
  function acknowledgeAnswer(){
    if(!state.pendingAnswer||busy)return;speech.stop();
    perform(()=>Q.acknowledge(state),()=>{closeOverlay();if(state.session.state==='COMPLETED')nav('summary');},'Couldn’t save your answer confirmation.');
  }
  function showAnswer(){
    const c=card(state.pendingAnswer);if(!c)return;
    closeOverlay();
    overlay.innerHTML=`<dialog class="dialog answer-dialog" aria-labelledby="answer-title"><p class="eyebrow">LET’S MAKE IT FAMILIAR</p><h2 id="answer-title" lang="ko">${esc(c.korean)}</h2><h3>${esc(c.meaning)}</h3><p class="answer-context">${esc(c.context)}</p>${speechControl(c)}<p class="answer-note">Added to your review signs.</p>${errorBlock()}<div class="modal-actions">${btn(state.session.state==='COMPLETED'?'See my results':'Got it, next sign','answer-continue','primary',busy?'disabled':'')}${undoSnapshot?btn('Undo this swipe','undo','text-btn',busy?'disabled':''):''}</div></dialog>`;
    const dlg=overlay.querySelector('dialog');
    positionAnswer();dlg.showModal();
    dlg.addEventListener('cancel',e=>{e.preventDefault();acknowledgeAnswer();});
    if(busy)overlay.querySelectorAll('button').forEach(button=>button.disabled=true);
    syncSpeechUI();
  }
  function positionAnswer(){
    const dlg=overlay.querySelector('.answer-dialog'),app=document.querySelector('#app');
    if(!dlg||!app.getBoundingClientRect)return;
    const r=app.getBoundingClientRect();
    dlg.style.setProperty('--sheet-left',Math.max(12,r.left+14)+'px');
    dlg.style.setProperty('--sheet-bottom',Math.max(14,window.innerHeight-r.bottom+24)+'px');
    dlg.style.setProperty('--sheet-width',Math.max(240,Math.min(r.width-28,window.innerWidth-24))+'px');
  }
  function quizLearning(){
    const s=state.session,deck=Q.deck(state,cards),c=deck[0];
    if(!s){route='home';return home();}
    if(!c){if(s.cardIds.length){route='summary';return summary();}return `${appbar('Learning','close')}<div class="content"><div class="empty"><h2>No available signs in this session.</h2>${btn('Back to home','home')}</div></div>`;}
    const title=s.mode==='REVIEW'?'Review':cat(c.category).name;
    const index=state.pendingAnswer?s.cursor:s.cursor+1;
    const preview=deck.slice(1).map((next,i)=>`<div class="deck-preview" data-depth="${i+1}" aria-hidden="true"><img src="${photo(next.photo)}" alt="" draggable="false"></div>`).reverse().join('');
    const front=missingPhotos.has(c.photo)?imageView(c,'learn'):`<div class="photo-wrap" id="swipe-card" tabindex="0" role="button" aria-label="Open sign photo"><span class="drag-label" aria-hidden="true"></span><img src="${photo(c.photo)}" alt="Korean storefront sign" data-image="${c.photo}" draggable="false"><span class="scene-location">${esc(c.location||'Korean street scene')}</span><button class="expand" data-action="photo" aria-label="Expand photo">${icon('expand')}</button></div>`;
    return `${appbar(title,'close',btn(`${icon('repeat')} Undo`,'undo','icon-btn text',!undoSnapshot||busy?'disabled':''))}<div class="learn-progress"><div class="progress-text"><span>Sign ${index} of ${s.cardIds.length}</span><span>${s.cursor} completed</span></div><div class="progress-track" role="progressbar" aria-label="Session completion" aria-valuenow="${s.cursor}" aria-valuemin="0" aria-valuemax="${s.cardIds.length}"><span style="width:${s.cursor/s.cardIds.length*100}%"></span></div></div><section class="quiz-body"><div class="quiz-question"><span>What does this sign mean?</span><span>${deck.length>1?'MORE TO DISCOVER':'LAST SIGN'}</span></div><div class="card-deck">${preview}${front}</div><p class="quiz-hint">Read the sign. Recall its meaning. Trust your memory.</p>${errorBlock()}</section><footer class="learn-footer"><div class="directions"><span class="left-tone">← Reveal & learn</span><span class="right-tone">I remember →</span></div><div class="classify-actions">${btn(`${icon('repeat')} Don’t know`,'mark-review','secondary review',busy||errorMessage||missingPhotos.has(c.photo)?'disabled':'')}${btn(`${icon('check')} I know it`,'mark-known','primary',busy||errorMessage||missingPhotos.has(c.photo)?'disabled':'')}</div><div class="small quiz-footer-note">Swipe left to discover the meaning.</div></footer>`;
  }
  function home(){
    const count=reviewIds().length;
    const active=state.session?.state==='ACTIVE'?state.session:null;
    return `<header class="appbar"><span class="brand-mark">간</span><h1 class="brand-title">Korean Sign Swipe</h1>${btn(icon('settings'),'settings','icon-btn','aria-label="Settings"')}</header>
    <div class="content"><p class="eyebrow" style="margin:9px 0 5px;color:#7c8875">EVERYDAY DISCOVERIES</p><h2 class="heading">A few signs<br>at a time.</h2><p class="subtitle">A little practice. A more familiar Korea.</p>
    ${readError?`<div class="error" role="alert">We couldn’t open your progress.${btn('Try again','read-retry','text-btn')}${btn('Reset progress','reset','text-btn')}</div>`:''}
    ${active?`<section class="continue"><strong>Continue your session</strong><p class="small">${esc(active.mode==='REVIEW'?'Review':cat(active.category)?.name)} · ${active.cursor} of ${active.cardIds.length} completed</p>${btn(`Continue ${icon('arrow')}`,'continue','secondary',readError?'disabled':'')}</section>`:''}
    <section class="review-card"><p class="eyebrow">MAKE IT STICK</p><h2>${count?'Your next small step.':'Every sign is a start.'}</h2><p>Revisit signs you marked for review.</p>${btn(`${icon('repeat')} Review ${readError?'—':count} signs`,'review','primary',!count||readError?'disabled':'')}${!count?'<p class="small" style="margin:10px 0 0;color:#cddbd1">Nothing to review yet.</p>':''}</section>
    <h2 class="section-title">Choose a category <span>Up to 10 per session</span></h2>
    ${categories.map(c=>{const ready=cards.filter(x=>x.category===c.id&&(!state.records[x.id]||state.records[x.id].nextReviewAt<=Date.now())).length;return `<button class="category-row" data-action="category" data-category="${c.id}" ${readError?'disabled':''}><span class="category-icon ${c.id}">${icon(c.icon)}</span><span class="category-copy"><strong>${c.name}</strong><span>${readError?'—':ready} ready · ${cards.filter(x=>x.category===c.id).length} signs</span></span>${icon('arrow')}</button>${emptyCategory===c.id?`<div class="toast">No signs are ready in this category. You can still browse all signs.${btn('Browse this category','browse-category','text-btn',`data-category="${c.id}"`)}</div>`:''}`;}).join('')}
    <button class="link-row browse-link" data-action="browse">${icon('book')}<span><strong>Browse all signs</strong><p>Revisit any sign, anytime.</p></span>${icon('arrow')}</button>${errorBlock()}</div>${tabs('home')}`;
  }
  function onboarding(){const example=cards[0];return `<div class="intro-content"><div class="intro-kicker"><span class="brand-mark">간</span></div><p class="eyebrow" style="margin:23px 0 0;color:#7b8874">YOUR EVERYDAY KOREAN</p><h1 class="heading">A street.<br>A sign.<br>A little Korean.</h1><p class="subtitle">Look at a Korean storefront.<br>Try to remember what the sign means.</p><figure class="intro-picture"><img src="${photo(example?.photo||'shelter')}" alt="Korean storefront example"><span class="example">PRACTICE SCENE</span></figure><div class="directions"><span class="left-tone">← Don’t know? Reveal it.</span><span class="right-tone">I know it →</span></div><p class="small" style="text-align:center">Swipe left to learn the meaning, then keep exploring.</p>${errorBlock()}</div><footer class="intro-footer">${btn(`${onboardingReplay?'Done':'Let’s explore'} ${icon('arrow')}`,'onboarding-done','primary',busy?'disabled':'')}<p class="small">20 AI-created street scenes. One sign at a time.</p></footer>`;}
  function browse(){const selected=cat(browseCategory), items=cards.filter(c=>c.category===browseCategory);const sets=[];for(let i=0;i<items.length;i+=10)sets.push(items.slice(i,i+10));return `${appbar('Browse all signs')}<div class="content"><p class="subtitle">Revisit any sign, anytime.</p><div class="chips">${categories.map(c=>btn(c.name,'browse-filter',`chip ${c.id===browseCategory?'active':''}`,`data-category="${c.id}" aria-pressed="${c.id===browseCategory}"`)).join('')}</div><p class="small">Pick a set of up to 10 signs.</p>${sets.map((set,i)=>`<section class="set-card"><div class="set-top"><h2>Set ${i+1}</h2><span class="pill">${set.length} signs</span></div><p class="small">${selected.hint}</p><div class="words">${set.map(c=>`<span class="word" lang="ko">${esc(c.korean)}</span>`).join('')}</div>${btn(`Start this set ${icon('arrow')}`,'set','primary',`data-set="${i}" ${busy||readError?'disabled':''}`)}</section>`).join('')}${errorBlock()}</div>`;}
  function imageView(c,kind){
    if(missingPhotos.has(c.photo))return `<div class="photo-error">${icon('eye')}<strong>Image unavailable</strong>${btn('Try again','image-retry','secondary',`data-photo="${c.photo}"`)}${kind==='learn'?btn('Skip this sign','skip','text-btn'):''}</div>`;
    return `<div class="${kind==='learn'?'photo-wrap':'detail-photo'}" id="${kind==='learn'?'swipe-card':'detail-photo'}" tabindex="0" role="button" aria-label="Open photo: ${esc(c.korean)}"><span class="drag-label" aria-hidden="true"></span><img src="${photo(c.photo)}" alt="${esc(c.korean)} — photographed sign" data-image="${c.photo}" draggable="false"><button class="expand" data-action="photo" aria-label="Expand photo">${icon('expand')}</button></div>${kind==='learn'?creditLine(c.photo):''}`;
  }
  function summary(){const s=state.session;if(!s){route='home';return home();}const values=Object.values(s.results),known=values.filter(v=>v==='KNOWN').length,review=values.filter(v=>v==='REVIEW').length;return `${appbar('Your little wins')}<div class="content summary-content"><div class="success-illustration">${icon('check')}</div><p class="eyebrow" style="color:#7f8d73">A LITTLE MORE FAMILIAR</p><h1 class="heading">Session complete</h1><p class="subtitle">You went through ${values.length} signs.<br>One step closer to feeling at home.</p><div class="summary-stats"><div class="summary-stat"><span>Signs viewed</span><strong>${values.length}</strong></div><div class="summary-stat right-tone"><span>${icon('check')} I know this</span><strong>${known}</strong></div><div class="summary-stat left-tone"><span>${icon('repeat')} Review again</span><strong>${review}</strong></div></div>${s.excludedCards.length?`<p class="small">Unavailable signs skipped: ${s.excludedCards.length}</p>`:''}<div class="summary-actions">${review?btn(`${icon('repeat')} Review again`,'session-review'):'<p class="small">No signs marked for review in this session.</p>'}${btn('Back to home','home','secondary')}${undoSnapshot?btn('Undo last swipe','undo','text-btn'):''}</div>${errorBlock()}</div>`;}
  function records(){let items=cards.filter(c=>state.records[c.id]&&(recordFilter==='ALL'||state.records[c.id].status===recordFilter));items.sort((a,b)=>state.records[b.id].lastClassifiedAt-state.records[a.id].lastClassifiedAt||a.id.localeCompare(b.id));return `<header class="appbar"><h1>My signs</h1><span class="pill">${Object.keys(state.records).length} collected</span></header><div class="content"><h2 class="heading" style="margin-top:6px">Words you’ve met.</h2><p class="subtitle">Your own little collection of Korea.</p><div class="chips">${[['ALL','All'],['REVIEW','Review again'],['KNOWN','I know this']].map(([value,name])=>btn(name,'record-filter',`chip ${recordFilter===value?'active':''}`,`data-filter="${value}" aria-pressed="${recordFilter===value}"`)).join('')}</div>${readError?`<div class="error">We couldn’t open your progress.${btn('Try again','read-retry','text-btn')}</div>`:`<p class="small">Showing ${items.length} signs</p>${items.length?items.map(c=>`<button class="record-row" data-action="detail" data-id="${c.id}"><img src="${photo(c.photo)}" alt=""/><span class="record-info"><strong lang="ko">${esc(c.korean)}</strong><span class="small">${esc(cat(c.category).name)}</span><span class="record-state ${state.records[c.id].status==='REVIEW'?'left-tone':''}">${state.records[c.id].status==='REVIEW'?'↺ Review again':'✓ I know this'}</span></span>${icon('arrow')}</button>`).join(''):`<div class="empty"><div class="empty-icon">${icon('book')}</div><h2>${Object.keys(state.records).length?'Nothing in this filter.':'Your collection starts here.'}</h2><p>${Object.keys(state.records).length?'No signs in this filter.':'Your learned signs will appear here.'}</p>${btn(Object.keys(state.records).length?'Show all':'Start learning',Object.keys(state.records).length?'show-all':'home')}</div>`}`}</div>${tabs('records')}`;}
  const date=value=>new Intl.DateTimeFormat('en-GB',{day:'numeric',month:'short',year:'numeric',hour:'2-digit',minute:'2-digit'}).format(value);
  function detail(){
    const c=card(detailId),r=state.records[detailId];if(!c||!r){route='records';return records();}
    const credit=photos[c.photo];
    const source=credit.kind==='generated'?`<p>AI-generated fictional storefront.<br>Inspired by ${esc(c.location)}.<br>${esc(credit.modification)}<br>This is a learning scene, not a real business listing.</p>`:`<p>Photo: ${esc(credit.author)}<br>${esc(credit.license)}</p><a href="${esc(credit.source)}" target="_blank" rel="noopener">View original photograph ↗</a>`;
    return `${appbar(c.korean)}<div class="content">${imageView(c,'detail')}<span class="pill">${esc(cat(c.category).name)}</span>${speechControl(c)}<section class="detail-copy"><h2 lang="ko">${esc(c.korean)}</h2><h3>${esc(c.meaning)}</h3><p>${esc(c.context)}</p></section><dl class="data-list"><div><dt>Your choice</dt><dd>${r.status==='REVIEW'?'↺ Review again':'✓ I know this'}</dd></div><div><dt>Last marked</dt><dd>${date(r.lastClassifiedAt)}</dd></div><div><dt>Next review</dt><dd>${date(r.nextReviewAt)}${r.nextReviewAt<=Date.now()?'<br>Ready to revisit':''}</dd></div></dl><details class="source"><summary>About this scene</summary>${source}</details></div>`;
  }
  function voiceSettings(){
    if(voices.length<2)return '';
    const covered=cards.filter(c=>speechAssets[c.id]).length;
    const sample=cards.find(c=>speechAssets[c.id]);
    return `<section class="settings-block"><h2 class="section-title">Korean voice</h2><div class="chips" role="group" aria-label="Korean voice">${voices.map(v=>`<button class="chip${v===voice?' active':''}" data-action="voice" data-voice="${esc(v.id)}" aria-pressed="${v===voice}">${esc(v.voice_name)} · ${esc(v.provider)}</button>`).join('')}</div><p>Choose who reads the Korean words aloud.${covered<cards.length?` ${covered} of ${cards.length} signs have audio in this voice.`:''}</p>${sample?speechControl(sample):''}</section>`;
  }
  function settings(){return `${appbar('Settings')}<div class="content"><h2 class="heading">Make yourself<br>at home.</h2><section class="settings-block"><h2 class="section-title">Learning</h2><button class="link-row" data-action="tutorial"><span>How swiping works</span>${icon('arrow')}</button></section>${voiceSettings()}<section class="settings-block"><h2 class="section-title">Data on this device</h2><p>Your progress is stored on this device. It is not synced to an account.</p>${btn('Reset learning progress','reset','danger',!Object.keys(state.records).length&&!state.session&&!readError||busy?'disabled':'')}${!Object.keys(state.records).length&&!state.session&&!readError?'<p class="small">No learning progress to reset.</p>':''}${notice?`<div class="toast" role="status">${esc(notice)}</div>`:''}${errorBlock()}</section><div class="settings-block"><p class="small">A little every day goes a long way.</p></div></div>`;}
  function render(){
    detachSwipe();detachSwipe=()=>{};
    const focusAction=document.activeElement?.dataset?.action;
    const old=screen.querySelector('.content');
    if(old && screen.dataset.route && !resetScroll)scrolls[screen.dataset.route]=old.scrollTop;
    if(resetScroll){scrolls[route]=0;resetScroll=false;}
    screen.innerHTML=({home,onboarding,browse,learn:quizLearning,summary,records,detail,settings}[route]||home)();
    screen.dataset.screen={onboarding:'SC-01',home:'SC-02',browse:'SC-03',learn:'SC-04',summary:'SC-05',records:'SC-06',detail:'SC-07',settings:'SC-08'}[route];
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
    detachSwipe=window.SignSwipe.bind(node,{frame:document.querySelector('#app'),onCommit:mark,onTap:openPhoto,canStart:()=>!busy&&!errorMessage&&!state.pendingAnswer});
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
    perform(()=>({...L.createState(),onboarding:readError?true:state.onboarding}),()=>{readError=false;undoSnapshot=null;recordFilter='ALL';for(const key in scrolls)delete scrolls[key];closeOverlay();notice='Learning progress reset.';if(route==='learn'||route==='summary')nav('home');},'Couldn’t reset your progress.');
    closeOverlay();
  }},{text:'Cancel',style:'text-btn',action:closeOverlay}]);}
  function openPhoto(){if(busy)return;speech.stop();const c=route==='learn'?current():card(detailId);if(!c||missingPhotos.has(c.photo))return;closeOverlay();overlay.innerHTML=`<dialog class="dialog photo-dialog" data-screen="SC-09">${appbar('Photo','close')}<div class="zoom-canvas"><img src="${photo(c.photo)}" alt="${esc(c.korean)}"/></div><div class="zoom-controls">${btn(icon('minus'),'zoom-out','', 'aria-label="Zoom out"') }<span class="zoom-label">100%</span>${btn(icon('plus'),'zoom-in','', 'aria-label="Zoom in"')}${btn('Reset view','zoom-reset','reset-zoom')}</div></dialog>`;const dlg=overlay.querySelector('dialog');dlg.querySelector('[data-action="back"]').setAttribute('aria-label','Close photo');dlg.showModal();dlg.addEventListener('cancel',e=>{e.preventDefault();closeOverlay();});dlg.querySelector('[data-action="back"]').addEventListener('click',closeOverlay);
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
      back:()=>nav(({detail:'records',learn:'home',summary:'home',settings:'home',browse:'home'})[route]||'home'),
      'onboarding-done':()=>{if(readError){progressError();return;}if(onboardingReplay){onboardingReplay=false;nav('settings');}else perform(()=>({...state,onboarding:true}),()=>nav('home'),'Couldn’t save your preference.');},
      tutorial:()=>{onboardingReplay=true;nav('onboarding');},
      category:()=>requestSession({mode:'NEW',category:b.dataset.category}),
      review:()=>requestSession({mode:'REVIEW'}),
      'session-review':()=>requestSession({mode:'REVIEW',ids:Object.keys(state.session.results).filter(id=>state.session.results[id]==='REVIEW'),scope:'SESSION_REVIEW'}),
      continue:()=>{meaning=false;nav('learn');},
      'browse-category':()=>{browseCategory=b.dataset.category;nav('browse');},
      'browse-filter':()=>{browseCategory=b.dataset.category;resetScroll=true;render();},
      set:()=>{const index=Number(b.dataset.set),ids=cards.filter(c=>c.category===browseCategory).slice(index*10,index*10+10).map(c=>c.id);requestSession({mode:'BROWSE',category:browseCategory,ids,set:index});},
      meaning:()=>{meaning=!meaning;render();},photo:openPhoto,audio:()=>speech.play(b.dataset.audioId),voice:()=>chooseVoice(b.dataset.voice),
      'mark-review':()=>mark('REVIEW'),'mark-known':()=>mark('KNOWN'),undo:undoLast,
      'answer-continue':acknowledgeAnswer,
      'record-filter':()=>{recordFilter=b.dataset.filter;resetScroll=true;render();},
      'show-all':()=>{recordFilter='ALL';render();},detail:()=>{detailId=b.dataset.id;nav('detail');},
      reset:resetDialog,'read-retry':readAgain,
      retry:()=>retryAction?.(),'cancel-error':()=>{errorMessage='';retryAction=null;render();},
      'image-retry':()=>{missingPhotos.delete(b.dataset.photo);render();},
      skip:()=>{speech.stop();perform(()=>L.skip(state,current().id),()=>{undoSnapshot=null;meaning=false;if(state.session.state==='COMPLETED'&&state.session.cardIds.length)nav('summary');},'Couldn’t skip this sign.');}
    };actions[action]?.();
  }
  screen.addEventListener('click',handleAction);overlay.addEventListener('click',handleAction);
  window.addEventListener('popstate',()=>{if(busy)return;speech.stop();closeOverlay();if(route==='summary')undoSnapshot=null;route=state.pendingAnswer?'learn':location.hash.slice(1)||'home';if(route==='learn'&&!state.session)route='home';render();});
  window.addEventListener('resize',positionAnswer);
  window.addEventListener('pagehide',()=>speech.stop());
  window.addEventListener('visibilitychange',()=>{if(document.hidden)speech.stop();});
  history.replaceState(null,'','#'+route);render();if(readError)progressError();
})();
