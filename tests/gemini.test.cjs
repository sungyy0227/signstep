const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const os=require('node:os');
const path=require('node:path');
const gemini=require('../scripts/generate_gemini_audio.cjs');
const {makeGeminiRequest,fingerprint,cachedAssetValid}=require('../scripts/audio_assets.cjs');
const config=require('../gemini.config.json');

function wav(){const bytes=Buffer.alloc(200);bytes.write('RIFF');bytes.write('WAVE',8);return bytes;}
const reply=(status,body,headers={})=>new Response(JSON.stringify(body),{status,headers:{'content-type':'application/json',...headers}});
const audioBody=bytes=>({steps:[{type:'user_input'},{type:'model_output',content:[{type:'audio',data:bytes.toString('base64')}]}]});

test('Gemini 요청은 표현만 읽고 목소리·스타일·WAV 형식을 설정',()=>{
  const request=makeGeminiRequest({korean:'커피'});
  assert.equal(request.model,config.model);
  const text=request.input[0].content[0];
  assert.equal(text.text,'커피');
  assert.equal(text.annotations[0].type,'speech_metadata');
  assert.equal(request.response_format.type,'audio');
  assert.equal(request.response_format.mime_type,'audio/wav');
  assert.deepEqual(request.generation_config.speech_config,[{voice:config.voice_name}]);
});

test('WAV 헤더를 검사하고 응답의 마지막 오디오 조각을 추출',()=>{
  assert.equal(gemini.isWav(wav()),true);
  const mp3=Buffer.alloc(200);mp3.write('ID3');
  assert.equal(gemini.isWav(mp3),false);
  assert.deepEqual(gemini.extractAudio(audioBody(wav())),wav());
  assert.equal(gemini.extractAudio({steps:[]}),null);
});

test('짧은 429는 기다렸다 재시도하고, 키는 헤더로만 전송',async()=>{
  const calls=[],waits=[];
  const responses=[reply(429,{error:{message:'quota',details:[{retryDelay:'2s'}]}}),reply(200,audioBody(wav()))];
  const bytes=await gemini.synthesize(makeGeminiRequest({korean:'약국'}),'unit-test-key',{fetchImpl:async(url,options)=>{calls.push({url,options});return responses.shift();},wait:async ms=>waits.push(ms)});
  assert.equal(gemini.isWav(bytes),true);
  assert.deepEqual(waits,[2000]);
  assert.equal(calls.length,2);
  assert.doesNotMatch(calls[0].url,/unit-test-key/);
  assert.equal(calls[0].options.headers['x-goog-api-key'],'unit-test-key');
});

test('하루 한도처럼 긴 429는 기다리지 않고 중단',async()=>{
  await assert.rejects(gemini.synthesize(makeGeminiRequest({korean:'약국'}),'k',{fetchImpl:async()=>reply(429,{error:{message:'daily',details:[{retryDelay:'3600s'}]}}),wait:async()=>assert.fail('must not wait')}),error=>error.statusCode===429);
});

test('Gemini 목소리나 스타일이 바뀌면 기존 WAV를 재사용하지 않음',()=>{
  const folder=fs.mkdtempSync(path.join(os.tmpdir(),'gemini-audio-test-'));
  try {
    const request=makeGeminiRequest({korean:'커피'});
    const entry={fingerprint:fingerprint(request),file:'g01.wav',sha256:fingerprint(wav())};
    fs.writeFileSync(path.join(folder,entry.file),wav());
    assert.equal(cachedAssetValid(entry,request,folder),true);
    assert.equal(cachedAssetValid(entry,{...request,generation_config:{speech_config:[{voice:'Puck'}]}},folder),false);
  } finally {fs.rmSync(folder,{recursive:true});}
});
