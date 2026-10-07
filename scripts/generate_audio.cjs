const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const {makeRequest,fingerprint,cachedAssetValid} = require('./audio_assets.cjs');
const {TypecastClient} = require('@neosapience/typecast-js');
const config = require('../typecast.config.json');
const root = path.join(__dirname,'..');
const audioFolder = path.join(root,'assets/audio');
const manifestFile = path.join(audioFolder,'manifest.json');

function createClient(apiKey) {
  return new TypecastClient({apiKey,source:config.source,generatedBy:config.generated_by});
}
function isMp3(bytes) {
  return bytes.length>100 && (bytes.subarray(0,3).toString()==='ID3' || (bytes[0]===0xff && (bytes[1]&0xe0)===0xe0));
}
function readCards() {
  const context={window:{}};vm.createContext(context);
  vm.runInContext(fs.readFileSync(path.join(root,'src/content.js'),'utf8'),context);
  return context.window.SignContent.cards;
}
function readManifest() {
  return fs.existsSync(manifestFile)?JSON.parse(fs.readFileSync(manifestFile,'utf8')):{provider:config.provider,voice_name:config.voice_name,source:config.source,generated_by:config.generated_by,cards:{}};
}
function writeManifest(manifest) {
  fs.writeFileSync(manifestFile+'.tmp',JSON.stringify(manifest,null,2)+'\n');
  fs.renameSync(manifestFile+'.tmp',manifestFile);
}
async function main(args=process.argv.slice(2)) {
  const manifest=readManifest(), cards=readCards();
  const limitIndex=args.indexOf('--limit');
  const limit=limitIndex<0?cards.length:Number(args[limitIndex+1]);
  if(!Number.isInteger(limit)||limit<1) throw new Error('Use --limit with a positive integer.');
  const pending=cards.filter(card=>!cachedAssetValid(manifest.cards[card.id],makeRequest(card))).slice(0,limit);
  console.log(`Audio: ${cards.length-pending.length} cached or outside this batch; ${pending.length} to generate.`);
  if(args.includes('--dry-run')||!pending.length)return;
  const apiKey=process.env.TYPECAST_API_KEY?.trim();
  if(!apiKey)throw new Error('Set TYPECAST_API_KEY in your environment or ignored .env file.');
  const client=createClient(apiKey);
  const voice=await client.getVoiceV3(config.voice_id);
  if(voice.voice_name.kor!==config.voice_name || !voice.models.some(model=>model.version===config.model))
    throw new Error('Configured 부끄 voice or model is unavailable. No substitute voice was used.');
  fs.mkdirSync(audioFolder,{recursive:true});
  Object.assign(manifest,{provider:config.provider,voice_name:config.voice_name,source:config.source,generated_by:config.generated_by});
  for(const card of pending) {
    const request=makeRequest(card);
    const audio=await client.textToSpeech(request);
    const bytes=Buffer.from(audio.audioData);
    // SDK 0.4.15 maps Content-Type audio/mpeg to "wav"; validate the actual bytes.
    if(!isMp3(bytes))throw new Error('Typecast returned an invalid MP3 file.');
    const file=card.id+'.mp3';
    fs.writeFileSync(path.join(audioFolder,file+'.tmp'),bytes);
    fs.renameSync(path.join(audioFolder,file+'.tmp'),path.join(audioFolder,file));
    manifest.cards[card.id]={file,text:card.korean,voice_id:config.voice_id,model:config.model,language:config.language,output:config.output,fingerprint:fingerprint(request),sha256:fingerprint(bytes),bytes:bytes.length,generated_at:new Date().toISOString()};
    writeManifest(manifest);
    console.log(`Generated ${card.id}: ${card.korean} (${bytes.length} bytes).`);
  }
}
if(require.main===module)main().catch(error=>{
  // Never print SDK objects, response bodies, request headers, or the API key.
  const status=error.statusCode;
  const hints={401:'Check your Typecast API key.',402:'Typecast API credits are insufficient.',403:'Check API key type, API access and account activation.',404:'Voice or model unavailable.',422:'Typecast rejected the voice settings.',429:'Typecast rate limit reached. Run again later to resume.'};
  console.error(status?`Typecast HTTP ${status}. ${hints[status]||'Generation stopped; saved files can be reused.'}`:error instanceof TypeError?'Network request failed. Check connectivity.':error.message);
  process.exitCode=1;
});
module.exports={createClient,makeRequest,fingerprint,isMp3,cachedAssetValid,readCards,readManifest,main};
