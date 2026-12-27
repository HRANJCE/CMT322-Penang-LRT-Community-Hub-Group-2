const fs=require('fs'), vm=require('vm'), assert=require('node:assert/strict');
const body=fs.readFileSync('src/views/manager/EventAttendance.vue','utf8').split('<script setup>')[1].split('</script>')[0].replace(/^import .*;\s*$/gm,'');
const pass='LRT-PASS:'+'ab'.repeat(32);
let posted=[], tracksStopped=0, timers=[], nextResult, errorMode, mediaRequests=0;
const ctx={
 ref:value=>({value}), useRoute:()=>({query:{}}), getSessionUser:()=>({role:'STAFF'}),
 t:x=>x, useEventTranslations:()=>({eventText:()=>''}), isValidEventPassCode:x=>/^LRT-PASS:[0-9a-f]{64}$/.test(x),
 onMounted:()=>{},onBeforeUnmount:()=>{}, createQrDecoder:()=>({decode:async()=>nextResult}),
 request:{
   get:async()=>({code:'200',data:{list:[],summary:{registeredCount:2,checkedInCount:0,total:0}}}),
   post:async(url,body)=>{posted.push(body);if(errorMode==='network')throw {userMessage:'Gateway timed out'};if(errorMode==='denied')return {code:'400',msg:'Pass belongs to another event'};return {code:'200',data:{name:'Attendee',checkedInAt:'now'}}}
 },
 document:{hidden:false}, window:{isSecureContext:true}, navigator:{mediaDevices:{getUserMedia:async()=>{mediaRequests++;if(errorMode==='permission')throw {name:'NotAllowedError'};return {getTracks:()=>[{stop:()=>tracksStopped++}],getVideoTracks:()=>[{addEventListener:()=>{}}]}}}},
 setTimeout:fn=>{timers.push(fn);return timers.length}, clearTimeout:()=>{}, console,
};
vm.createContext(ctx);
vm.runInContext(body+'\nglobalThis.test={selected,summary,video,cameraVisible,cameraFrames,cameraError,scanNotice,scanResult,manualCode,receipt,cameraActive,openScanner,startCamera,stopCamera,handleDecoded,submitCode,selectEvent,imageBusy,visibilityChanged,loadRoster};',ctx);
const d=ctx.test;
const flush=()=>new Promise(resolve=>setImmediate(resolve));
(async()=>{
 d.selected.value={id:1};d.summary.value={registeredCount:2}; d.video.value={readyState:2,videoWidth:1280,videoHeight:720,currentTime:1,play:async()=>{}};
 d.openScanner();assert.equal(d.cameraVisible.value,true);
 nextResult={raw:'https://example.com',engine:'jsQR'};
 await d.startCamera();await flush();
 assert.equal(d.scanResult.value.raw,'https://example.com');assert.equal(posted.length,0);assert.equal(d.cameraActive.value,true);assert.equal(d.cameraFrames.value,1);
 console.log('PASS ordinary live QR displayed and camera remains active');
 nextResult={raw:pass,engine:'jsQR'};d.video.value.currentTime=2;await timers.shift()();await flush();
 assert.equal(posted.length,1);assert.equal(posted[0].passCode,pass);assert.equal(d.cameraVisible.value,false);assert.equal(tracksStopped,1);assert.equal(d.receipt.value.name,'Attendee');assert.equal(d.scanResult.value.raw,pass);
 console.log('PASS valid QR submitted once and stream released, receipt retained');
 errorMode='network';await d.submitCode(pass);assert.match(d.scanNotice.value,/Gateway timed out/);assert.equal(d.scanResult.value.raw,pass);
 errorMode='denied';await d.submitCode(pass);assert.match(d.scanNotice.value,/Pass belongs to another event/);console.log('PASS network failure and backend rejection retain decoded data');
 errorMode='permission';d.openScanner();await d.startCamera();assert.match(d.cameraError.value,/Camera access denied/);console.log('PASS permission denial message');
 ctx.window.isSecureContext=false;const count=mediaRequests;d.openScanner();await d.startCamera();assert.match(d.cameraError.value,/Browser blocked live camera/);assert.equal(mediaRequests,count);assert.equal(d.cameraVisible.value,true);console.log('PASS HTTP restriction does not trigger photo fallback');
 ctx.window.isSecureContext=true; errorMode=null; nextResult=null;
 d.openScanner(); await d.startCamera(); await flush();
 assert.equal(d.cameraActive.value,true); const before=tracksStopped;
 ctx.document.hidden=true; d.visibilityChanged();
 assert.equal(d.cameraActive.value,false); assert.equal(tracksStopped,before+1);
 assert.match(d.cameraError.value,/Camera paused/);
 assert.equal(d.cameraVisible.value,true);
 console.log('PASS background tab releases camera stream');
})().catch(e=>{console.error(e);process.exit(1)});
