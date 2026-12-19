import test from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
function setup(){
 let finish,fail
 const source=readFileSync(new URL('../src/pages/Commerce.vue',import.meta.url),'utf8').split('<script setup>')[1].split('</script>')[0].replace(/^import .*$/gm,'').replace(/^onMounted.*$/gm,'')
 const state=new Function('ref','computed','watch','useRoute','request','statusLabels',source+';return {run,message,items,reviewForm,afterForm,returnForm,error,busy,submitReview,submitAfter,submitReturn}') (value=>({value}),fn=>({get value(){return fn()}}),()=>{},()=>({path:'/orders'}),(path,options)=>options?new Promise((resolve,reject)=>{finish=resolve;fail=reject}):Promise.resolve(path.startsWith('/orders?')?{items:[{id:1},{id:2}],total:2}:path.includes('return-address')?{}:[]),{})
 return {...state,finish:(data={id:1})=>finish(data),fail:()=>fail(Error('offline'))}
}
for(const [field,submit,value] of [['reviewForm','submitReview',{orderId:1,content:'first'}],['afterForm','submitAfter',{orderId:1,reason:'first'}],['returnForm','submitReturn',{id:1,carrier:'a',trackingNo:'123'}]]){
 test(field+' preserves replaced and edited drafts and clears unchanged success',async()=>{
  const s=setup();s[field].value={...value};let saving=s[submit]();const replacement={...value,orderId:2};s[field].value=replacement;s.finish();await saving;assert.equal(s[field].value,replacement)
  saving=s[submit]();s[field].value.extra='edited';s.finish();await saving;assert.equal(s[field].value.extra,'edited')
  saving=s[submit]();s.fail();await saving;assert.ok(s[field].value)
  saving=s[submit]();s.finish();await saving;assert.equal(s[field].value,null)
 })
}
test('cart quantity and removal controls disable while busy',()=>{const source=readFileSync(new URL('../src/pages/Commerce.vue',import.meta.url),'utf8');assert.match(source,/<input[^>]*v-model.number="i.quantity"[^>]*:disabled="busy"/);assert.match(source,/<button[^>]*:disabled="busy"[^>]*@click="run\('\/cart',\{skuId:i.sku_id,quantity:0\}\)"/)})

test('payment distinguishes expired closure from successful payment and reloads orders',async()=>{
 for(const status of ['CLOSED','PAID']){
  const s=setup()
  const saving=s.run('/orders/1/pay',{})
  s.finish({status})
  await saving
  assert.equal(s.message.value,status==='CLOSED'?'订单已超时关闭，未扣款':'操作成功')
  assert.equal(s.items.value.length,2)
 }
})

test('blank carrier or tracking cannot mark an order returned',()=>{
 for(const [carrier,trackingNo] of [['  ','123'],['Post','   ']]){
  const s=setup()
  s.returnForm.value={id:1,carrier,trackingNo}
  s.submitReturn()
  assert.equal(s.busy.value,false)
  assert.match(s.error.value,/物流/)
 }
})
