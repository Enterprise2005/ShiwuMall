import test from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
const source=readFileSync(new URL('../src/pages/Commerce.vue',import.meta.url),'utf8').split('<script setup>')[1].split('</script>')[0].replace(/^import .*$/gm,'').replace(/^onMounted.*$/gm,'')
function setup(){let release,navigated=()=>{};const route={path:'/cart',fullPath:'/cart'},location={href:'/cart'};const state=new Function('ref','computed','watch','useRoute','request','statusLabels','checkoutItems','location','crypto',source+';return {items,addressId,quote,create,updateQuantity,busy,error}') (value=>({value}),fn=>({get value(){return fn()}}),(get,callback)=>{if(typeof get==='function')navigated=callback},()=>route,(path,options)=>options?new Promise(resolve=>release=resolve):Promise.resolve([]),{},items=>items.map(i=>({skuId:i.sku_id,quantity:i.quantity})),location,{randomUUID:()=> 'test-key'});state.items.value=[{sku_id:1,quantity:1}];state.addressId.value=1;state.quote.value={total:1};return {...state,location,finish:()=>release({id:1}),navigate:path=>{route.fullPath=path;navigated()}}}
test('order creation does not redirect after leaving the cart',async()=>{const s=setup();const saving=s.create();s.navigate('/guide');s.location.href='/guide';s.finish();await saving;assert.equal(s.location.href,'/guide')})
test('order creation still redirects when the cart remains active',async()=>{const s=setup();const saving=s.create();s.finish();await saving;assert.equal(s.location.href,'/orders')})
test('an obsolete cart visit cannot redirect a later visit to the same URL',async()=>{const s=setup();const saving=s.create();s.navigate('/guide');s.navigate('/cart');s.finish();await saving;assert.equal(s.location.href,'/cart')})

test('typing an invalid quantity never submits a cart mutation',async()=>{
 const s=setup()
 for(const quantity of [0,-1,1.5,100,'']){
  s.updateQuantity({sku_id:1,quantity})
  assert.equal(s.busy.value,false)
  assert.match(s.error.value,/1到99/)
 }
 const saving=s.updateQuantity({sku_id:1,quantity:2})
 assert.equal(s.busy.value,true)
 s.finish()
 await saving
 assert.equal(s.busy.value,false)
})
