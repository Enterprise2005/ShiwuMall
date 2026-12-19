import test from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
function setup(page, names, env) {
 const source=readFileSync(new URL('../src/pages/'+page+'.vue',import.meta.url),'utf8').split('<script setup>')[1].split('</script>')[0].replace(/^import .*$/gm,'').replace(/onMounted\([\s\S]*$/,'')
 return new Function(...Object.keys(env),source+';return {'+names+'}')( ...Object.values(env))
}
const ref=value=>({value}),computed=fn=>({get value(){return fn()}})
test('catalog ignores an older sort response',async()=>{
 const pending=[]
 const s=setup('Shop','load,products,sort,loading',{ref,computed,useRoute:()=>({query:{},path:'/'}),useRouter:()=>({}),request:()=>new Promise(resolve=>pending.push(resolve))})
 const first=s.load();s.sort.value='price_desc';const second=s.load();pending[1]([{id:2}]);await second;pending[0]([{id:1}]);await first
 assert.equal(s.products.value[0].id,2);assert.equal(s.loading.value,false)
})
test('checkout ignores quotes for an edited basket and never reloads cart',async()=>{
 let finish;const calls=[]
 const s=setup('Commerce','checkout,items,addressId,quote',{ref,computed,watch:()=>{},useRoute:()=>({path:'/cart'}),statusLabels:{},checkoutItems:items=>items.map(i=>({...i})),cartIssue:()=>'',request:(path)=>{calls.push(path);return new Promise(resolve=>finish=resolve)}})
 s.items.value=[{skuId:1,quantity:1}];s.addressId.value=1;const pending=s.checkout();s.items.value[0].quantity=2;finish({total:10});await pending
 assert.equal(s.quote.value,null);assert.deepEqual(calls,['/checkout'])
})

test('cart reload keeps chosen address and falls back when removed',async()=>{
 let addresses=[{id:1,is_default:true},{id:2}]
 const s=setup('Commerce','load,addressId',{ref,computed,watch:()=>{},useRoute:()=>({path:'/cart'}),statusLabels:{},request:async path=>path==='/addresses'?addresses:[],cartIssue:()=>''})
 s.addressId.value=2;await s.load();assert.equal(s.addressId.value,2)
 addresses=[{id:1,is_default:true}];await s.load();assert.equal(s.addressId.value,1)
})

test('order retries keep their key while changed basket or address gets a new key',async()=>{
 const orders=[]
 const s=setup('Commerce','create,items,addressId,quote',{ref,computed,watch:()=>{},useRoute:()=>({path:'/cart'}),statusLabels:{},checkoutItems:items=>items.map(i=>({...i})),cartIssue:()=>'',request:async(path,options)=>{assert.equal(path,'/orders');orders.push(options.body);throw Error('response lost')}})
 s.items.value=[{skuId:1,quantity:1}];s.addressId.value=1;s.quote.value={total:10}
 await s.create();await s.create();assert.equal(orders[0].idempotencyKey,orders[1].idempotencyKey)
 s.items.value[0].quantity=2;s.quote.value={total:20};await s.create();assert.notEqual(orders[1].idempotencyKey,orders[2].idempotencyKey)
 s.addressId.value=2;s.quote.value={total:20};await s.create();assert.notEqual(orders[2].idempotencyKey,orders[3].idempotencyKey)
})

test('price conflict invalidates quote and changed confirmed total uses a new order key',async()=>{
 const orders=[];const s=setup('Commerce','create,items,addressId,quote,error',{ref,computed,watch:()=>{},useRoute:()=>({path:'/cart'}),statusLabels:{},checkoutItems:items=>items.map(i=>({skuId:i.sku_id??i.skuId,quantity:i.quantity})),cartIssue:()=>'',request:async(path,options)=>{if(path==='/cart')return [{sku_id:1,quantity:1,price:20}];if(path==='/addresses')return [{id:1}];orders.push(options.body);if(orders.length===1)throw Object.assign(Error('price changed'),{code:'PRICE_CHANGED'});throw Error('response lost')}})
 s.items.value=[{skuId:1,quantity:1}];s.addressId.value=1;s.quote.value={total:10};await s.create();assert.equal(orders[0].expectedTotal,10);assert.equal(s.quote.value,null)
 s.quote.value={total:20};await s.create();await s.create();assert.equal(orders[1].expectedTotal,20);assert.notEqual(orders[0].idempotencyKey,orders[1].idempotencyKey);assert.equal(orders[1].idempotencyKey,orders[2].idempotencyKey)
})

test('failed next page keeps the page number paired with its existing rows',async()=>{
 let fail=false
 const s=setup('Shop','load,products,page,error',{ref,computed,useRoute:()=>({query:{},path:'/'}),useRouter:()=>({}),request:async()=>{if(fail)throw Error('offline');return [{id:1}]}})
 await s.load();s.page.value=2;fail=true;await s.load()
 assert.equal(s.page.value,1);assert.deepEqual(s.products.value,[{id:1}]);assert.equal(s.error.value,'offline')
})

test('failed orders page keeps the last successful page and records',async()=>{
 let fail=false;const s=setup('Commerce','load,items,page,error',{ref,computed,watch:()=>{},useRoute:()=>({path:'/orders'}),statusLabels:{},cartIssue:()=>'',request:async path=>{if(path.startsWith('/orders')){if(fail)throw Error('offline');return {items:[{id:11}],total:30}}return []}})
 s.page.value=2;await s.load();s.page.value=3;fail=true;await s.load()
 assert.equal(s.page.value,2);assert.deepEqual(s.items.value.map(i=>i.id),[11]);assert.equal(s.error.value,'offline')
})
test('orders page success survives ancillary aftersales failure',async()=>{
 const s=setup('Commerce','load,items,page',{ref,computed,watch:()=>{},useRoute:()=>({path:'/orders'}),statusLabels:{},cartIssue:()=>'',request:async path=>{if(path.startsWith('/orders'))return {items:[{id:21}],total:30};throw Error('ancillary offline')}})
 s.page.value=3;await s.load();assert.equal(s.page.value,3);assert.deepEqual(s.items.value.map(i=>i.id),[21])
})

test('older cart address response cannot replace newer reload addresses and selection',async()=>{
 const pending=[];const s=setup('Commerce','load,addresses,addressId',{ref,computed,watch:()=>{},useRoute:()=>({path:'/cart'}),statusLabels:{},cartIssue:()=>'',request:path=>path==='/cart'?Promise.resolve([]):new Promise(resolve=>pending.push(resolve))})
 const old=s.load();await Promise.resolve();const current=s.load();await Promise.resolve();pending[1]([{id:2,is_default:true}]);await current;pending[0]([{id:1,is_default:true}]);await old
 assert.deepEqual(s.addresses.value,[{id:2,is_default:true}]);assert.equal(s.addressId.value,2)
})

test('a changed delivery address or item quote requires new confirmation',async()=>{
 let body
 const s=setup('Commerce','create,items,addressId,quote,error',{ref,computed,watch:()=>{},useRoute:()=>({path:'/cart'}),statusLabels:{},checkoutItems:()=>[{skuId:1,quantity:1}],request:async(path,options)=>{
  if(path==='/orders'){body=options.body;throw Object.assign(Error('changed'),{code:'QUOTE_CHANGED'})}
  if(path==='/addresses')return [{id:1,detail:'updated'}]
  return [{sku_id:1,quantity:1}]
 }})
 s.items.value=[{sku_id:1,quantity:1}]
 s.addressId.value=1
 s.quote.value={total:19,quoteFingerprint:'confirmed'}
 await s.create()
 assert.equal(body.quoteFingerprint,'confirmed')
 assert.equal(s.quote.value,null)
 assert.equal(s.error.value,'changed')
})

test('catalog uses the server next-page flag and restores the last successful sort on errors',async()=>{
 let next=true,offline=false
 const s=setup('Shop','load,products,page,sort,hasNext,error',{ref,computed,useRoute:()=>({query:{},path:'/catalog'}),useRouter:()=>({}),request:async path=>{
  assert.match(path,/includeHasNext=true/)
  if(offline)throw Error('offline')
  return {items:Array.from({length:24},(_,id)=>({id})),hasNext:next}
 }})
 await s.load()
 assert.equal(s.hasNext.value,true)
 s.page.value=2
 next=false
 await s.load()
 assert.equal(s.hasNext.value,false)
 offline=true
 s.sort.value='price_desc'
 s.page.value=1
 await s.load()
 assert.equal(s.page.value,2)
 assert.equal(s.sort.value,'default')
 assert.equal(s.hasNext.value,false)
 assert.equal(s.error.value,'offline')
})
