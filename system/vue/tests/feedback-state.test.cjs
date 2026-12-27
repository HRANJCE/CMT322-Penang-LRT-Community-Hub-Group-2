const fs = require('node:fs'), vm = require('node:vm'), assert = require('node:assert/strict');
const test = require('node:test');
const source = filename => fs.readFileSync(filename, 'utf8').split('<script setup>')[1].split('</script>')[0].replace(/^import .*;\s*$/gm, '');
const deferred = () => { let resolve; const promise = new Promise(r => { resolve = r; }); return {resolve,promise}; };
const ref = value => ({value});
function run(filename, names, external) {
  const ctx = vm.createContext({
    ref, reactive: value => value, computed: fn => ({ get value(){ return fn(); } }),
    watch(){}, onMounted(){}, onBeforeUnmount(){}, onUnmounted(){}, onScopeDispose(){}, useSmartRefresh(){},
    t: x=>x, enumLabel:x=>x, language:{locale:'en'}, useRoute:()=>({query:{}}),
    getSessionUser:()=>({role:'USER',token:'test',id:1}), ElMessage:{error(){},warning(){},success(){}},
    useRouter:()=>({push(){}}), useFeedbackTranslations:()=>({entry(){}}),
    submittedAttachmentIds(files, failures){ if(failures.length)throw Error('failed images'); return files.map(f=>f.response.id); },
    window:{scrollTo(){}}, AbortController, ...external
  });
  vm.runInContext(source(filename)+'\nglobalThis.exposed={'+names.join(',')+'};',ctx);
  return ctx.exposed;
}
test('Feedback validation cannot skip a step or send twice on rapid clicks', async()=>{
  let sent =0;
  const d=run('src/views/front/Feedback.vue',['formRef','currentStep','saving','imageFailures','nextStep','submit'],{
    request:{post:async()=>{sent++;return {code:'200',data:{id:1}};}}
  });
  const step=deferred();d.formRef.value={validateField:()=>step.promise};
  const a=d.nextStep(),b=d.nextStep();step.resolve(true);await Promise.all([a,b]);
  assert.equal(d.currentStep.value,1);
  d.formRef.value={validateField:async()=>true};d.imageFailures.value=[{key:'evidence'}];
  await d.nextStep();assert.equal(d.currentStep.value,1);
  d.imageFailures.value=[];await d.nextStep();assert.equal(d.currentStep.value,2);
  const submit=deferred();d.formRef.value={validate:()=>submit.promise};
  const c=d.submit(),e=d.submit();submit.resolve(true);await Promise.all([c,e]);
  assert.equal(sent,1);assert.equal(d.saving.value,false);
});
test('Case history responses cannot overwrite a more recent selection', async()=>{
  const a=deferred(),b=deferred();
  const d=run('src/views/front/MyFeedback.vue',['open','history','selected','reply','replyImages','imageFailures','sendReply','confirmCase'],{
    request:{get:url=>url.endsWith('/1')?a.promise:b.promise,put:async()=>{throw Error('must not submit');}}
  });
  const first=d.open({id:1}),second=d.open({id:2,status:'RESOLVED'});
  b.resolve({code:'200',data:[{id:22}]});await second;
  a.resolve({code:'200',data:[{id:11}]});await first;
  assert.equal(d.history.value[0].id,22);
  d.imageFailures.value=[{key:'failed'}];d.reply.value='Unsent reply';
  await d.sendReply();await d.confirmCase();
  await d.open({id:3});assert.equal(d.selected.value.id,2);
});
