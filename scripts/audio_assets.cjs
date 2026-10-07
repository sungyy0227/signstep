const fs=require('node:fs');
const path=require('node:path');
const {createHash}=require('node:crypto');
const config=require('../typecast.config.json');
function makeRequest(card) {
  return {text:card.korean,voice_id:config.voice_id,model:config.model,language:config.language,output:{...config.output}};
}
function fingerprint(value) {
  return createHash('sha256').update(Buffer.isBuffer(value)?value:JSON.stringify(value)).digest('hex');
}
function cachedAssetValid(entry,request,folder=path.join(__dirname,'../assets/audio')) {
  if(!entry || entry.fingerprint!==fingerprint(request) || !/^[a-z0-9]+\.mp3$/.test(entry.file))return false;
  const file=path.join(folder,entry.file);
  return fs.existsSync(file)&&fingerprint(fs.readFileSync(file))===entry.sha256;
}
module.exports={makeRequest,fingerprint,cachedAssetValid};
