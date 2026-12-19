import test from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
function setup(page,names,request,section='orders'){const source=readFileSync(new URL('../src/pages/'+page+'.vue',import.meta.url),'utf8').split('<script setup>')[1].split('</script>')[0].replace(/^import .*$/gm,'').replace(/^onMounted.*$/gm,'');return new Function('ref','computed','watch','useRoute','useRouter','request','statusLabels','account','window',source+';return {'+names+'}')(value=>({value}),fn=>({get value(){return fn()}}),()=>{},()=>({path:'/orders',query:{},params:{section}}),()=>({}),request,{}, {user:{id:1}},{confirm:()=>true})}
test('customer order list is paged and details are requested only when needed with retry',async()=>{const calls=[];let fail=true;const s=setup('Commerce','load,items,detailOrder,page,total,statusFilter,review,reviewForm',async path=>{calls.push(path);if(path.startsWith('/orders?'))return {items:[{id:9}],total:800};if(path==='/orders/9'){if(fail)throw Error('offline');return {id:9,items:[{sku_id:3}]}}return []});s.page.value=51;s.statusFilter.value='COMPLETED';await s.load();assert.match(calls[0],/page=51.*status=COMPLETED/);assert.equal(calls.filter(p=>p==='/orders/9').length,0);await s.detailOrder(s.items.value[0]);assert.equal(s.items.value[0].detailError,'offline');fail=false;await s.review(s.items.value[0]);assert.equal(s.reviewForm.value.skuId,3);assert.equal(s.total.value,800)})
for(const section of ['orders','aftersales'])test('admin '+section+' sends global status and order filters with pagination',async()=>{let url;const s=setup('Admin','load,page,statusFilter,orderIdFilter,total',async path=>{url=path;return {items:[],total:900}},section);s.page.value=27;s.statusFilter.value='REFUNDED';s.orderIdFilter.value='8';await s.load();assert.match(url,/page=27&pageSize=20&status=REFUNDED&orderId=8/);assert.equal(s.total.value,900)})
test('rejecting aftersale submits trimmed explanation without clearing another draft',async()=>{let finish,body;const s=setup('Admin','rejectForm,submitReject',async(path,options)=>{if(!options)return {items:[],total:0};body=options.body;return new Promise(resolve=>finish=resolve)},'aftersales');s.rejectForm.value={id:1,reason:' reason '};const pending=s.submitReject();s.rejectForm.value={id:2,reason:'other'};finish(null);await pending;assert.deepEqual(body,{reason:'reason'});assert.equal(s.rejectForm.value.id,2)})
test('category form preserves parent id and exposes root selection and safe deletion',()=>{const source=readFileSync(new URL('../src/pages/Admin.vue',import.meta.url),'utf8');const state=setup('Admin','form,editRow',async()=>[],'categories')
 for(const [row,parent] of [[{parent_id:7},7],[{parentId:9},9],[{},null]]){
  state.editRow(row)
  assert.equal(state.form.value.parentId,parent)
 }
 assert.ok(source.includes(':value="null">根分类'));assert.ok(source.includes('rows.filter(c=>c.id!==form.id)'));assert.ok(source.includes("run(path()+'/'+r.id,undefined,'DELETE')"))})

test('guide sends explicit category filter',async()=>{let body;const s=setup('Chat','send,categoryId,message',async(path,options)=>{body=options.body;return {answer:'ok',filters:{categoryId:2}}});s.categoryId.value=2;s.message.value='recommend';await s.send();assert.equal(body.categoryId,2)})
test('product purchase appends quantity instead of replacing cart quantity',()=>{const source=readFileSync(new URL('../src/pages/Product.vue',import.meta.url),'utf8');assert.ok(source.includes("request('/cart/add',"))})

test('reloading orders refreshes expanded details only',async()=>{const calls=[];const s=setup('Commerce','load,items,toggleOrder',async path=>{calls.push(path);if(path.startsWith('/orders?'))return {items:[{id:1},{id:2}],total:2};if(path==='/orders/1')return {id:1,items:[{sku_id:3}]};return []});await s.load();s.items.value[0].expanded=true;await s.load();assert.equal(s.items.value[0].expanded,true);assert.equal(s.items.value[0].items[0].sku_id,3);assert.equal(calls.includes('/orders/2'),false)})
test('late order detail cannot open a review after paging away',async()=>{let finish;const s=setup('Commerce','items,review,reviewForm',()=>new Promise(resolve=>finish=resolve));const old={id:1};s.items.value=[old];const pending=s.review(old);s.items.value=[{id:2}];finish({id:1,items:[{sku_id:3}]});await pending;assert.equal(s.reviewForm.value,null);assert.equal(old.items,undefined)})
test('latest review selection wins over older detail response',async()=>{const pending=[];const s=setup('Commerce','items,review,reviewForm',()=>new Promise(resolve=>pending.push(resolve)));s.items.value=[{id:1},{id:2}];const first=s.review(s.items.value[0]),second=s.review(s.items.value[1]);pending[1]({id:2,items:[{sku_id:22}]});await second;pending[0]({id:1,items:[{sku_id:11}]});await first;assert.equal(s.reviewForm.value.orderId,2)})
test('busy order filter cannot reset page',async()=>{const s=setup('Commerce','filterOrders,page,busy',async()=>[]);s.page.value=3;s.busy.value=true;await s.filterOrders();assert.equal(s.page.value,3)})
test('changing order page clears a review for an absent order',async()=>{const s=setup('Commerce','load,reviewForm',async path=>path.startsWith('/orders?')?{items:[{id:2}],total:2}:[]);s.reviewForm.value={orderId:1,skuId:11,content:'draft'};await s.load();assert.equal(s.reviewForm.value,null)})

test('refreshing orders keeps SKU choices available for an open review form',async()=>{
 const calls=[];const s=setup('Commerce','load,items,review,reviewForm',async path=>{calls.push(path);if(path.startsWith('/orders?'))return {items:[{id:1,status:'COMPLETED'},{id:2}],total:2};if(path==='/orders/1')return {id:1,items:[{sku_id:11,name:'Variant'}]};return []})
 await s.load();await s.review(s.items.value[0]);assert.equal(s.reviewForm.value.skuId,11);await s.load()
 assert.equal(s.items.value[0].items?.[0].sku_id,11);assert.equal(s.reviewForm.value.skuId,11);assert.equal(calls.includes('/orders/2'),false)
})

test('review starts with the first unreviewed variant and handles fully reviewed orders',async()=>{
 const s=setup('Commerce','items,review,reviewForm,message',async()=>{})
 const order={id:5,status:'COMPLETED',items:[{sku_id:10,reviewed:1},{sku_id:11,reviewed:0}]}
 s.items.value=[order]
 await s.review(order)
 assert.equal(s.reviewForm.value.skuId,11)
 s.reviewForm.value=null
 order.items[1].reviewed=1
 await s.review(order)
 assert.equal(s.reviewForm.value,null)
 assert.match(s.message.value,/已评价/)
})

for(const [component,section,size,list] of [['Commerce','orders',10,'items'],['Admin','orders',20,'rows'],['Admin','aftersales',20,'rows']]){
 test(component+' '+section+' returns to the last existing filtered page after a status change',async()=>{
  const queries=[]
  const s=setup(component,'load,page,statusFilter,total,'+list,async url=>{
   if(!url.includes('?'))return []
   queries.push(new URLSearchParams(url.split('?')[1]))
   return {items:queries.length===1?[]:[{id:12}],total:size+1}
  },section)
  s.statusFilter.value=section==='orders'?'PAID':'REQUESTED'
  s.page.value=3
  await s.load()
  assert.deepEqual(queries.map(q=>q.get('page')),['3','2'])
  assert.equal(queries[1].get('status'),s.statusFilter.value)
  assert.equal(s.page.value,2)
  assert.equal(s[list].value[0].id,12)
 })
}

test('deleting the final category on page two returns to the last page and exits edit mode',async()=>{
 const rows=Array.from({length:21},(_,i)=>({id:i+1,name:'row'+i}))
 const s=setup('Admin','form,editRow,removeCategory,load,page,visibleRows',async(path,options)=>{
  if(options?.method==='DELETE'){rows.pop();return null}
  return rows.slice()
 },'categories')
 s.page.value=2
 await s.load()
 s.editRow(rows[20])
 await s.removeCategory({id:21})
 assert.equal(s.page.value,1)
 assert.equal(s.visibleRows.value.length,20)
 assert.equal(s.form.value.id,undefined)
})
test('a deleted parent selection is cleared without dropping an unrelated draft',async()=>{
 const s=setup('Admin','form,removeCategory',async()=>[],'categories')
 s.form.value={name:'draft',parentId:7}
 await s.removeCategory({id:7})
 assert.equal(s.form.value.parentId,null)
 assert.equal(s.form.value.name,'draft')
})
