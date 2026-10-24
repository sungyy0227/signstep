(function(root, factory) {
  const api = factory();
  if (typeof module === 'object' && module.exports) module.exports = api;
  else root.SignLearning = api;
})(typeof globalThis !== 'undefined' ? globalThis : this, function() {
  'use strict';
  const KEY = 'korean-sign-swipe-street-quiz-v2';
  const copy = value => JSON.parse(JSON.stringify(value));
  const DAILY_GOAL = 10;
  function createState() { return {version:1,onboarding:false,records:{},session:null,pendingAnswer:null,studyDays:{}}; }
  // Study days are keyed by the device's local calendar date at the moment a classification is saved.
  const pad = n => String(n).padStart(2,'0');
  function dayKey(ms) { const d=new Date(ms); return `${d.getFullYear()}-${pad(d.getMonth()+1)}-${pad(d.getDate())}`; }
  function addDays(key,n) { const [y,m,d]=key.split('-').map(Number); return dayKey(new Date(y,m-1,d+n).getTime()); }
  function weekKeys(now) {
    const d=new Date(now), monday=new Date(d.getFullYear(),d.getMonth(),d.getDate()-(d.getDay()+6)%7);
    return Array.from({length:7},(_,i)=>addDays(dayKey(monday.getTime()),i));
  }
  function streak(studyDays={},now) {
    const studied=key=>(studyDays[key]||0)>0, today=dayKey(now);
    let current=0, cursor=studied(today)?today:addDays(today,-1);
    while (studied(cursor)) { current++; cursor=addDays(cursor,-1); }
    let best=0, run=0, previous=null;
    for (const key of Object.keys(studyDays).filter(studied).sort()) {
      run=previous && addDays(previous,1)===key ? run+1 : 1; best=Math.max(best,run); previous=key;
    }
    const todayCount=studyDays[today]||0;
    return {current,best,today,todayCount,goal:DAILY_GOAL,goalMet:todayCount>=DAILY_GOAL};
  }
  function selectCards(cards, records, request, now) {
    let pool = cards.filter(c => !request.category || c.category === request.category);
    if (request.ids) pool = pool.filter(c => request.ids.includes(c.id));
    const due = c => records[c.id] && records[c.id].nextReviewAt <= now;
    if (request.mode === 'REVIEW') pool = pool.filter(c => records[c.id]?.status === 'REVIEW');
    if (request.mode === 'NEW') pool = pool.filter(c => !records[c.id] || due(c));
    const priority = c => !records[c.id] ? 1 : records[c.id].status === 'REVIEW' ? 0 : 2;
    pool.sort((a,b) => {
      if (request.mode === 'NEW' && priority(a) !== priority(b)) return priority(a)-priority(b);
      if (request.mode !== 'BROWSE') {
        const difference = (records[a.id]?.nextReviewAt || 0) - (records[b.id]?.nextReviewAt || 0);
        if (difference) return difference;
      }
      return a.id.localeCompare(b.id);
    });
    return [...new Set(pool.map(c=>c.id))].slice(0,10);
  }
  function startSession(state,cards,request,now) {
    const cardIds = selectCards(cards,state.records,request,now);
    if (!cardIds.length) throw new Error('No available signs');
    const next = copy(state);
    next.pendingAnswer=null;
    next.session = {id:String(now),mode:request.mode,category:request.category || null,
      origin:copy(request),cardIds,initialCardCount:cardIds.length,excludedCards:[],results:{},
      cursor:0,state:'ACTIVE',startedAt:now};
    return next;
  }
  function classify(state,id,status,now) {
    if (!['REVIEW','KNOWN'].includes(status)) throw new Error('Invalid classification');
    if (state.session?.state !== 'ACTIVE' || state.session.cardIds[state.session.cursor] !== id)
      throw new Error('Not the current sign');
    const next = copy(state);
    next.records[id] = {status,lastClassifiedAt:now,nextReviewAt:now+(status==='REVIEW'?86400000:604800000)};
    next.session.results[id] = status;
    next.session.cursor++;
    if (next.session.cursor === next.session.cardIds.length) next.session.state='COMPLETED';
    const day=dayKey(now);
    next.studyDays={...(state.studyDays||{}),[day]:((state.studyDays||{})[day]||0)+1};
    return {state:next,undo:copy(state)};
  }
  function undo(snapshot) {
    if (!snapshot) throw new Error('Nothing to undo');
    return copy(snapshot);
  }
  function skip(state,id) {
    if (state.session?.cardIds[state.session.cursor] !== id) throw new Error('Not the current sign');
    const next = copy(state);
    next.session.cardIds.splice(next.session.cursor,1);
    next.session.excludedCards.push({id,reason:'IMAGE_UNAVAILABLE'});
    if (next.session.cursor === next.session.cardIds.length) next.session.state='COMPLETED';
    return next;
  }
  function persist(storage,next) { storage.setItem(KEY,JSON.stringify(next)); return next; }
  function load(storage) {
    const raw=storage.getItem(KEY);
    if (!raw) return createState();
    const state=JSON.parse(raw);
    if (state.version!==1 || typeof state.onboarding!=='boolean' || !state.records || typeof state.records!=='object' || Array.isArray(state.records)) throw new Error('Invalid progress');
    // Progress saved before study days existed starts with none; a malformed value is a read error, never silently cleared.
    if (state.studyDays===undefined) state.studyDays={};
    if (!state.studyDays || typeof state.studyDays!=='object' || Array.isArray(state.studyDays) ||
        Object.entries(state.studyDays).some(([key,count])=>!/^\d{4}-\d{2}-\d{2}$/.test(key) || !Number.isInteger(count) || count<1)) throw new Error('Invalid study days');
    for (const record of Object.values(state.records)) {
      if (!['REVIEW','KNOWN'].includes(record?.status) || !Number.isFinite(record.lastClassifiedAt) || !Number.isFinite(record.nextReviewAt)) throw new Error('Invalid record');
    }
    if (state.session) {
      const s=state.session;
      const object=value=>value && typeof value==='object' && !Array.isArray(value);
      if (!['NEW','REVIEW','BROWSE'].includes(s.mode) || !object(s.origin) || s.origin.mode!==s.mode ||
          !Array.isArray(s.cardIds) || s.cardIds.some(id=>typeof id!=='string') || new Set(s.cardIds).size!==s.cardIds.length ||
          !object(s.results) || !Array.isArray(s.excludedCards) ||
          s.excludedCards.some(entry=>!entry || typeof entry.id!=='string' || !['IMAGE_UNAVAILABLE','CONTENT_REMOVED'].includes(entry.reason)) ||
          !Number.isFinite(s.startedAt) || !Number.isInteger(s.initialCardCount) || s.initialCardCount!==s.cardIds.length+s.excludedCards.length ||
          !Number.isInteger(s.cursor) || s.cursor<0 || s.cursor>s.cardIds.length ||
          !['ACTIVE','COMPLETED','ABANDONED'].includes(s.state) ||
          (s.state==='ACTIVE' && s.cursor>=s.cardIds.length) || (s.state==='COMPLETED' && s.cursor!==s.cardIds.length) ||
          Object.keys(s.results).length!==s.cursor || s.cardIds.slice(0,s.cursor).some(id=>!['REVIEW','KNOWN'].includes(s.results[id])) ||
          Object.keys(s.results).some(id=>!s.cardIds.slice(0,s.cursor).includes(id))) throw new Error('Invalid session');
    }
    if(state.pendingAnswer!=null && (typeof state.pendingAnswer!=='string' || !state.session ||
        state.session.cardIds[state.session.cursor-1]!==state.pendingAnswer || state.session.results[state.pendingAnswer]!=='REVIEW'))
      throw new Error('Invalid pending answer');
    return state;
  }
  return {KEY,DAILY_GOAL,copy,createState,selectCards,startSession,classify,undo,skip,persist,load,dayKey,addDays,weekKeys,streak};
});
