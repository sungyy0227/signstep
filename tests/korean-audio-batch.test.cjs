const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs'),os=require('node:os'),path=require('node:path');
const {pcmToWav,fingerprint}=require('../scripts/audio_assets.cjs');
const batch=fs.existsSync(path.join(__dirname,'../scripts/korean_audio_batch.cjs'))?require('../scripts/korean_audio_batch.cjs'):{};
const config=require('../korean-tts.config.json');
const cards=[{id:'g03',korean:'떡볶이'},{id:'g21',korean:'고깃집'},{id:'g37',korean:'버스정류장'}];
function pcm(seconds,amplitude=0){const b=Buffer.alloc(Math.round(seconds*24000)*2);for(let i=0;i<b.length/2;i++)b.writeInt16LE(i%2?amplitude:-amplitude,i*2);return b;}
function speech(){return Buffer.concat([pcm(.22,8000),pcm(.15),pcm(.23,9000)]);}
function sample(){return pcmToWav(Buffer.concat([pcm(.2),speech(),pcm(.8),speech(),pcm(.8),speech(),pcm(.2)]));}

test('batch 요청에는 실제 여러단어와 같은C모델·화자·스타일만기록한다',()=>{
 assert.equal(typeof batch.makeBatchRequest,'function');
 const request=batch.makeBatchRequest(cards);
 assert.equal(request.model,config.model);
 assert.equal(request.generation_config.speech_config[0].voice,config.voice_name);
 assert.equal(request.input[0].content[0].text,'떡볶이. 고깃집. 버스정류장.');
 assert.equal(request.input[0].content[0].annotations[0].style,config.style);
 assert.equal(request.generation_config.max_output_tokens,config.max_output_tokens*3);
});

test('음절사이150ms폐쇄구간은보존하고800ms무음중앙만분리한다',()=>{
 assert.equal(typeof batch.splitWav,'function');
 const source=sample(),result=batch.splitWav(source,3);
 assert.equal(result.slices.length,3);
 assert.equal(result.boundaries.length,2);
 assert.deepEqual(Buffer.concat(result.slices.map(s=>batch.parseWav(s.wav).pcm)),batch.parseWav(source).pcm);
 for(const boundary of result.boundaries){assert.ok(boundary.silenceFrames>=.75*24000);assert.ok(boundary.guardPeak<.02);}
 assert.ok(result.slices.every(s=>s.endFrame>s.startFrame&&s.activeSeconds>.3));
});

test('단어수와명확한무음경계수가다르면임의로나누지않는다',()=>{
 assert.equal(typeof batch.splitWav,'function');
 assert.throws(()=>batch.splitWav(sample(),4),/ambiguous/i);
 assert.throws(()=>batch.splitWav(sample(),2),/ambiguous/i);
 const uninterrupted=pcmToWav(pcm(2,8000));
 assert.throws(()=>batch.splitWav(uninterrupted,3),/ambiguous/i);
});

test('batch캐시는실제요청·원본해시·프레임slice·전사증거를모두검사한다',()=>{
 assert.equal(typeof batch.makeSliceEntry,'function');
 const folder=fs.mkdtempSync(path.join(os.tmpdir(),'korean-batch-test-'));
 try{
  const source=sample(),request=batch.makeBatchRequest(cards),result=batch.splitWav(source,3);
  const sourceFile='batches/'+fingerprint(source)+'.wav';fs.mkdirSync(path.join(folder,'batches'));fs.writeFileSync(path.join(folder,sourceFile),source);
  const entry=batch.makeSliceEntry({card:cards[0],cards,index:0,request,sourceFile,source,result,generatedAt:'2026-10-28T00:00:00Z',usage:null});
  entry.transcription={model:'gpt-4o-transcribe',text:cards[0].korean,targetTextProvided:false,exact:true};
  fs.writeFileSync(path.join(folder,entry.file),result.slices[0].wav);
  assert.equal(entry.fingerprint,fingerprint(request));
  assert.equal(batch.koreanAssetValid(entry,cards[0],folder),true);
  assert.equal(batch.koreanAssetValid({...entry,transcription:{...entry.transcription,text:'국수'}},cards[0],folder),false);
  const altered=structuredClone(entry);altered.generation.startFrame++;
  assert.equal(batch.koreanAssetValid(altered,cards[0],folder),false);
  source[100]^=1;fs.writeFileSync(path.join(folder,sourceFile),source);
  assert.equal(batch.koreanAssetValid(entry,cards[0],folder),false);
 }finally{fs.rmSync(folder,{recursive:true});}
});

test('C8캐시는재사용하고거절된22개만5개batch다섯번으로계획한다',()=>{
 assert.equal(typeof batch.makeGenerationPlan,'function');
 const folder=fs.mkdtempSync(path.join(os.tmpdir(),'korean-plan-test-'));
 try{
  const words=Array.from({length:30},(_,i)=>({id:'w'+i,korean:'단어'+i})),manifest={cards:{}};
  for(const [index,card] of words.entries()){
   const bytes=sample(),file=card.id+'.wav';fs.writeFileSync(path.join(folder,file),bytes);
   manifest.cards[card.id]={file,text:card.korean,model:config.model,voice_name:index<8?config.voice_name:'marin',fingerprint:fingerprint(require('../scripts/audio_assets.cjs').makeKoreanSpeechRequest(card)),sha256:fingerprint(bytes)};
  }
  const plan=batch.makeGenerationPlan(words,manifest,folder,5);
  assert.equal(plan.cached.length,8);assert.equal(plan.pending.length,22);
  assert.deepEqual(plan.groups.map(group=>group.length),[5,5,5,5,2]);
  assert.ok(plan.groups.every(group=>group.every(card=>!plan.cached.some(cached=>cached.id===card.id))));
 }finally{fs.rmSync(folder,{recursive:true});}
});

test('22개batch실행은5호출로완료하고실제slice출처와전사를저장한다',async()=>{
 assert.equal(typeof batch.runGeneration,'function');
 const folder=fs.mkdtempSync(path.join(os.tmpdir(),'korean-run-test-'));
 try{
  const words=Array.from({length:22},(_,i)=>({id:'w'+i,korean:'단어'+i})),manifest={cards:{},batches:{}},requests=[];
  await batch.runGeneration({cards:words,folder,manifest,callAudio:async request=>{
   requests.push(request);const count=request.input[0].content[0].text.split('. ').length;
   const parts=[pcm(.2)];for(let i=0;i<count;i++){parts.push(speech());if(i<count-1)parts.push(pcm(.8));}parts.push(pcm(.2));
   return{wav:pcmToWav(Buffer.concat(parts)),usage:{total_output_tokens:50},generatedAt:'2026-10-28T00:00:00Z'};
  },transcribe:async(bytes,id)=>({model:'fake-external-transcriber',text:words.find(w=>w.id===id).korean,targetTextProvided:false})});
  assert.equal(requests.length,5);assert.equal(Object.keys(manifest.cards).length,22);
  assert.ok(words.every(card=>batch.koreanAssetValid(manifest.cards[card.id],card,folder)));
  assert.ok(Object.values(manifest.cards).every(entry=>entry.generation.kind==='batch-slice'));
  assert.equal(manifest.generation_status,'READY_MACHINE_CHECKED');
 }finally{fs.rmSync(folder,{recursive:true});}
});

test('경계불확실batch한개는동일C개별호출로만복구하고10호출상한을지킨다',async()=>{
 assert.equal(typeof batch.runGeneration,'function');
 const folder=fs.mkdtempSync(path.join(os.tmpdir(),'korean-fallback-test-'));
 try{
  const words=Array.from({length:22},(_,i)=>({id:'w'+i,korean:'단어'+i})),manifest={cards:{},batches:{}},requests=[];
  await batch.runGeneration({cards:words,folder,manifest,maxRequests:10,callAudio:async request=>{
   requests.push(request);const count=request.input[0].content[0].text.split('. ').length;
   const parts=[pcm(.2)];for(let i=0;i<count;i++){parts.push(speech());if(i<count-1&&requests.length!==1)parts.push(pcm(.8));}parts.push(pcm(.2));
   return{wav:pcmToWav(Buffer.concat(parts)),usage:null,generatedAt:'2026-10-28T00:00:00Z'};
  },transcribe:async(bytes,id)=>({model:'fake-external-transcriber',text:words.find(w=>w.id===id).korean,targetTextProvided:false})});
  assert.equal(requests.length,10);assert.equal(Object.keys(manifest.cards).length,22);
  assert.ok(words.every(card=>batch.koreanAssetValid(manifest.cards[card.id],card,folder)));
  assert.ok(requests.every(request=>request.model===config.model&&request.generation_config.speech_config[0].voice===config.voice_name));
  assert.equal(Object.values(manifest.cards).filter(entry=>entry.generation.kind==='individual').length,5);
 }finally{fs.rmSync(folder,{recursive:true});}
});

test('전사중단후재개하면원본batch를재사용해TTS추가호출하지않는다',async()=>{
 const folder=fs.mkdtempSync(path.join(os.tmpdir(),'korean-resume-test-'));
 try{
  const manifest={cards:{},batches:{}};let transcribed=0;
  await assert.rejects(batch.runGeneration({cards,folder,manifest,batchSize:3,callAudio:async()=>({wav:sample(),usage:null}),transcribe:async(bytes,id)=>{
   if(++transcribed===2)throw Error('STT network interrupted');
   return{model:'external-test',text:cards.find(c=>c.id===id).korean,targetTextProvided:false};
  }}),/interrupted/);
  assert.equal(Object.keys(manifest.cards).length,1);
  const resumed=await batch.runGeneration({cards,folder,manifest,batchSize:3,callAudio:async()=>assert.fail('saved batch must be reused'),transcribe:async(bytes,id)=>({model:'external-test',text:cards.find(c=>c.id===id).korean,targetTextProvided:false})});
  assert.equal(resumed.calls,0);assert.equal(Object.keys(manifest.cards).length,3);
 }finally{fs.rmSync(folder,{recursive:true});}
});

test('blind전사요청은파일과한국어힌트만보내고정답이나키를본문에섞지않는다',async()=>{
 let options;
 const result=await batch.blindTranscribe(sample(),'g03',{key:'unit-only-secret',fetchImpl:async(url,opts)=>{options=opts;return new Response(JSON.stringify({text:'떡볶이'}),{status:200});}});
 assert.deepEqual([...options.body.keys()],['model','language','response_format','file']);
 assert.equal(options.body.get('language'),'ko');
 assert.equal(options.body.get('file').name,'g03.wav');
 assert.equal(result.targetTextProvided,false);
 assert.equal(result.text,'떡볶이');
});
