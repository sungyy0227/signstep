(() => {
  'use strict';
  const L=window.SignLearning, Q=window.SignQuiz, {cards,categories}=window.SignContent, photos=window.SignPhotos;
  const screen=document.querySelector('#screen'), overlay=document.querySelector('#overlay');
  const paths={arrow:'M5 12h14m-5-5 5 5-5 5',back:'m14 6-6 6 6 6',close:'m6 6 12 12M18 6 6 18',check:'m5 12 4 4L19 6',repeat:'M4 10a8 8 0 1 1 1 8M4 4v6h6',book:'M4 4h6l2 2 2-2h6v15h-6l-2 2-2-2H4zM12 6v15',home:'m3 10 9-7 9 7v10h-6v-7H9v7H3z',settings:'M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8M12 2v3m0 14v3M2 12h3m14 0h3M5 5l2 2m10 10 2 2M5 19l2-2M17 7l2-2',train:'M6 4h12v13H6zM8 2h8M6 9h12M9 4v5M8 14h.1M16 14h.1M8 17l-3 4m11-4 3 4M8 20h8',cup:'M4 8h12v9a3 3 0 0 1-3 3H7a3 3 0 0 1-3-3zM16 9h2a3 3 0 0 1 0 6h-2M7 2v3m5-3v3',shop:'M3 9h18l-2-6H5zM5 9v12h14V9M10 21v-7h4v7',expand:'M8 3H3v5m13-5h5v5M3 16v5h5m13-5v5h-5',eye:'M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12zM12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6',plus:'M12 5v14M5 12h14',minus:'M5 12h14',leaf:'M20 3C6 2 2 9 6 16s14 1 14-13zM5 21 17 7',spark:'m12 2 3 7 7 3-7 3-3 7-3-7-7-3 7-3z',play:'M8 5v14l11-7z'};
  const icon=(name)=>`<svg class="icon" viewBox="0 0 24 24" aria-hidden="true"><path d="${paths[name]||paths.arrow}"/></svg>`;
  const esc=v=>String(v??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
  const cat=id=>categories.find(c=>c.id===id), card=id=>cards.find(c=>c.id===id);
  const photo=key=>photos[key].data;
  const creditLine=key=>`<p class="photo-credit">${esc(photos[key].license)} · ${esc(photos[key].author)}</p>`;
  const btn=(text,action,style='primary',attrs='')=>`<button class="${style}" data-action="${action}" ${attrs}>${text}</button>`;
  // Round actions carry the swipe colours: review = left/orange, known = right/green, ink = neutral.
  const roundBtn=({glyph,label,action,tone,attrs='',aria=label})=>`<div class="round-action ${tone}">${btn(glyph,action,'round-btn',`aria-label="${esc(aria)}" ${attrs}`)}<span aria-hidden="true">${esc(label)}</span></div>`;
  const statusOf=id=>state.records[id]?.status;
  const bar=(known,review,total,label)=>`<div class="bar" role="img" aria-label="${esc(label)}"><span class="known" style="width:${total?known/total*100:0}%"></span><span class="review" style="width:${total?review/total*100:0}%"></span></div>`;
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
  let browseCategory=categories[0]?.id||'food', homeIndex=0, recordFilter='ALL', detailId=null, onboardingReplay=false;
  let busy=false, errorMessage='', retryAction=null, notice='', emptyCategory=null, resetScroll=false, knownCheck=null;
  const scrolls={}, missingPhotos=new Set();
  let detachSwipe=()=>{};
  const current=()=>card(state.session?.cardIds[state.session.cursor]);
  const reviewIds=()=>cards.filter(c=>state.records[c.id]?.status==='REVIEW').map(c=>c.id);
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
  function tabs(active) {return `<nav class="nav" aria-label="Main navigation">${btn('Learn','home',active==='home'?'active':'',active==='home'?'aria-current="page"':'')}${btn('My signs','records',active==='records'?'active':'',active==='records'?'aria-current="page"':'')}</nav>`;}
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
    overlay.innerHTML=`<dialog class="dialog answer-dialog" aria-labelledby="answer-title">${missingPhotos.has(c.photo)?'':`<img class="answer-photo" src="${photo(c.photo)}" alt="">`}<div class="answer-body"><p class="answer-kicker">Here’s what it means</p><h2 id="answer-title" lang="ko">${esc(c.korean)}</h2><h3>${esc(c.meaning)}</h3><p class="answer-context">${esc(c.context)}</p>${speechControl(c)}<p class="answer-note">Added to your review signs.</p>${errorBlock()}<div class="answer-actions">${roundBtn({glyph:icon('arrow'),label:next,action:'answer-continue',tone:'ink',attrs:busy?'disabled':''})}${undoSnapshot?btn('Undo this swipe','undo','text-btn',busy?'disabled':''):''}</div></div></dialog>`;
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
    const locked=busy||errorMessage||missingPhotos.has(c.photo)?'disabled':'';
    const checked=knownCheck&&card(knownCheck.id);
    const check=checked?`<div class="check-toast" role="status"><span><strong lang="ko">${esc(checked.korean)}</strong> ${esc(checked.meaning)}</span>${btn('I didn’t know','not-known','text-btn')}</div>`:'';
    return `${appbar(title,'close',`<span class="count" aria-label="Sign ${index} of ${s.cardIds.length}">${index} / ${s.cardIds.length}</span>${btn('Undo','undo','icon-btn text',!undoSnapshot||busy?'disabled':'')}`)}<div class="session-track" role="progressbar" aria-label="Session completion" aria-valuenow="${s.cursor}" aria-valuemin="0" aria-valuemax="${s.cardIds.length}"><span style="width:${s.cursor/s.cardIds.length*100}%"></span></div><section class="quiz-body"><p class="question">What does this sign mean?</p><div class="card-deck">${preview}${front}</div>${check}${errorBlock()}</section><footer class="learn-footer"><div class="classify-actions">${roundBtn({glyph:icon('back'),label:'Don’t know',aria:'Don’t know — show the meaning',action:'mark-review',tone:'review',attrs:locked})}${roundBtn({glyph:icon('check'),label:'I know it',action:'mark-known',tone:'known',attrs:locked})}</div><p class="quiz-hint">Not sure? Swipe right and hold to check the meaning.</p></footer>`;
  }
  function home(){
    const known=cards.filter(c=>statusOf(c.id)==='KNOWN').length,review=reviewIds().length,fresh=cards.length-known-review;
    const active=state.session?.state==='ACTIVE'?state.session:null;
    const selected=categories[homeIndex]||categories[0];
    const slides=categories.map((c,i)=>{
      const items=cards.filter(x=>x.category===c.id),learned=items.filter(x=>statusOf(x.id)==='KNOWN').length;
      const ready=items.filter(x=>!state.records[x.id]||state.records[x.id].nextReviewAt<=Date.now()).length;
      const cover=photos[c.photo]?`<img src="${photo(c.photo)}" alt="" draggable="false">`:'';
      return `<article class="carousel-card" aria-label="${esc(c.name)}"><div>${cover}<div class="carousel-meta"><div class="carousel-title"><strong>${esc(c.name)}</strong><span>${i+1} of ${categories.length}</span></div><div class="meter"><span style="width:${learned/items.length*100}%"></span></div><span class="small">${readError?'—':learned} of ${items.length} learned · ${readError?'—':ready} ready</span></div></div></article>`;
    }).join('');
    return `<header class="appbar"><h1>Korean Sign Swipe</h1>${btn(icon('settings'),'settings','icon-btn','aria-label="Settings"')}</header>
    <div class="content home">
    ${readError?`<div class="error" role="alert">We couldn’t open your progress.${btn('Try again','read-retry','text-btn')}${btn('Reset progress','reset','text-btn')}</div>`:`<div class="home-progress">${bar(known,review,cards.length,`${known} known, ${review} to review, ${fresh} new`)}<p>${known} learned · ${review} to review · ${fresh} new</p></div>`}
    ${active?`<section class="continue"><span><strong>Continue your session</strong><span class="small">${esc(active.mode==='REVIEW'?'Review':cat(active.category)?.name)} · ${active.cursor} of ${active.cardIds.length} completed</span></span>${btn(`Continue ${icon('arrow')}`,'continue','chip active',readError?'disabled':'')}</section>`:''}
    <p class="question">Pick a place to explore</p>
    <div class="carousel" aria-label="Categories, up to 10 signs per session">${slides}</div>
    <div class="dots">${categories.map((c,i)=>btn('<span></span>','home-slide','',`data-index="${i}" aria-label="Show ${esc(c.name)}" aria-current="${i===homeIndex}"`)).join('')}</div>
    ${emptyCategory?`<div class="toast">No signs are ready in ${esc(cat(emptyCategory)?.name)}. You can still browse all signs. ${btn('Browse this category','browse-category','text-btn',`data-category="${emptyCategory}"`)}</div>`:''}
    <div class="classify-actions">${roundBtn({glyph:`<span class="round-count">${readError?'—':review}</span>`,label:'Review',aria:`Review ${review} signs`,action:'review',tone:'review',attrs:!review||readError?'disabled':''})}${selected?roundBtn({glyph:icon('play'),label:'Start',aria:`Start ${selected.name}`,action:'category',tone:'known',attrs:`data-category="${selected.id}" ${readError?'disabled':''}`}):''}</div>
    ${btn('Browse all signs','browse','text-btn browse-link')}${errorBlock()}</div>${tabs('home')}`;
  }
  function syncCarousel(){
    const track=screen.querySelector('.carousel');if(!track)return;
    track.scrollLeft=homeIndex*track.clientWidth;
    track.addEventListener('scroll',()=>{
      const i=Math.round(track.scrollLeft/Math.max(1,track.clientWidth)),c=categories[i];
      if(!c||i===homeIndex)return;
      homeIndex=i;emptyCategory=null;
      const start=screen.querySelector('[data-action="category"]');
      if(start){start.dataset.category=c.id;start.setAttribute('aria-label','Start '+c.name);}
      screen.querySelectorAll('[data-action="home-slide"]').forEach(dot=>dot.setAttribute('aria-current',String(Number(dot.dataset.index)===i)));
      screen.querySelector('.toast')?.remove();
    },{passive:true});
  }
  function onboarding(){const example=cards[0];return `<div class="intro"><div class="intro-head"><p class="small">Korean Sign Swipe</p><h1>Read the sign.<br>Swipe your answer.</h1><p>20 AI-created Korean street scenes</p></div><div class="intro-card"><figure><img src="${photo(example?.photo||'shelter')}" alt="Example street scene with a Korean sign"><figcaption>Example</figcaption></figure></div><div class="intro-guide"><div class="guide review"><span class="guide-icon">${icon('back')}</span><strong>Don’t know</strong><span>Swipe left to see the meaning</span></div><div class="guide known"><span class="guide-icon">${icon('check')}</span><strong>I know it</strong><span>Swipe right. Hold to check the meaning</span></div></div>${errorBlock()}</div><footer class="intro-footer">${btn(onboardingReplay?'Done':'Start','onboarding-done','primary',busy?'disabled':'')}</footer>`;}
  function browse(){
    const items=cards.filter(c=>c.category===browseCategory),sets=[];for(let i=0;i<items.length;i+=10)sets.push(items.slice(i,i+10));
    const kind=id=>statusOf(id)==='KNOWN'?['known','Known']:statusOf(id)==='REVIEW'?['review','Review again']:['new','New'];
    const legend=`<div class="legend" aria-hidden="true"><span><span class="dot known"></span>Known</span><span><span class="dot review"></span>Review</span><span><span class="dot new"></span>New</span></div>`;
    return `${appbar('All signs')}<div class="content"><div class="chips center" role="group" aria-label="Category">${categories.map(c=>btn(esc(c.name),'browse-filter',`chip ${c.id===browseCategory?'active':''}`,`data-category="${c.id}" aria-pressed="${c.id===browseCategory}"`)).join('')}</div>${sets.map((set,i)=>`<p class="question">Set ${i+1} · ${set.length} signs</p><section class="card set-card"><div class="word-grid">${set.map(c=>{const [k,name]=kind(c.id);return `<span class="word-cell"><span lang="ko">${esc(c.korean)}</span><span class="dot ${k}" aria-hidden="true"></span><span class="sr-only">${name}</span></span>`;}).join('')}</div>${legend}</section><div class="classify-actions">${roundBtn({glyph:icon('play'),label:'Start this set',action:'set',tone:'known',attrs:`data-set="${i}" ${busy||readError?'disabled':''}`})}</div>`).join('')}${errorBlock()}</div>`;
  }
  function imageView(c,kind){
    if(missingPhotos.has(c.photo))return `<div class="photo-error">${icon('eye')}<strong>Image unavailable</strong>${btn('Try again','image-retry','secondary',`data-photo="${c.photo}"`)}${kind==='learn'?btn('Skip this sign','skip','text-btn'):''}</div>`;
    return `<div class="${kind==='learn'?'photo-wrap':'detail-photo'}" id="${kind==='learn'?'swipe-card':'detail-photo'}" tabindex="0" role="button" aria-label="Open photo: ${esc(c.korean)}"><span class="drag-label" aria-hidden="true"></span><img src="${photo(c.photo)}" alt="${esc(c.korean)} — photographed sign" data-image="${c.photo}" draggable="false"><button class="expand" data-action="photo" aria-label="Expand photo">${icon('expand')}</button></div>${kind==='learn'?creditLine(c.photo):''}`;
  }
  function summary(){
    const s=state.session;if(!s){route='home';return home();}
    const values=Object.values(s.results),known=values.filter(v=>v==='KNOWN').length,review=values.filter(v=>v==='REVIEW').length;
    const toReview=Object.keys(s.results).filter(id=>s.results[id]==='REVIEW').map(card).filter(Boolean);
    return `${appbar(s.mode==='REVIEW'?'Review':cat(s.category)?.name||'Session','close')}<div class="content summary"><h1>Session complete</h1><p class="small">${values.length} signs</p><div class="rings"><div class="ring known"><strong>${known}</strong><span>I know it</span></div><div class="ring review"><strong>${review}</strong><span>Review again</span></div></div>${s.excludedCards.length?`<p class="small">Unavailable signs skipped: ${s.excludedCards.length}</p>`:''}${toReview.length?`<section class="card word-list" aria-label="Signs to review">${toReview.map(c=>`<div><strong lang="ko">${esc(c.korean)}</strong><span>${esc(c.meaning)}</span></div>`).join('')}</section>`:'<p class="small">No signs marked for review in this session.</p>'}<div class="classify-actions">${review?roundBtn({glyph:icon('repeat'),label:'Review again',aria:`Review these ${review} signs again`,action:'session-review',tone:'review'}):''}${roundBtn({glyph:icon('home'),label:'Home',aria:'Back to home',action:'home',tone:'ink'})}</div>${undoSnapshot?btn('Undo last swipe','undo','text-btn'):''}${errorBlock()}</div>`;
  }
  function records(){
    const met=Object.keys(state.records),toReview=met.filter(id=>state.records[id].status==='REVIEW').length,known=met.length-toReview;
    const items=cards.filter(c=>state.records[c.id]&&(recordFilter==='ALL'||state.records[c.id].status===recordFilter));
    items.sort((a,b)=>state.records[b.id].lastClassifiedAt-state.records[a.id].lastClassifiedAt||a.id.localeCompare(b.id));
    const row=c=>{const r=state.records[c.id],review=r.status==='REVIEW';return `<button class="record-row" data-action="detail" data-id="${c.id}"><img src="${photo(c.photo)}" alt=""/><span class="record-info"><strong lang="ko">${esc(c.korean)}</strong><span class="small">${esc(cat(c.category).name)} · ${dueText(r)}</span></span><span class="mark ${review?'review':'known'}">${review?'Review':'Known'}</span></button>`;};
    const filters=[['ALL','All',met.length],['REVIEW','Review',toReview],['KNOWN','Known',known]].map(([value,name,n])=>btn(`${name} ${n}`,'record-filter',`chip ${value.toLowerCase()} ${recordFilter===value?'active':''}`,`data-filter="${value}" aria-pressed="${recordFilter===value}"`)).join('');
    const empty=`<div class="empty"><div class="empty-icon">${icon('book')}</div><h2>${met.length?'Nothing in this filter.':'Your collection starts here.'}</h2><p>${met.length?'No signs in this filter.':'Signs you swipe will appear here.'}</p>${btn(met.length?'Show all':'Start learning',met.length?'show-all':'home')}</div>`;
    return `<header class="appbar"><h1>My signs</h1><span class="count">${met.length} met</span></header><div class="content">${met.length?bar(known,toReview,met.length,`${known} known, ${toReview} to review`):''}<div class="chips center" role="group" aria-label="Filter">${filters}</div>${readError?`<div class="error">We couldn’t open your progress.${btn('Try again','read-retry','text-btn')}</div>`:items.length?`<section class="card record-list">${items.map(row).join('')}</section>`:empty}</div>${tabs('records')}`;
  }
  const date=value=>new Intl.DateTimeFormat('en-GB',{day:'numeric',month:'short',year:'numeric',hour:'2-digit',minute:'2-digit'}).format(value);
  function detail(){
    const c=card(detailId),r=state.records[detailId];if(!c||!r){route='records';return records();}
    const credit=photos[c.photo];
    const source=credit.kind==='generated'?`<p>AI-generated fictional storefront.<br>Inspired by ${esc(c.location)}.<br>${esc(credit.modification)}<br>This is a learning scene, not a real business listing.</p>`:`<p>Photo: ${esc(credit.author)}<br>${esc(credit.license)}</p><a href="${esc(credit.source)}" target="_blank" rel="noopener">View original photograph ↗</a>`;
    const review=r.status==='REVIEW',due=r.nextReviewAt<=Date.now();
    return `${appbar(cat(c.category).name,'home',`<span class="mark ${review?'review':'known'}">${review?'Review':'Known'}</span>`)}<div class="content"><article class="card detail-card">${imageView(c,'detail')}<div class="detail-body"><h2 lang="ko">${esc(c.korean)}</h2><h3>${esc(c.meaning)}</h3><p>${esc(c.context)}</p><p class="small">${esc(c.location)}</p>${speechControl(c)}</div></article><dl class="detail-stats"><div><dt>Last marked</dt><dd>${date(r.lastClassifiedAt)}</dd></div><div><dt>Next review</dt><dd class="${due?'due':''}">${date(r.nextReviewAt)}${due?'<br>Ready to revisit':''}</dd></div></dl><details class="source"><summary>About this scene</summary>${source}</details></div>`;
  }
  function voiceSettings(){
    if(voices.length<2)return '';
    const covered=cards.filter(c=>speechAssets[c.id]).length;
    const sample=cards.find(c=>speechAssets[c.id]);
    return `<section class="settings-section"><h2>Korean voice</h2><div class="chips" role="group" aria-label="Korean voice">${voices.map(v=>`<button class="chip${v===voice?' active':''}" data-action="voice" data-voice="${esc(v.id)}" aria-pressed="${v===voice}">${esc(v.voice_name)} · ${esc(v.provider)}</button>`).join('')}</div><p class="small">Choose who reads the Korean words aloud.${covered<cards.length?` ${covered} of ${cards.length} signs have audio in this voice.`:''}</p>${sample?speechControl(sample):''}</section>`;
  }
  function settings(){
    const nothing=!Object.keys(state.records).length&&!state.session&&!readError;
    return `${appbar('Settings')}<div class="content">${voiceSettings()}<section class="card settings-card"><button class="link-row" data-action="tutorial"><span>How swiping works</span>${icon('arrow')}</button>${btn('Reset learning progress','reset','link-row danger-row',nothing||busy?'disabled':'')}</section>${nothing?'<p class="small center">No learning progress to reset.</p>':''}<p class="small center">Your progress is stored only on this device. It is not synced to an account.</p>${notice?`<div class="toast" role="status">${esc(notice)}</div>`:''}${errorBlock()}</div>`;
  }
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
    syncCarousel();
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
    perform(()=>({...L.createState(),onboarding:readError?true:state.onboarding}),()=>{readError=false;undoSnapshot=null;recordFilter='ALL';for(const key in scrolls)delete scrolls[key];closeOverlay();notice='Learning progress reset.';if(route==='learn'||route==='summary')nav('home');},'Couldn’t reset your progress.');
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
      back:()=>nav(({detail:'records',learn:'home',summary:'home',settings:'home',browse:'home'})[route]||'home'),
      'onboarding-done':()=>{if(readError){progressError();return;}if(onboardingReplay){onboardingReplay=false;nav('settings');}else perform(()=>({...state,onboarding:true}),()=>nav('home'),'Couldn’t save your preference.');},
      tutorial:()=>{onboardingReplay=true;nav('onboarding');},
      category:()=>requestSession({mode:'NEW',category:b.dataset.category}),
      review:()=>requestSession({mode:'REVIEW'}),
      'session-review':()=>requestSession({mode:'REVIEW',ids:Object.keys(state.session.results).filter(id=>state.session.results[id]==='REVIEW'),scope:'SESSION_REVIEW'}),
      continue:()=>{meaning=false;nav('learn');},
      'browse-category':()=>{browseCategory=b.dataset.category;nav('browse');},
      'home-slide':()=>{homeIndex=Number(b.dataset.index);emptyCategory=null;render();},
      'browse-filter':()=>{browseCategory=b.dataset.category;resetScroll=true;render();},
      set:()=>{const index=Number(b.dataset.set),ids=cards.filter(c=>c.category===browseCategory).slice(index*10,index*10+10).map(c=>c.id);requestSession({mode:'BROWSE',category:browseCategory,ids,set:index});},
      meaning:()=>{meaning=!meaning;render();},photo:openPhoto,audio:()=>speech.play(b.dataset.audioId),voice:()=>chooseVoice(b.dataset.voice),
      'mark-review':()=>mark('REVIEW'),'mark-known':()=>mark('KNOWN',true),'not-known':changeToReview,undo:()=>{clearKnownCheck();undoLast();},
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
