const fs=require('node:fs');
const path=require('node:path');
const {createHash}=require('node:crypto');
const config=require('../typecast.config.json');
const gemini=require('../gemini.config.json');
const korean=require('../korean-tts.config.json');
function makeKoreanSpeechRequest(card) {
  return {model:korean.model,input:[{type:'user_input',content:[{type:'text',text:card.korean,annotations:[{type:'speech_metadata',style:korean.style}]}]}],response_format:{type:'audio',...korean.output},generation_config:{speech_config:[{voice:korean.voice_name}],max_output_tokens:korean.max_output_tokens}};
}
function pcmToWav(pcm) {
  if(!Buffer.isBuffer(pcm)||pcm.length<2||pcm.length%2!==0)throw new Error('Invalid PCM16 sample bytes.');
  const header=Buffer.alloc(44);
  header.write('RIFF');header.writeUInt32LE(pcm.length+36,4);header.write('WAVE',8);header.write('fmt ',12);header.writeUInt32LE(16,16);
  header.writeUInt16LE(1,20);header.writeUInt16LE(1,22);header.writeUInt32LE(24000,24);header.writeUInt32LE(48000,28);header.writeUInt16LE(2,32);header.writeUInt16LE(16,34);
  header.write('data',36);header.writeUInt32LE(pcm.length,40);
  return Buffer.concat([header,pcm]);
}
function makeRequest(card) {
  return {text:card.korean,voice_id:config.voice_id,model:config.model,language:config.language,output:{...config.output}};
}
// Gemini Interactions API body; the text holds only the words to speak, delivery goes in speech_metadata.
function makeGeminiRequest(card) {
  return {
    model:gemini.model,
    input:[{type:'user_input',content:[{type:'text',text:card.korean,annotations:[{type:'speech_metadata',style:gemini.style}]}]}],
    response_format:{type:'audio',...gemini.output},
    generation_config:{speech_config:[{voice:gemini.voice_name}]}
  };
}
function fingerprint(value) {
  return createHash('sha256').update(Buffer.isBuffer(value)?value:JSON.stringify(value)).digest('hex');
}
function cachedAssetValid(entry,request,folder=path.join(__dirname,'../assets/audio')) {
  if(!entry || entry.fingerprint!==fingerprint(request) || !/^[a-z0-9]+\.(mp3|wav)$/.test(entry.file))return false;
  const file=path.join(folder,entry.file);
  return fs.existsSync(file)&&fingerprint(fs.readFileSync(file))===entry.sha256;
}
module.exports={makeRequest,makeGeminiRequest,makeKoreanSpeechRequest,pcmToWav,fingerprint,cachedAssetValid};
