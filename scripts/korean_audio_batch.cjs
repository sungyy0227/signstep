// Lossless PCM frame slicing. Never infer word boundaries from expected phonetic text.
const fs=require('node:fs'),path=require('node:path');
const {makeKoreanSpeechRequest,pcmToWav,fingerprint,cachedAssetValid}=require('./audio_assets.cjs');
const config=require('../korean-tts.config.json');
const normalize=text=>String(text||'').normalize('NFC').replace(/[\s.,!?。]/g,'');
function makeBatchRequest(cards){
 if(!Array.isArray(cards)||cards.length<2||cards.length>5)throw Error('Batch requires 2 to 5 words.');
 const request=makeKoreanSpeechRequest({korean:cards.map(card=>card.korean).join('. ')+'.'});
 request.generation_config.max_output_tokens=config.max_output_tokens*cards.length;
 return request;
}
function parseWav(bytes){
 if(bytes.length<44||bytes.toString('ascii',0,4)!=='RIFF'||bytes.toString('ascii',8,12)!=='WAVE')throw Error('Invalid WAV');
 let fmt,pcm,dataOffset;
 for(let at=12;at+8<=bytes.length;){
  const name=bytes.toString('ascii',at,at+4),size=bytes.readUInt32LE(at+4);
  if(at+8+size>bytes.length)throw Error('Truncated WAV chunk');
  if(name==='fmt ')fmt=bytes.subarray(at+8,at+8+size);
  if(name==='data'){pcm=bytes.subarray(at+8,at+8+size);dataOffset=at+8;}
  at+=8+size+(size%2);
 }
 if(!fmt||fmt.length<16||!pcm||pcm.length%2||fmt.readUInt16LE(0)!==1||fmt.readUInt16LE(2)!==1||fmt.readUInt32LE(4)!==24000||fmt.readUInt16LE(14)!==16)throw Error('Expected 24kHz mono PCM16 WAV');
 return{pcm,dataOffset,sampleRate:24000,channels:1,bits:16,frames:pcm.length/2};
}
function splitWav(source,count){
 if(!Number.isInteger(count)||count<2||count>5)throw Error('Expected 2 to 5 slices');
 const wav=parseWav(source),window=240,bins=[];
 for(let start=0;start<wav.frames;start+=window){
  let sum=0;const end=Math.min(wav.frames,start+window);
  for(let i=start;i<end;i++)sum+=wav.pcm.readInt16LE(i*2)**2;
  bins.push(Math.sqrt(sum/(end-start))/32768);
 }
 const threshold=Math.max(.0008,Math.min(.003,Math.max(...bins)*.04));
 const first=bins.findIndex(v=>v>=threshold),last=bins.findLastIndex(v=>v>=threshold);
 if(first<0)throw Error('Ambiguous split: no speech');
 const boundaries=[];let start=-1;
 for(let i=first;i<=last+1;i++){
  if(i<=last&&bins[i]<threshold){if(start<0)start=i;}
  else if(start>=0){
   if((i-start)*window>=.35*wav.sampleRate){
    const silenceStart=start*window,silenceEnd=i*window,frame=Math.floor((silenceStart+silenceEnd)/2),guardFrames=Math.round(.12*wav.sampleRate);
    let peak=0;for(let j=frame-guardFrames;j<frame+guardFrames;j++)peak=Math.max(peak,Math.abs(wav.pcm.readInt16LE(j*2))/32768);
    if(frame-guardFrames<silenceStart||frame+guardFrames>silenceEnd||peak>=.02)throw Error('Ambiguous split: boundary has speech energy');
    boundaries.push({frame,silenceStartFrame:silenceStart,silenceEndFrame:silenceEnd,silenceFrames:silenceEnd-silenceStart,guardFrames,guardPeak:peak});
   }
   start=-1;
  }
 }
 if(boundaries.length!==count-1)throw Error(`Ambiguous split: ${boundaries.length} clear pauses for ${count} words`);
 const cuts=[0,...boundaries.map(b=>b.frame),wav.frames];
 const slices=Array.from({length:count},(_,index)=>{
  const startFrame=cuts[index],endFrame=cuts[index+1];
  const activeSeconds=bins.slice(Math.ceil(startFrame/window),Math.floor(endFrame/window)).filter(v=>v>=threshold).length*.01;
  if(activeSeconds<.15||(endFrame-startFrame)/wav.sampleRate>8)throw Error('Ambiguous split: implausible speech segment');
  return{index,startFrame,endFrame,activeSeconds,wav:pcmToWav(wav.pcm.subarray(startFrame*2,endFrame*2))};
 });
 return{sampleRate:wav.sampleRate,sourceFrames:wav.frames,dataOffset:wav.dataOffset,threshold,boundaries,slices};
}
function makeSliceEntry({card,cards,index,request,sourceFile,source,result,generatedAt,usage}){
 const slice=result.slices[index];
 return{file:card.id+'.wav',text:card.korean,provider:config.provider,voice_name:config.voice_name,model:config.model,style:config.style,output:config.output,
  fingerprint:fingerprint(request),sha256:fingerprint(slice.wav),bytes:slice.wav.length,generated_at:generatedAt,usage:null,
  generation:{kind:'batch-slice',splitterVersion:'silence-v1',request,cards,index,sourceFile,sourceSha256:fingerprint(source),sourceFrames:result.sourceFrames,sourceDataOffset:result.dataOffset,startFrame:slice.startFrame,endFrameExclusive:slice.endFrame,sampleRate:result.sampleRate,channels:1,bits:16,boundaries:result.boundaries,sharedBatchUsage:usage,transform:'Contiguous PCM16 frame slice only; no resampling, speed change, denoising, fades or sample replacement. Original WAV retained.'}};
}
function inside(folder,relative){if(typeof relative!=='string'||path.isAbsolute(relative))throw Error('Unsafe source path');const file=path.resolve(folder,relative);if(!file.startsWith(path.resolve(folder)+path.sep))throw Error('Unsafe source path');return file;}
function koreanAssetValid(entry,card,folder){
 try{
  if(!entry||entry.text!==card.korean||entry.voice_name!==config.voice_name||entry.model!==config.model||entry.file!==card.id+'.wav')return false;
  if(entry.generation?.kind!=='batch-slice')return cachedAssetValid(entry,makeKoreanSpeechRequest(card),folder);
  const g=entry.generation;
  if(!Array.isArray(g.cards)||!Number.isInteger(g.index)||g.cards[g.index]?.id!==card.id||g.cards[g.index]?.korean!==card.korean)return false;
  const actual=makeBatchRequest(g.cards);
  if(fingerprint(actual)!==fingerprint(g.request)||entry.fingerprint!==fingerprint(g.request))return false;
  if(!g.sourceFile?.startsWith('batches/'))return false;
  const source=fs.readFileSync(inside(folder,g.sourceFile)),bytes=fs.readFileSync(inside(folder,entry.file));
  if(fingerprint(source)!==g.sourceSha256||fingerprint(bytes)!==entry.sha256||bytes.length!==entry.bytes)return false;
  const original=parseWav(source),sliced=parseWav(bytes);
  if(!Number.isInteger(g.startFrame)||!Number.isInteger(g.endFrameExclusive)||g.startFrame<0||g.endFrameExclusive>original.frames||g.startFrame>=g.endFrameExclusive||g.sourceFrames!==original.frames||g.sourceDataOffset!==original.dataOffset||g.sampleRate!==24000||g.channels!==1||g.bits!==16||g.splitterVersion!=='silence-v1')return false;
  if(!original.pcm.subarray(g.startFrame*2,g.endFrameExclusive*2).equals(sliced.pcm))return false;
  const split=splitWav(source,g.cards.length),check=split.slices[g.index];
  if(check.startFrame!==g.startFrame||check.endFrame!==g.endFrameExclusive)return false;
  if(fingerprint(split.boundaries)!==fingerprint(g.boundaries))return false;
  return entry.transcription?.targetTextProvided===false&&entry.transcription.exact===true&&normalize(entry.transcription.text)===normalize(card.korean);
 }catch{return false;}
}
async function blindTranscribe(bytes,id,{fetchImpl=fetch,key=process.env.OPENAI_API_KEY}={}){
 if(!key?.trim())throw Error('OPENAI_API_KEY required for blind split transcription');
 const form=new FormData();form.set('model','gpt-4o-transcribe');form.set('language','ko');form.set('response_format','json');form.set('file',new Blob([bytes],{type:'audio/wav'}),id+'.wav');
 const response=await fetchImpl('https://api.openai.com/v1/audio/transcriptions',{method:'POST',headers:{Authorization:'Bearer '+key.trim()},body:form,signal:AbortSignal.timeout(90000)});
 const body=await response.json();if(!response.ok)throw Error('Blind transcription HTTP '+response.status);
 return{model:'gpt-4o-transcribe',text:body.text,targetTextProvided:false,language:'ko',usage:body.usage||null,requestId:response.headers.get('x-request-id'),recordedAt:new Date().toISOString()};
}
function makeGenerationPlan(cards,manifest,folder,batchSize=5){
 if(!Number.isInteger(batchSize)||batchSize<1||batchSize>5)throw Error('Batch size must be 1 to 5');
 const cached=cards.filter(card=>koreanAssetValid(manifest.cards?.[card.id],card,folder));
 const ids=new Set(cached.map(card=>card.id)),pending=cards.filter(card=>!ids.has(card.id));
 const groups=[],claimed=new Set(),active=new Map(cards.map(card=>[card.id,card.korean]));
 for(const raw of Object.values(manifest.batches||{})){
  try{
   if(!raw.cards?.every(card=>active.get(card.id)===card.korean)||fingerprint(makeBatchRequest(raw.cards))!==fingerprint(raw.request))continue;
   if(!raw.cards.some(card=>!ids.has(card.id)&&!claimed.has(card.id)))continue;
   if(fingerprint(fs.readFileSync(inside(folder,raw.sourceFile)))!==raw.sourceSha256)continue;
   groups.push(raw.cards);for(const card of raw.cards)claimed.add(card.id);
  }catch{/* Invalid or stale raw batches are not reused. */}
 }
 const fresh=pending.filter(card=>!claimed.has(card.id));for(let i=0;i<fresh.length;i+=batchSize)groups.push(fresh.slice(i,i+batchSize));
 return{cached,pending,groups};
}
async function runGeneration({cards,folder,manifest,batchSize=5,maxRequests=10,callAudio,transcribe=blindTranscribe,onSaved=()=>{},onProgress=()=>{}}){
 const plan=makeGenerationPlan(cards,manifest,folder,batchSize),fallback=new Map();let calls=0;
 manifest.batches ||= {};fs.mkdirSync(path.join(folder,'batches'),{recursive:true});
 function save(){
  const remaining=cards.filter(card=>!koreanAssetValid(manifest.cards[card.id],card,folder));
  manifest.selected_voice_ready=cards.length-remaining.length;manifest.remaining_ids=remaining.map(card=>card.id);
  manifest.generation_status=remaining.length?'INCOMPLETE':'READY_MACHINE_CHECKED';
  fs.writeFileSync(path.join(folder,'manifest.json'),JSON.stringify(manifest,null,2)+'\n');onSaved(manifest);
 }
 async function audio(request,label){if(calls>=maxRequests)throw Error(`Generation request cap ${maxRequests} reached; validated files retained.`);calls++;return callAudio(request,label);}
 async function adoptSingle(card){
  const request=makeKoreanSpeechRequest(card),response=await audio(request,card.id),parsed=parseWav(response.wav);
  if(parsed.frames<.25*24000||parsed.frames>8*24000)throw Error('Implausible single-word audio '+card.id);
  const transcription=await transcribe(response.wav,card.id);transcription.exact=normalize(transcription.text)===normalize(card.korean);
  if(!transcription.exact){manifest.verificationFailures ||= {};manifest.verificationFailures[card.id]=transcription;save();return;}
  const entry={file:card.id+'.wav',text:card.korean,provider:config.provider,voice_name:config.voice_name,model:config.model,style:config.style,output:config.output,fingerprint:fingerprint(request),sha256:fingerprint(response.wav),bytes:response.wav.length,generated_at:response.generatedAt||new Date().toISOString(),usage:response.usage||null,generation:{kind:'individual',request},transcription};
  fs.writeFileSync(path.join(folder,entry.file),response.wav);manifest.cards[card.id]=entry;save();onProgress('Verified individual '+card.id);
 }
 try{
  for(const group of plan.groups){
   if(group.length===1){fallback.set(group[0].id,group[0]);continue;}
   const request=makeBatchRequest(group),requestHash=fingerprint(request);
   let raw=manifest.batches[requestHash],source;
   if(raw){try{source=fs.readFileSync(inside(folder,raw.sourceFile));if(fingerprint(source)!==raw.sourceSha256)source=null;}catch{source=null;}}
   if(!source){
    const response=await audio(request,group.map(c=>c.id).join(','));source=response.wav;parseWav(source);
    const sourceHash=fingerprint(source),sourceFile='batches/'+sourceHash+'.wav';fs.writeFileSync(path.join(folder,sourceFile),source);
    raw={request,cards:group,sourceFile,sourceSha256:sourceHash,generatedAt:response.generatedAt||new Date().toISOString(),usage:response.usage||null};
    manifest.batches[requestHash]=raw;fs.writeFileSync(path.join(folder,'batches',sourceHash+'.json'),JSON.stringify(raw,null,2)+'\n');save();
   }
   let result;
   try{result=splitWav(source,group.length);}catch(error){raw.splitFailure=error.message;for(const card of group)fallback.set(card.id,card);save();onProgress(error.message+'; queued same-voice individual fallback');continue;}
   for(const [index,card] of group.entries()){
    if(koreanAssetValid(manifest.cards[card.id],card,folder))continue;
    const slice=result.slices[index],transcription=await transcribe(slice.wav,card.id);
    transcription.exact=normalize(transcription.text)===normalize(card.korean);
    if(!transcription.exact){raw.transcriptionFailures ||= {};raw.transcriptionFailures[card.id]=transcription;fallback.set(card.id,card);save();continue;}
    const entry=makeSliceEntry({card,cards:group,index,request,sourceFile:raw.sourceFile,source,result,generatedAt:raw.generatedAt,usage:raw.usage});entry.transcription=transcription;
    fs.writeFileSync(path.join(folder,entry.file),slice.wav);manifest.cards[card.id]=entry;save();onProgress('Verified batch slice '+card.id);
   }
  }
  for(const card of fallback.values())if(!koreanAssetValid(manifest.cards[card.id],card,folder))await adoptSingle(card);
 }finally{save();}
 if(manifest.remaining_ids.length)throw Error(`Unverified words remain: ${manifest.remaining_ids.join(', ')}. No other model or voice substituted.`);
 return{calls,cached:plan.cached.length,generated:plan.pending.length};
}
module.exports={makeBatchRequest,parseWav,splitWav,makeSliceEntry,koreanAssetValid,blindTranscribe,normalize,makeGenerationPlan,runGeneration};
