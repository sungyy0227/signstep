const {test}=require('node:test');
const assert=require('node:assert/strict');
const audio=require('../scripts/audio_assets.cjs');
const generator=require('../scripts/generate_korean_audio.cjs');
const batch=require('../scripts/korean_audio_batch.cjs');
const fs=require('node:fs');
const path=require('node:path');

test('선택C의 새 음원30개는 같은 화자와요청으로 생성했고해시가일치한다',()=>{
  const folder=path.join(__dirname,'../assets/audio/korean');
  const manifest=JSON.parse(fs.readFileSync(path.join(folder,'manifest.json'),'utf8'));
  const cards=generator.readCards('android/data/src/main/assets/catalog/cards.json');
  assert.equal(Object.keys(manifest.cards).length,30);
  assert.equal(fs.readdirSync(folder).filter(file=>file.endsWith('.wav')).length,30);
  for(const card of cards){
    const entry=manifest.cards[card.id];
    assert.equal(entry.voice_name,'ko-kr-concierge-5',card.id);
    assert.equal(entry.model,'gemini-3.8-flash-lite-tts',card.id);
    assert.equal(entry.text,card.korean,card.id);
    if(entry.generation?.kind==='batch-slice'){
      assert.equal(entry.fingerprint,audio.fingerprint(entry.generation.request),card.id);
      assert.ok(entry.generation.sourceSha256,card.id);
      assert.ok(entry.generation.endFrameExclusive>entry.generation.startFrame,card.id);
    }else assert.equal(entry.fingerprint,audio.fingerprint(audio.makeKoreanSpeechRequest(card)),card.id);
    assert.equal(batch.koreanAssetValid(entry,card,folder),true,card.id);
  }
});

test('Android의 확정 단어 30개를 읽고 프로토타입 20개와 분리한다',()=>{
  const cards=generator.readCards('android/data/src/main/assets/catalog/cards.json');
  assert.equal(cards.length,30);
  assert.equal(cards.find(card=>card.id==='g37').korean,'버스정류장');
  assert.equal(cards.some(card=>card.id==='g09'),false);
});

test('단일 음색의 일반 발음만 생성하고 느림은 재생기로 적용한다',()=>{
  assert.equal(typeof audio.makeKoreanSpeechRequest,'function');
  const request=audio.makeKoreanSpeechRequest({korean:'고깃집'});
  assert.equal(request.model,'gemini-3.8-flash-lite-tts');
  assert.equal(request.generation_config.speech_config[0].voice,'ko-kr-concierge-5');
  assert.equal(request.input[0].content[0].text,'고깃집');
  assert.equal(request.response_format.mime_type,'audio/wav');
  assert.match(request.input[0].content[0].annotations[0].style,/서울말 원어민/);
  assert.match(request.input[0].content[0].annotations[0].style,/평소 말하는 속도/);
});

test('PCM24k 모노를 표준 길이 WAV로 감싸 Media3 오프라인 재생한다',()=>{
  assert.equal(typeof audio.pcmToWav,'function');
  const pcm=Buffer.from([0,0,0xff,0x7f,0,0x80]);
  const wav=audio.pcmToWav(pcm);
  assert.equal(wav.toString('ascii',0,4),'RIFF');
  assert.equal(wav.readUInt32LE(4),wav.length-8);
  assert.equal(wav.toString('ascii',8,12),'WAVE');
  assert.equal(wav.readUInt16LE(22),1);
  assert.equal(wav.readUInt32LE(24),24000);
  assert.equal(wav.readUInt16LE(34),16);
  assert.equal(wav.readUInt32LE(40),pcm.length);
  assert.deepEqual(wav.subarray(44),pcm);
  assert.throws(()=>audio.pcmToWav(Buffer.alloc(3)),/PCM/);
});
