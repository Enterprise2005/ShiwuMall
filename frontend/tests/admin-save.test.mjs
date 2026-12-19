import test from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
function setup(section,request,ready=true){const source=readFileSync(new URL('../src/pages/Admin.vue',import.meta.url),'utf8').split('<script setup>')[1].split('</script>')[0].replace(/^import .*$/gm,'').replace(/^onMounted.*$/gm,'');const state=new Function('ref','computed','useRoute','request',source+';return {load,form,save,run,error,message,sku,detail,saveSku,configReady,editRow,newForm,loadReturnAddress,saveReturnAddress,returnAddress,inventory}') (value=>({value}),fn=>({get value(){return fn()}}),()=>({params:{section}}),request);state.configReady.value=ready;return state}
test('new catalog save clears unchanged draft',async()=>{const s=setup('catalog',async()=>[]);s.form.value={name:'new'};await s.save();assert.equal(s.form.value.name,'')})
test('testing saved AI connection preserves configuration draft without fetching it',async()=>{const calls=[];const s=setup('ai-config',async path=>{calls.push(path);return {model:'saved'}});s.form.value={model:'draft',apiKey:'secret'};await s.run('/admin/ai-config/test',{});assert.equal(s.form.value.model,'draft');assert.deepEqual(calls,['/admin/ai-config/test'])})
for(const section of ['categories','knowledge'])test(section+' successful new save clears draft',async()=>{const s=setup(section,async()=>[]);s.form.value={name:'new',title:'new'};await s.save();assert.equal(s.form.value.name,'')})
test('failed and existing record saves preserve forms',async()=>{const failed=setup('catalog',async()=>{throw Error('offline')});failed.form.value={name:'draft'};await failed.save();assert.equal(failed.form.value.name,'draft');const edited=setup('catalog',async()=>[]);edited.form.value={id:1,name:'edited'};await edited.save();assert.equal(edited.form.value.id,1)})
for(const section of ['catalog','ai-config'])test(section+' pending save snapshots request and preserves later edits',async()=>{let finish,body;const s=setup(section,async(path,options)=>{if(!options)return section==='ai-config'?{model:'saved'}:[];body=options.body;return new Promise(resolve=>finish=resolve)});s.form.value={name:'original',model:'original',apiKey:'secret'};const saving=s.save();s.form.value.model='later';assert.equal(body.model,'original');finish(null);await saving;assert.equal(s.form.value.model,'later');assert.equal(s.form.value.apiKey,'secret')})
test('unchanged saved AI configuration clears its key',async()=>{const s=setup('ai-config',async()=>({model:'saved',keyMask:'***'}));s.form.value={model:'draft',apiKey:'secret'};await s.save();assert.equal(s.form.value.model,'saved');assert.equal(s.form.value.apiKey,'')})

test('SKU creation clears unchanged draft while failed and existing SKU saves preserve it',async()=>{
 for(const mode of ['new','failed','existing']){const s=setup('catalog',async(path,options)=>{if(options&&mode==='failed')throw Error('offline');return path.includes('inventory-audit')?[]:{id:1}});s.detail.value={id:1};s.sku.value={name:'draft',...(mode==='existing'?{id:2}:{})};await s.saveSku();assert.equal(s.sku.value.name,mode==='new'?'':'draft')}
})
for(const mode of ['edit','switch','replace'])test('pending SKU save preserves '+mode+' draft',async()=>{
 let finish;const s=setup('catalog',async(path,options)=>options?new Promise(resolve=>finish=resolve):path.includes('inventory-audit')?[]:{id:1});s.detail.value={id:1};s.sku.value={name:'original'};const saving=s.saveSku();if(mode==='edit')s.sku.value.name='changed';if(mode==='switch')s.detail.value={id:2};if(mode==='replace')s.sku.value={name:'replacement'};finish(null);await saving;assert.equal(s.sku.value.name,mode==='edit'?'changed':mode==='replace'?'replacement':'original');if(mode==='switch')assert.equal(s.detail.value.id,2)
})

test('slow AI configuration load preserves edited fields and fills untouched settings',async()=>{
 let finish;const s=setup('ai-config',()=>new Promise(resolve=>finish=resolve));const loading=s.load();s.form.value.baseUrl='https://draft.example';s.form.value.apiKey='draft-key';finish({baseUrl:'https://saved.example',model:'saved-model',enabled:true,keyMask:'masked'});await loading
 assert.equal(s.form.value.baseUrl,'https://draft.example');assert.equal(s.form.value.apiKey,'draft-key');assert.equal(s.form.value.model,'saved-model');assert.equal(s.form.value.enabled,true);assert.equal(s.form.value.keyMask,'masked')
})


test('AI settings cannot save or test before initial configuration has loaded',async()=>{
 const calls=[];const s=setup('ai-config',async(...args)=>{calls.push(args);return {}},false)
 await s.save();await s.run('/admin/ai-config/test',{});assert.equal(calls.length,0)
})

test('failed initial AI config load keeps actions blocked until a successful retry',async()=>{
 let fail=true;const calls=[];const s=setup('ai-config',async(path,options)=>{calls.push({path,options});if(!options&&fail)throw Error('offline');return {baseUrl:'https://saved.example',model:'saved',enabled:true}},false)
 await s.load();assert.equal(s.configReady.value,false);await s.save();assert.equal(calls.length,1)
 fail=false;await s.load();assert.equal(s.configReady.value,true);await s.run('/admin/ai-config/test',{});assert.equal(calls.at(-1).path,'/admin/ai-config/test')
})

test('failed SKU save does not refresh product details or overwrite its error',async()=>{const calls=[];const s=setup('catalog',async(path,options)=>{calls.push({path,options});throw Error(options?'sku save failed':'refresh failed')});s.detail.value={id:1};s.sku.value={name:'draft'};await s.saveSku();assert.equal(calls.length,1);assert.equal(s.error.value,'sku save failed')})

test('a failed new admin operation cannot retain an old success notice',async()=>{const s=setup('catalog',async()=>{throw Error('new failure')});s.message.value='操作成功';await s.save();assert.equal(s.message.value,'');assert.equal(s.error.value,'new failure')})
test('a committed AI update clears the submitted key even if reloading fails',async()=>{
 const s=setup('ai-config',async(path,options)=>{if(!options)throw Error('offline');return null})
 s.form.value={apiKey:'submitted',model:'test'}
 await s.save()
 assert.equal(s.form.value.apiKey,'')
 assert.match(s.message.value,/已保存/)
 assert.match(s.error.value,/刷新/)
})

test('a reload started before saving cannot roll back an updated config',async()=>{
 let release,reads=0
 const s=setup('ai-config',async(path,options)=>{
  if(options)return null
  if(++reads===1)return new Promise(resolve=>release=resolve)
  return {model:'new',keyMask:'masked'}
 })
 s.form.value={model:'new',apiKey:'submitted'}
 const pending=s.load()
 await s.save()
 release({model:'old'})
 await pending
 assert.equal(s.form.value.model,'new')
 assert.equal(s.form.value.apiKey,'')
})

test('editing a replacement key while the saved settings reload keeps the new draft',async()=>{
 let release
 const s=setup('ai-config',async(path,options)=>options?null:new Promise(resolve=>release=resolve))
 s.form.value={apiKey:'submitted',model:'test'}
 const pending=s.save()
 await new Promise(resolve=>setImmediate(resolve))
 assert.equal(s.form.value.apiKey,'')
 s.form.value.apiKey='replacement'
 release({model:'test',keyMask:'masked'})
 await pending
 assert.equal(s.form.value.apiKey,'replacement')
})

test('switching catalog drafts drops the previous product and its stock history',()=>{
 const s=setup('catalog',async()=>[])
 s.detail.value={id:1}
 s.inventory.value=[{sku_id:3}]
 s.editRow({id:2,category_id:8})
 assert.equal(s.detail.value,null)
 assert.equal(s.form.value.categoryId,8)
 assert.deepEqual(s.inventory.value,[])
 s.detail.value={id:2}
 s.newForm()
 assert.equal(s.detail.value,null)
})
test('slow return address cannot replace a draft or a completed save',async()=>{
 for(const save of [false,true]){
  let finish
  const s=setup('aftersales',async (url,options)=>{
   if(options||url.includes('aftersales'))return []
   return new Promise(resolve=>finish=resolve)
  })
  const loading=s.loadReturnAddress()
  s.returnAddress.value='new destination'
  if(save)await s.saveReturnAddress()
  finish({return_address:'old destination'})
  await loading
  assert.equal(s.returnAddress.value,'new destination')
 }
})
