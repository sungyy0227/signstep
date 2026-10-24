const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const {makeRequest,makeGeminiRequest,cachedAssetValid} = require('./audio_assets.cjs');
const root = path.join(__dirname,'..');
const read = name => fs.readFileSync(path.join(root,name),'utf8');
const credits = JSON.parse(read('assets/photo-credits.json'));
const contentContext={window:{}};vm.createContext(contentContext);vm.runInContext(read('src/content.js'),contentContext);
const used=[...new Set(contentContext.window.SignContent.cards.map(card=>card.photo))];
const photos = Object.fromEntries(used.map(key=>[key,{...credits[key],data:'data:image/jpeg;base64,'+fs.readFileSync(path.join(root,credits[key].file)).toString('base64')}]));
const cards=contentContext.window.SignContent.cards;
const embed=(folder,entry,mime)=>({...entry,data:`data:${mime};base64,`+fs.readFileSync(path.join(folder,entry.file)).toString('base64')});
const manifest=JSON.parse(read('assets/audio/manifest.json'));
const audioFolder=path.join(root,'assets/audio');
const audio=Object.fromEntries(cards.map(card=>{
  const entry=manifest.cards[card.id];
  if(!cachedAssetValid(entry,makeRequest(card),audioFolder))throw new Error(`Missing or stale audio: ${card.id}. Run npm run audio:generate.`);
  return [card.id,embed(audioFolder,entry,'audio/mpeg')];
}));
// Gemini clips are optional: cards without a valid clip stay unavailable for that voice instead of borrowing another voice.
const geminiFolder=path.join(audioFolder,'gemini');
const geminiManifest=fs.existsSync(path.join(geminiFolder,'manifest.json'))?JSON.parse(read('assets/audio/gemini/manifest.json')):{cards:{}};
const geminiAudio=Object.fromEntries(cards.filter(card=>cachedAssetValid(geminiManifest.cards[card.id],makeGeminiRequest(card),geminiFolder)).map(card=>[card.id,embed(geminiFolder,geminiManifest.cards[card.id],'audio/wav')]));
const geminiConfig=require('../gemini.config.json');
const voices=[{id:'typecast',provider:manifest.provider,voice_name:manifest.voice_name,cards:audio}];
if(Object.keys(geminiAudio).length)voices.push({id:'gemini',provider:geminiConfig.provider,voice_name:geminiConfig.voice_name,cards:geminiAudio});
const html = `<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover"><meta name="theme-color" content="#ffffff"><title>Korean Sign Swipe — Interactive Design</title><style>${read('src/styles.css')}</style></head>
<body><aside class="studio"><div class="studio-brand"><span class="brand-mark">간</span>Korean Sign Swipe</div><div class="studio-copy"><p class="eyebrow">SMALL SIGNS. BIG DISCOVERIES.</p><h1>A little Korean.<br>A lot more<br><em>Korea.</em></h1><p>Turn the signs around you into words<br>you’ll remember. One swipe at a time.</p><div class="studio-directions"><span>← Keep learning</span><span>Know it →</span></div></div><div class="studio-bottom"><span>INTERACTIVE MOBILE DESIGN</span><span>01 / EVERYDAY KOREAN</span></div></aside>
<div class="stage"><div class="stage-label"><span class="live-dot"></span> A window into your next trip</div><div id="app" class="phone"><div class="status-bar"><span>9:41</span><span class="status-icons" aria-hidden="true">▂▄▆ ▰</span></div><main id="screen"></main><div id="overlay"></div><div class="home-indicator" aria-hidden="true"></div></div><p class="stage-hint">Read it. Reveal it. Swipe it.</p></div>
<script>window.SignPhotos=${JSON.stringify(photos).replace(/<\//g,'<\\/')};</script>
<script>window.SignSpeech=${JSON.stringify({voices}).replace(/<\//g,'<\\/')};</script>
<script>${read('src/content.js')}</script><script>${read('src/learning.js')}</script><script>${read('src/quiz.js')}</script><script>${read('src/quiz-bank.js')}</script><script>${read('src/mcq.js')}</script><script>${read('src/audio.js')}</script><script>${read('src/swipe.js')}</script><script>${read('src/app.js')}</script></body></html>`;
fs.writeFileSync(path.join(root,'index.html'),html);
console.log(`Built index.html: ${(Buffer.byteLength(html)/1024/1024).toFixed(2)} MB, ${used.length} photographs, ${Object.keys(audio).length} Typecast and ${Object.keys(geminiAudio).length}/${cards.length} Gemini audio clips.`);
