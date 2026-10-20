const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const {makeGeminiRequest,fingerprint,cachedAssetValid} = require('./audio_assets.cjs');
const config = require('../gemini.config.json');
const root = path.join(__dirname,'..');
const audioFolder = path.join(root,'assets/audio/gemini');
const manifestFile = path.join(audioFolder,'manifest.json');
const endpoint = 'https://generativelanguage.googleapis.com/v1beta/interactions';
// Free-tier quotas are small; wait out short per-minute limits, stop on daily ones.
const maxRetryWaitMs = 90_000;

function isWav(bytes) {
  return bytes.length>100 && bytes.subarray(0,4).toString()==='RIFF' && bytes.subarray(8,12).toString()==='WAVE';
}
function readCards() {
  const context={window:{}};vm.createContext(context);
  vm.runInContext(fs.readFileSync(path.join(root,'src/content.js'),'utf8'),context);
  return context.window.SignContent.cards;
}
function readManifest() {
  return fs.existsSync(manifestFile)?JSON.parse(fs.readFileSync(manifestFile,'utf8')):{provider:config.provider,voice_name:config.voice_name,model:config.model,cards:{}};
}
function writeManifest(manifest) {
  fs.writeFileSync(manifestFile+'.tmp',JSON.stringify(manifest,null,2)+'\n');
  fs.renameSync(manifestFile+'.tmp',manifestFile);
}
// The REST response lists steps; the spoken audio is the last audio part of the model output.
function extractAudio(body) {
  const parts=(body.steps||[]).filter(step=>step.type==='model_output').flatMap(step=>step.content||[]).filter(part=>part.type==='audio');
  const data=parts.at(-1)?.data||body.output_audio?.data;
  return data?Buffer.from(data,'base64'):null;
}
function retryDelayMs(body,headers) {
  const detail=body?.error?.details?.find(item=>item.retryDelay);
  const seconds=detail?parseFloat(detail.retryDelay):Number(headers.get('retry-after'));
  return Number.isFinite(seconds)&&seconds>0?Math.ceil(seconds*1000):null;
}
class GeminiError extends Error {
  constructor(status,message){super(message);this.statusCode=status;}
}
async function synthesize(request,apiKey,{fetchImpl=fetch,wait=ms=>new Promise(done=>setTimeout(done,ms))}={}) {
  for(let attempt=0;;attempt++) {
    const response=await fetchImpl(endpoint,{method:'POST',headers:{'x-goog-api-key':apiKey,'content-type':'application/json'},body:JSON.stringify(request)});
    const body=await response.json().catch(()=>({}));
    if(response.ok) {
      const bytes=extractAudio(body);
      if(!bytes||!isWav(bytes))throw new Error('Gemini returned no valid WAV audio.');
      return bytes;
    }
    const delay=response.status===429?retryDelayMs(body,response.headers):null;
    if(delay&&delay<=maxRetryWaitMs&&attempt<3) {
      console.log(`Gemini rate limit; waiting ${Math.round(delay/1000)}s before retrying.`);
      await wait(delay);continue;
    }
    throw new GeminiError(response.status,body?.error?.message||'');
  }
}
async function main(args=process.argv.slice(2)) {
  const manifest=readManifest(), cards=readCards();
  const limitIndex=args.indexOf('--limit');
  const limit=limitIndex<0?cards.length:Number(args[limitIndex+1]);
  if(!Number.isInteger(limit)||limit<1) throw new Error('Use --limit with a positive integer.');
  const pending=cards.filter(card=>!cachedAssetValid(manifest.cards[card.id],makeGeminiRequest(card),audioFolder)).slice(0,limit);
  console.log(`Gemini audio: ${cards.length-pending.length} cached or outside this batch; ${pending.length} to generate.`);
  if(args.includes('--dry-run')||!pending.length)return;
  const apiKey=process.env.GEMINI_API_KEY?.trim();
  if(!apiKey)throw new Error('Set GEMINI_API_KEY in your environment or ignored .env file.');
  fs.mkdirSync(audioFolder,{recursive:true});
  Object.assign(manifest,{provider:config.provider,voice_name:config.voice_name,model:config.model});
  for(const card of pending) {
    const request=makeGeminiRequest(card);
    const bytes=await synthesize(request,apiKey);
    const file=card.id+'.wav';
    fs.writeFileSync(path.join(audioFolder,file+'.tmp'),bytes);
    fs.renameSync(path.join(audioFolder,file+'.tmp'),path.join(audioFolder,file));
    manifest.cards[card.id]={file,text:card.korean,voice_name:config.voice_name,model:config.model,style:config.style,output:config.output,fingerprint:fingerprint(request),sha256:fingerprint(bytes),bytes:bytes.length,generated_at:new Date().toISOString()};
    writeManifest(manifest);
    console.log(`Generated ${card.id}: ${card.korean} (${bytes.length} bytes).`);
  }
}
if(require.main===module)main().catch(error=>{
  // Never print request headers or the API key.
  const status=error.statusCode;
  const hints={400:'Gemini rejected the request settings.',401:'Check your Gemini API key.',403:'Check that the key is allowed to use the Gemini API.',404:'Model or voice unavailable.',429:'Gemini quota reached (free-tier daily limit?). Run again later to resume; saved files are reused.'};
  console.error(status?`Gemini HTTP ${status}. ${hints[status]||'Generation stopped; saved files can be reused.'} ${error.message}`.trim():error instanceof TypeError?'Network request failed. Check connectivity.':error.message);
  process.exitCode=1;
});
module.exports={isWav,extractAudio,retryDelayMs,synthesize,readCards,readManifest,main};
