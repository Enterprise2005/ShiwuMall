import test from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
function setup(request){const source=readFileSync(new URL('../src/pages/Commerce.vue',import.meta.url),'utf8').split('<script setup>')[1].split('</script>')[0].replace(/^import .*$/gm,'').replace(/^onMounted.*$/gm,'');return new Function('ref','computed','watch','useRoute','request','statusLabels',source+';return {load,reload,apply,afterForm,hasActiveSale,items,aftersales,returnAddress,error,busy,detailOrder}')(value=>({value}),fn=>({get value(){return fn()}}),()=>{},()=>({path:'/orders'}),request,{})}
test('one failed order keeps other details and does not skip aftersales',async()=>{let fail=true;const calls=[];const s=setup(async path=>{calls.push(path);if(path.startsWith('/orders?'))return [{id:1,status:'COMPLETED'},{id:2,status:'PAID'}];if(path==='/orders/1'){if(fail)throw Error('offline');return {id:1,status:'COMPLETED',items:[{sku_id:11}]}}if(path==='/orders/2')return {id:2,items:[{sku_id:22}]};if(path==='/aftersales')return [{id:3}];return {return_address:'Return Street'}});await s.load();await s.detailOrder(s.items.value[0]);await s.detailOrder(s.items.value[1]);assert.ok(s.items.value[0].detailError);assert.deepEqual(s.items.value[1].items,[{sku_id:22}]);assert.deepEqual(s.aftersales.value,[{id:3}]);assert.equal(s.returnAddress.value,'Return Street');assert.ok(calls.includes('/aftersales'));fail=false;await s.detailOrder(s.items.value[0],true);assert.equal(s.error.value,'');assert.equal(s.items.value[0].detailError,'');assert.equal(s.items.value[0].items[0].sku_id,11);assert.equal(s.busy.value,false)})
test('aftersales failure does not discard successful order details',async()=>{const s=setup(async path=>{if(path.startsWith('/orders?'))return [{id:1}];if(path==='/orders/1')return {id:1,items:[{sku_id:11}]};if(path==='/aftersales')throw Error('offline');return {return_address:'Return Street'}});await s.load();await s.detailOrder(s.items.value[0]);assert.equal(s.items.value[0].items[0].sku_id,11);assert.match(s.error.value,/售后记录/);assert.equal(s.returnAddress.value,'Return Street')})

test('active aftersales block new requests on their own order until revoked or rejected',()=>{
 const s=setup(async()=>[])
 const order={id:11,status:'SHIPPED'}
 for(const status of ['REQUESTED','RETURN_REQUIRED','RETURNED']){
  s.aftersales.value=[{order_id:11,status}]
  s.apply(order)
  assert.equal(s.afterForm.value,null)
  assert.equal(s.hasActiveSale({id:12}),false)
 }
 for(const status of ['REVOKED','REJECTED']){
  s.aftersales.value=[{order_id:11,status}]
  s.apply(order)
  assert.equal(s.afterForm.value.orderId,11)
  s.afterForm.value=null
 }
})
