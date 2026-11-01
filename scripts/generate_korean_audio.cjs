// Offline build-time C generation. Default: five words per request, same model/voice, conservative quota/cost caps.
const fs=require('node:fs'),path=require('node:path');
const {fingerprint}=require('./audio_assets.cjs');
const {extractAudio,isWav,retryDelayMs}=require('./generate_gemini_audio.cjs');
const {makeGenerationPlan,runGeneration}=require('./korean_audio_batch.cjs');
const config=require('../korean-tts.config.json');
const root=path.join(__dirname,'..'),folder=path.join(root,'assets/audio/korean');
function readCards(file){const parsed=JSON.parse(fs.readFileSync(path.resolve(root,file),'utf8'));return Array.isArray(parsed)?parsed:parsed.cards;}
function conservativeRequestCost(request){return JSON.stringify(request.input).length*config.budget_input_rate_per_million/1e6+request.generation_config.max_output_tokens*config.budget_output_rate_per_million/1e6;}
async function main(args=process.argv.slice(2)){
 const option=name=>{const i=args.indexOf(name);return i<0?null:args[i+1];};
 const cards=readCards(option('--cards')||'android/data/src/main/assets/catalog/cards.json');
 const file=path.join(folder,'manifest.json');fs.mkdirSync(folder,{recursive:true});
 const loaded=fs.existsSync(file)?JSON.parse(fs.readFileSync(file,'utf8')):{cards:{}};
 const manifest={...config,cards:loaded.cards||{},batches:loaded.batches||{}};
 const batchSize=Number(option('--batch-size')||5),maxRequests=Number(option('--max-requests')||10);
 const plan=makeGenerationPlan(cards,manifest,folder,batchSize);
 console.log(`C audio: ${plan.cached.length} cached, ${plan.pending.length} pending, groups ${plan.groups.map(group=>group.length).join('/')||'none'}; ${config.model}/${config.voice_name}.`);
 if(args.includes('--dry-run')||!plan.pending.length)return;
 const key=process.env.GEMINI_API_KEY?.trim();if(!key)throw Error('GEMINI_API_KEY missing');
 if(!process.env.OPENAI_API_KEY?.trim())throw Error('OPENAI_API_KEY required for blind slice checks');
 const cap=Number(option('--max-cost-usd')||config.max_budget_usd);
 if(!Number.isFinite(cap)||cap<=0||!Number.isInteger(maxRequests)||maxRequests<1||maxRequests>10)throw Error('Invalid cost/request cap');
 const usageLog=path.resolve(root,option('--usage-log')||'artifacts/phase-22/audio/selected-c-batch-usage.jsonl');fs.mkdirSync(path.dirname(usageLog),{recursive:true});
 let reserved=0,lastRequestAt=0,httpAttempts=0;
 const callAudio=async(request,label)=>{
  const upper=conservativeRequestCost(request);let body,response;
  for(let attempt=0;attempt<3;attempt++){
   const throttle=Math.max(0,config.min_request_interval_ms-(Date.now()-lastRequestAt));
   if(throttle)await new Promise(resolve=>setTimeout(resolve,throttle));
   if(httpAttempts>=maxRequests)throw Error('HTTP request cap reached; saved raw audio/slices retained.');
   if(reserved+upper>cap)throw Error('Cost cap reached; saved raw audio/slices retained.');
   reserved+=upper;httpAttempts++;lastRequestAt=Date.now();
   response=await fetch('https://generativelanguage.googleapis.com/v1beta/interactions',{method:'POST',headers:{'x-goog-api-key':key,'Content-Type':'application/json'},body:JSON.stringify(request),signal:AbortSignal.timeout(120000)});
   body=await response.json();
   fs.appendFileSync(usageLog,JSON.stringify({label,status:response.status,request,requestFingerprint:fingerprint(request),usage:body.usage||null,error:response.ok?null:body.error?.message,conservativeReservedUsd:reserved,httpAttempts,recordedAt:new Date().toISOString()})+'\n');
   if(response.ok)break;
   const delay=response.status===429?retryDelayMs(body,response.headers):null;
   if(attempt<2&&delay&&delay<=60000){console.log(`RPM limit: respecting ${Math.round(delay/1000)} seconds.`);await new Promise(resolve=>setTimeout(resolve,delay));continue;}
   throw Error(`Gemini HTTP ${response.status}: ${body.error?.message||'generation_failed'}`);
  }
  const wav=extractAudio(body);if(!wav||!isWav(wav))throw Error('No valid WAV for '+label);
  return{wav,usage:body.usage||null,generatedAt:new Date().toISOString()};
 };
 const result=await runGeneration({cards,folder,manifest,batchSize,maxRequests,callAudio,onProgress:message=>console.log(message)});
 console.log(`Validated ${cards.length} C recordings. TTS HTTP calls this run: ${httpAttempts}; generation calls ${result.calls}; reused ${result.cached}.`);
}
if(require.main===module)main().catch(error=>{console.error(error.message);process.exitCode=1;});
module.exports={main,readCards,conservativeRequestCost};
