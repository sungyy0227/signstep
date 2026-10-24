(function(root, factory) {
  const api = factory();
  if (typeof module === 'object' && module.exports) module.exports = api;
  else root.SignLearning = api;
})(typeof globalThis !== 'undefined' ? globalThis : this, function() {
  'use strict';
  const KEY = 'korean-sign-swipe-street-quiz-v2';
  const copy = value => JSON.parse(JSON.stringify(value));
  const DAILY_GOAL = 10;
  const DAY = 86400000;
  // One place for the spaced-repetition policy (SRS 5.5): level n waits intervalsDays[n] days.
  const MEMORY = Object.freeze({
    maxLevel:5,
    intervalsDays:Object.freeze([0,1,3,7,14,30]),
    startOnCorrect:Object.freeze({SWIPE:3,QUIZ:2}),
    startOnWrong:1
  });
  const METHODS = ['SWIPE','QUIZ'];
  function createState() { return {version:2,onboarding:false,records:{},session:null,pendingAnswer:null,studyDays:{},history:[]}; }
  // Review (learning) and Known are views of the level, never stored separately.
  const isReview = record => !!record && record.level <= 2;
  const isKnown = record => !!record && record.level >= 3;
  const isDue = (record,now) => !!record && record.nextReviewAt <= now;
  const statusOf = record => !record ? null : isReview(record) ? 'REVIEW' : 'KNOWN';
  const intervalFor = level => MEMORY.intervalsDays[level]*DAY;
  function applyAnswer(record,correct,method,now) {
    if (!METHODS.includes(method)) throw new Error('Invalid study method');
    let level, nextReviewAt;
    if (!correct) { level=MEMORY.startOnWrong; nextReviewAt=now+intervalFor(level); }
    else if (!record) { level=MEMORY.startOnCorrect[method]; nextReviewAt=now+intervalFor(level); }
    else if (isDue(record,now)) { level=Math.min(MEMORY.maxLevel,record.level+1); nextReviewAt=now+intervalFor(level); }
    else { level=record.level; nextReviewAt=record.nextReviewAt; } // early correct answers never inflate the level
    const updated={level,nextReviewAt,lastStudiedAt:now,
      correctCount:(record?.correctCount||0)+(correct?1:0),wrongCount:(record?.wrongCount||0)+(correct?0:1),
      everMissed:!!record?.everMissed||!correct};
    return {record:updated,entry:{method,correct,at:now,fromLevel:record?record.level:0,toLevel:level,previousNextReviewAt:record?record.nextReviewAt:null,nextReviewAt}};
  }
  // Records the answer, its history entry and today's study count in one change on an already-copied state.
  function recordStudy(next,id,correct,method,now) {
    const {record,entry}=applyAnswer(next.records[id],correct,method,now);
    next.records[id]=record;
    next.history=[...(next.history||[]),{cardId:id,...entry}];
    const day=dayKey(now);
    next.studyDays={...(next.studyDays||{}),[day]:((next.studyDays||{})[day]||0)+1};
    return next;
  }
  function study(state,id,correct,method,now) { return recordStudy(copy(state),id,correct,method,now); }
  // Version 1 kept only the last swipe choice. REVIEW means the learner missed it at least once; counts and history are unknown and stay empty.
  function migrateV1(state) {
    const records={};
    for (const [id,old] of Object.entries(state.records||{})) {
      records[id]={level:old.status==='REVIEW'?1:3,nextReviewAt:old.nextReviewAt,lastStudiedAt:old.lastClassifiedAt,
        correctCount:0,wrongCount:0,everMissed:old.status==='REVIEW'};
    }
    return {...state,version:2,records,history:[]};
  }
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
    if (request.mode === 'REVIEW') pool = pool.filter(c => isReview(records[c.id]));
    if (request.mode === 'NEW') pool = pool.filter(c => !records[c.id] || isDue(records[c.id],now));
    // New sessions show due words first (lowest level first), then unseen words.
    const priority = c => records[c.id] ? 0 : 1;
    pool.sort((a,b) => {
      if (request.mode === 'NEW' && priority(a) !== priority(b)) return priority(a)-priority(b);
      if (request.mode === 'NEW' && records[a.id] && records[a.id].level !== records[b.id].level) return records[a.id].level-records[b.id].level;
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
    const next = recordStudy(copy(state),id,status==='KNOWN','SWIPE',now);
    next.session.results[id] = status;
    next.session.cursor++;
    if (next.session.cursor === next.session.cardIds.length) next.session.state='COMPLETED';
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
    let state=JSON.parse(raw);
    if (!state || ![1,2].includes(state.version) || typeof state.onboarding!=='boolean' || !state.records || typeof state.records!=='object' || Array.isArray(state.records)) throw new Error('Invalid progress');
    if (state.version===1) {
      for (const record of Object.values(state.records)) {
        if (!['REVIEW','KNOWN'].includes(record?.status) || !Number.isFinite(record.lastClassifiedAt) || !Number.isFinite(record.nextReviewAt)) throw new Error('Invalid record');
      }
      state=migrateV1(state);
    }
    // Progress saved before study days existed starts with none; a malformed value is a read error, never silently cleared.
    if (state.studyDays===undefined) state.studyDays={};
    if (!state.studyDays || typeof state.studyDays!=='object' || Array.isArray(state.studyDays) ||
        Object.entries(state.studyDays).some(([key,count])=>!/^\d{4}-\d{2}-\d{2}$/.test(key) || !Number.isInteger(count) || count<1)) throw new Error('Invalid study days');
    const count=value=>Number.isInteger(value) && value>=0;
    for (const record of Object.values(state.records)) {
      if (!record || !Number.isInteger(record.level) || record.level<1 || record.level>MEMORY.maxLevel || !Number.isFinite(record.nextReviewAt) ||
          !Number.isFinite(record.lastStudiedAt) || !count(record.correctCount) || !count(record.wrongCount) || typeof record.everMissed!=='boolean') throw new Error('Invalid record');
    }
    if (!Array.isArray(state.history) || state.history.some(e=>!e || typeof e.cardId!=='string' || !Number.isFinite(e.at) || !METHODS.includes(e.method) ||
        typeof e.correct!=='boolean' || !Number.isInteger(e.fromLevel) || e.fromLevel<0 || e.fromLevel>MEMORY.maxLevel ||
        !Number.isInteger(e.toLevel) || e.toLevel<1 || e.toLevel>MEMORY.maxLevel || !Number.isFinite(e.nextReviewAt) ||
        !(e.previousNextReviewAt===null || Number.isFinite(e.previousNextReviewAt)))) throw new Error('Invalid history');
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
  return {KEY,DAILY_GOAL,MEMORY,copy,createState,selectCards,startSession,classify,undo,skip,persist,load,dayKey,addDays,weekKeys,streak,
    isReview,isKnown,isDue,statusOf,applyAnswer,study,migrateV1};
});
