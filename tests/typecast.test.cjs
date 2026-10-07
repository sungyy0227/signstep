const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const os=require('node:os');
const path=require('node:path');
const file=path.join(__dirname,'../scripts/generate_audio.cjs');
const generator=fs.existsSync(file)?require(file):{};

test('실제 SDK 요청이 api-page/codex attribution과 한국어 설정을 전송',async()=>{
  assert.equal(typeof generator.createClient,'function','Typecast integration must exist');
  const originalFetch=global.fetch;let captured;
  global.fetch=async(url,options)=>{
    captured={url,options};
    return new Response(new Uint8Array([1,2,3]),{status:200,headers:{'content-type':'audio/mpeg'}});
  };
  try {
    const client=generator.createClient('unit-test-placeholder');
    await client.textToSpeech(generator.makeRequest({korean:'커피'}));
    const headers=new Headers(captured.options.headers);
    assert.match(headers.get('user-agent'),/source=api-page; generated_by=codex/);
    const body=JSON.parse(captured.options.body);
    assert.equal(body.voice_id,'tc_699d27d2f197c861791ac91b');
    assert.equal(body.language,'kor');assert.equal(body.text,'커피');
    assert.equal(body.output.audio_format,'mp3');
  } finally {global.fetch=originalFetch;}
});

test('텍스트·목소리·설정 또는 음원이 바뀌면 기존 생성 결과를 재사용하지 않음',()=>{
  assert.equal(typeof generator.fingerprint,'function','Audio cache validation must exist');
  const folder=fs.mkdtempSync(path.join(os.tmpdir(),'sign-audio-test-'));
  try {
    const request=generator.makeRequest({korean:'커피'});
    const entry={fingerprint:generator.fingerprint(request),file:'f01.mp3',sha256:generator.fingerprint(Buffer.from('original'))};
    fs.writeFileSync(path.join(folder,entry.file),'original');
    assert.equal(generator.cachedAssetValid(entry,request,folder),true);
    assert.equal(generator.cachedAssetValid(entry,{...request,text:'약국'},folder),false);
    assert.equal(generator.cachedAssetValid(entry,{...request,voice_id:'another'},folder),false);
    fs.writeFileSync(path.join(folder,entry.file),'corrupted');
    assert.equal(generator.cachedAssetValid(entry,request,folder),false);
  } finally {fs.rmSync(folder,{recursive:true});}
});

test('SDK가 audio/mpeg를 WAV로 표기해도 실제 MP3 바이트를 올바르게 검증',()=>{
  assert.equal(typeof generator.isMp3,'function','MP3 byte validation must exist');
  const mp3=Buffer.alloc(200);mp3.write('ID3');
  assert.equal(generator.isMp3(mp3),true);
  const wave=Buffer.alloc(200);wave.write('RIFF');
  assert.equal(generator.isMp3(wave),false);
  assert.equal(generator.isMp3(Buffer.from('error')),false);
});
