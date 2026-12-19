import test from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
const source=readFileSync(new URL('../src/pages/Admin.vue',import.meta.url),'utf8').split('<script setup>')[1].split('</script>')[0].replace(/^import .*$/gm,'').replace(/^onMounted.*$/gm,'')
function setup(request,prompt=()=>null,confirm=()=>true){return new Function('ref','computed','useRoute','request','prompt','window',source+';return {run,error,message,openProduct,removeImage,adjust,orderImage,upload,busy,ship,shipForm,submitShip,detail}')(value=>({value}),()=>{},()=>({params:{section:'orders'}}),request,prompt,{confirm})}
test('image sorting ignores cancelled, blank and fractional input',async()=>{for(const input of [null,'','  ','1.5','2147483648']){let calls=0;const s=setup(async()=>{calls++;return []},()=>input);s.orderImage({id:1});await Promise.resolve();assert.equal(calls,0)}})
test('upload does not start while another operation is busy',async()=>{let calls=0;const s=setup(async()=>{calls++});s.busy.value=true;s.detail.value={id:1};await s.upload({target:{files:[new Blob(['image'])],value:'image'}});assert.equal(calls,0);assert.equal(s.busy.value,true)})
test('shipping response preserves a newly selected order and edited draft',async()=>{for(const switchOrder of [true,false]){let finish;const s=setup((url,options)=>options?new Promise(resolve=>finish=resolve):Promise.resolve([]));s.ship({id:1});s.shipForm.value.tracking='first';const saving=s.submitShip();if(switchOrder)s.ship({id:2});else s.shipForm.value.tracking='edited';finish({});await saving;assert.ok(s.shipForm.value);assert.equal(s.shipForm.value.id,switchOrder?2:1);assert.equal(s.shipForm.value.tracking,switchOrder?'':'edited')}})

test('successful shipping clears the unchanged form',async()=>{const s=setup(async()=>[]);s.ship({id:1});s.shipForm.value.tracking='sent';await s.submitShip();assert.equal(s.shipForm.value,null)})
test('image sorting accepts an integer',async()=>{const calls=[];const s=setup(async(url,options)=>{calls.push({url,options});return url.includes('inventory-audit')?[]:{id:1}},()=> '3');s.detail.value={id:1};s.orderImage({id:7});await new Promise(resolve=>setImmediate(resolve));assert.equal(calls[0].url,'/admin/catalog/images/7/order');assert.deepEqual(calls[0].options.body,{order:3})})

test('image sorting enforces the DTO range including both endpoints',async()=>{
 for(const input of ['-100001','100001']){const calls=[];const s=setup(async(...args)=>{calls.push(args);return []},()=>input);s.detail.value={id:1};s.orderImage({id:7});await new Promise(resolve=>setImmediate(resolve));assert.equal(calls.length,0)}
 for(const order of [-100000,100000]){const calls=[];const s=setup(async(url,options)=>{calls.push({url,options});return []},()=>String(order));s.detail.value={id:1};s.orderImage({id:7});await new Promise(resolve=>setImmediate(resolve));assert.deepEqual(calls[0].options.body,{order})}
})

test('inventory adjustment rejects fractional and out-of-int32 quantities before requesting a reason',async()=>{
 for(const input of ['1.5','Infinity','2147483648','-2147483649']){let prompts=0;const calls=[];const s=setup(async(...args)=>{calls.push(args);return []},()=>{prompts++;return prompts===1?input:'stock count'});s.detail.value={id:1};await s.adjust({id:7});assert.equal(calls.length,0,input);assert.equal(prompts,1,input)}
})

test('inventory adjustment keeps valid positive and negative integer quantities',async()=>{
 for(const delta of [1,-1]){let prompts=0;const calls=[];const s=setup(async(url,options)=>{calls.push({url,options});return []},()=>++prompts===1?String(delta):'stock count');s.detail.value={id:1};await s.adjust({id:7});assert.equal(calls[0].url,'/admin/catalog/skus/7/inventory');assert.deepEqual(calls[0].options.body,{delta,reason:'stock count'})}
})


test('image deletion asks for confirmation only once',async()=>{let confirmations=0;const calls=[];const s=setup(async(url,options)=>{calls.push({url,options});return []},()=>null,()=>{confirmations++;return true});s.detail.value={id:1};await s.removeImage({id:7});await new Promise(resolve=>setImmediate(resolve));assert.equal(confirmations,1);assert.equal(calls.filter(c=>c.options?.method==='DELETE').length,1)})
test('cancelled image deletion never refreshes or sends a delete',async()=>{let confirmations=0;const calls=[];const s=setup(async(...args)=>{calls.push(args);return []},()=>null,()=>{confirmations++;return false});s.detail.value={id:1};await s.removeImage({id:7});await new Promise(resolve=>setImmediate(resolve));assert.equal(confirmations,1);assert.equal(calls.length,0)})

test('failed image deletion keeps its error and does not refresh details',async()=>{const calls=[];const s=setup(async(url,options)=>{calls.push({url,options});throw Error('delete offline')});s.detail.value={id:1};await s.removeImage({id:7});assert.equal(calls.length,1);assert.equal(calls[0].options.method,'DELETE');assert.equal(s.detail.value.id,1);assert.equal(s.error.value,'delete offline')})

test('a busy operation does not ask for another destructive confirmation',async()=>{let confirmations=0;const s=setup(async()=>[],()=>null,()=>{confirmations++;return true});s.detail.value={id:1};s.busy.value=true;await s.removeImage({id:7});assert.equal(confirmations,0)})

test('failed image sorting preserves error without refreshing details',async()=>{const calls=[];const s=setup(async(url,options)=>{calls.push({url,options});throw Error('sort failed')},()=> '3');s.detail.value={id:1};await s.orderImage({id:7});await new Promise(resolve=>setImmediate(resolve));assert.equal(calls.length,1);assert.equal(s.error.value,'sort failed')})
test('failed inventory adjustment does not refresh details',async()=>{let count=0,prompts=0;const s=setup(async()=>{count++;throw Error('inventory failed')},()=>++prompts===1?'1':'reason');s.detail.value={id:1};await s.adjust({id:7});assert.equal(count,1);assert.equal(s.error.value,'inventory failed')})

test('successful upload clears a previous operation error',async()=>{const s=setup(async path=>path.includes('inventory-audit')?[]:{id:1});s.detail.value={id:1};s.error.value='previous failure';await s.upload({target:{files:[new Blob(['fixture'])],value:'fixture'}});assert.equal(s.error.value,'');assert.equal(s.message.value,'图片上传成功')})
test('opening another product clears the previous product error',async()=>{const s=setup(async path=>path.includes('inventory-audit')?[]:{id:2});s.error.value='previous product failed';await s.openProduct({id:2});assert.equal(s.error.value,'')})
for(const action of ['removeImage','orderImage','adjust','upload']){
 test(action+' cannot refresh a different product after a delayed response',async()=>{
  const reads=[]
  let finish
  const s=setup(async(url,options)=>{
   if(options)return new Promise(resolve=>finish=resolve)
   reads.push(url)
   return url.includes('/products/')?{id:2}:[]
  },()=> '1')
  s.detail.value={id:1}
  const pending=s[action](action==='upload'?{target:{files:[new Blob(['fixture'])],value:'fixture'}}:{id:8})
  await s.openProduct({id:2})
  const switched=reads.length
  finish({})
  await pending
  assert.equal(reads.slice(switched).some(path=>path.includes('/products/2')||path.includes('inventory-audit')),false)
  assert.equal(s.detail.value.id,2)
 })
}

for (const [operation, path, body, method, refund] of [
  ['disable user', '/admin/users/7', {enabled:false}, 'PATCH'],
  ['remove category', '/admin/catalog/categories/7', undefined, 'DELETE'],
  ['disable product', '/admin/catalog/products/7', undefined, 'DELETE'],
  ['reject claim', '/admin/commerce/aftersales/7/reject', {reason:'fixture'}, 'POST'],
  ['accept return', '/admin/commerce/aftersales/7/receive', {}, 'POST'],
  ['issue refund', '/admin/commerce/aftersales/7/approve', {}, 'POST', true],
]) {
  test('cancelled admin action sends no request: '+operation, async () => {
    let prompts=0, writes=0
    const state=setup(async()=>{writes++}, undefined, ()=>{prompts++;return false})
    await state.run(path,body,method,refund)
    assert.equal(prompts,1)
    assert.equal(writes,0)
    assert.equal(state.busy.value,false)
    assert.equal(state.message.value,'')
  })
}
