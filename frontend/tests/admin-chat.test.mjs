import test from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
const ref=value=>({value}),computed=fn=>({get value(){return fn()}})
function setup(page,names,request){
 const source=readFileSync(new URL('../src/pages/'+page+'.vue',import.meta.url),'utf8').split('<script setup>')[1].split('</script>')[0].replace(/^import .*$/gm,'').replace(/^onMounted.*$/gm,'')
 return new Function('ref','computed','onMounted','useRoute','request','confirm','window',source+';return {'+names+'}')(ref,computed,()=>{},()=>({params:{section:'catalog'}}),request,()=>true,{confirm:()=>true})
}
test('chat serializes history, sending and deletion and preserves the next draft',async()=>{
 const calls=[],pending=[]
 const s=setup('Chat','load,send,clear,message,messages,busy',(...args)=>{calls.push(args);return new Promise(resolve=>pending.push(resolve))})
 const loading=s.load();s.message.value='first';await s.send();await s.clear();assert.equal(calls.length,1)
 pending.shift()([]);await loading
 const sending=s.send();s.message.value='next';await s.clear();assert.equal(calls.length,2)
 pending.shift()({answer:'reply'});await sending;assert.equal(s.message.value,'next');assert.equal(s.messages.value.length,2)
 const clearing=s.clear();await s.send();await s.clear();assert.equal(calls.length,3)
 pending.shift()({});await clearing;assert.deepEqual(s.messages.value,[]);assert.equal(s.busy.value,false)
})
test('failed chat loading releases the lock for retry',async()=>{
 let fail=true
 const s=setup('Chat','load,busy,error,messages',async()=>{if(fail)throw Error('offline');return [{content:'history'}]})
 await s.load();assert.equal(s.busy.value,false);assert.equal(s.error.value,'offline')
 fail=false;await s.load();assert.equal(s.error.value,'');assert.equal(s.messages.value.length,1)
})
test('admin detail refresh and failed SKU saving preserve unsaved product and SKU fields',async()=>{
 const product={id:1,name:'saved',category_id:2,skus:[]}
 const s=setup('Admin','openProduct,refreshDetail,saveSku,form,sku,detail,error',async(path,options)=>{if(options)throw Error('invalid SKU');return path.includes('inventory-audit')?[]:{...product}})
 await s.openProduct(product);s.form.value.name='draft';s.sku.value.name='draft SKU'
 await s.refreshDetail();assert.equal(s.form.value.name,'draft')
 await s.saveSku();assert.equal(s.form.value.name,'draft');assert.equal(s.sku.value.name,'draft SKU');assert.equal(s.error.value,'invalid SKU')
})

test('admin image previews use authenticated admin endpoint',()=>{assert.ok(readFileSync(new URL('../src/pages/Admin.vue',import.meta.url),'utf8').includes("'/api/admin/catalog/images/'+image.id"))})

test('admin ignores stale product, inventory and error responses after selecting another product',async()=>{
 const pending=[]
 const s=setup('Admin','openProduct,detail,form,inventory,error',path=>new Promise((resolve,reject)=>pending.push({path,resolve,reject})))
 const a=s.openProduct({id:1,name:'A'}),b=s.openProduct({id:2,name:'B'})
 pending[1].resolve({id:2,name:'B'});await Promise.resolve();pending[2].resolve(['B audit']);await b
 pending[0].resolve({id:1,name:'A'});await a
 assert.equal(s.detail.value.id,2);assert.equal(s.form.value.name,'B');assert.deepEqual(s.inventory.value,['B audit'])
 const old=s.openProduct({id:1,name:'A'});pending[3].resolve({id:1,name:'A'});await Promise.resolve()
 const current=s.openProduct({id:2,name:'B'});pending[5].resolve({id:2,name:'B'});await Promise.resolve();pending[6].resolve(['new B audit']);await current
 pending[4].resolve(['old A audit']);await old;assert.deepEqual(s.inventory.value,['new B audit'])
 const failing=s.openProduct({id:1,name:'A'});const selected=s.openProduct({id:2,name:'B'})
 pending[7].reject(Error('stale failure'));await failing;assert.equal(s.error.value,'')
 pending[8].resolve({id:2,name:'B'});await Promise.resolve();pending[9].resolve([]);await selected
})

test('admin newest refresh wins when the same product is refreshed twice',async()=>{
 const pending=[];const s=setup('Admin','refreshDetail,detail,inventory',path=>new Promise(resolve=>pending.push({path,resolve})))
 s.detail.value={id:1};const old=s.refreshDetail(),current=s.refreshDetail()
 pending[1].resolve({id:1,name:'fresh',skus:[{stock:20}]});await Promise.resolve();pending[2].resolve(['fresh audit']);await current
 pending[0].resolve({id:1,name:'stale',skus:[{stock:10}]});await Promise.resolve()
 for(const p of pending.slice(3))p.resolve(['stale audit']);await old
 assert.equal(s.detail.value.name,'fresh');assert.deepEqual(s.inventory.value,['fresh audit'])
})

test('older same-product audit and errors cannot overwrite a newer refresh',async()=>{
 for(const fail of [false,true]){
  const pending=[];const s=setup('Admin','refreshDetail,detail,inventory,error',path=>new Promise((resolve,reject)=>pending.push({path,resolve,reject})));s.detail.value={id:1}
  const old=s.refreshDetail();pending[0].resolve({id:1});await Promise.resolve()
  const current=s.refreshDetail();pending[2].resolve({id:1});await Promise.resolve();pending[3].resolve(['fresh']);await current
  if(fail)pending[1].reject(Error('stale error'));else pending[1].resolve(['stale']);await old
  assert.deepEqual(s.inventory.value,['fresh']);assert.equal(s.error.value,'')
 }
})

test('explicit zero budget is different from leaving the guide budget blank',async()=>{
 const sent=[]
 const s=setup('Chat','send,budget,message',async (_,options)=>{sent.push(options.body.budget);return {answer:'ok'}})
 for(const amount of [0,'',12.5]){
  s.message.value='推荐商品'
  s.budget.value=amount
  await s.send()
 }
 assert.deepEqual(sent,[0,null,12.5])
})

test('changing product clears obsolete inventory even if the new detail fails',async()=>{
 const s=setup('Admin','openProduct,inventory,detail,error',async path=>{
  if(path.endsWith('/2'))throw Error('offline')
  return path.includes('inventory-audit')?[{sku_id:11}]:{id:1}
 })
 await s.openProduct({id:1})
 assert.equal(s.inventory.value.length,1)
 await s.openProduct({id:2})
 assert.deepEqual(s.inventory.value,[])
 assert.equal(s.error.value,'offline')
})

test('inventory refresh is scoped to the selected product and clears stale adjustments on failure',async()=>{
 let fail=false
 const paths=[]
 const s=setup('Admin','openProduct,refreshDetail,inventory,error',async path=>{
  if(path.includes('inventory-audit')){
   paths.push(path)
   if(fail)throw Error('inventory offline')
   return [{sku_id:9}]
  }
  return {id:17}
 })
 await s.openProduct({id:17})
 assert.deepEqual(paths,['/admin/catalog/inventory-audit?productId=17'])
 assert.equal(s.inventory.value.length,1)
 fail=true
 await s.refreshDetail()
 assert.deepEqual(s.inventory.value,[])
 assert.equal(s.error.value,'inventory offline')
})

test('chat category errors can be retried independently of messages',async()=>{
 let failed=true
 const s=setup('Chat','loadCategories,categoryError,categories,messages',async path=>{
  assert.equal(path,'/categories')
  if(failed)throw Error('offline')
  return [{id:7,name:'test'}]
 })
 s.messages.value=[{content:'keep'}]
 await s.loadCategories()
 assert.ok(s.categoryError.value)
 failed=false
 await s.loadCategories()
 assert.equal(s.categoryError.value,'')
 assert.equal(s.categories.value[0].id,7)
 assert.equal(s.messages.value[0].content,'keep')
})
test('a cleared conversation conflict discards stale bubbles but preserves the unsent text',async()=>{
 const s=setup('Chat','send,message,messages,error',async()=>{throw Object.assign(Error('cleared'),{code:'CHAT_CLEARED'})})
 s.message.value='draft'
 s.messages.value=[{content:'old'}]
 await s.send()
 assert.deepEqual(s.messages.value,[])
 assert.equal(s.message.value,'draft')
 assert.equal(s.error.value,'cleared')
})
test('chat keeps the same 30-message window as history after sending',async()=>{
 const s=setup('Chat','send,message,messages',async()=>({answer:'new'}))
 s.messages.value=Array.from({length:30},(_,i)=>({content:i}))
 s.message.value='next'
 await s.send()
 assert.equal(s.messages.value.length,30)
 assert.equal(s.messages.value[0].content,2)
 assert.equal(s.messages.value.at(-1).content,'new')
})
