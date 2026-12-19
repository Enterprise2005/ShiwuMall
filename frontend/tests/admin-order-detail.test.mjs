import test from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
const file=readFileSync(new URL('../src/pages/Admin.vue',import.meta.url),'utf8')
const source=file.split('<script setup>')[1].split('</script>')[0].replace(/^import .*$/gm,'').replace(/^onMounted.*$/gm,'')
function setup(request){return new Function('ref','computed','useRoute','request','window',source+';return {openOrder,orderDetail,orderLoading,ship,shipForm,submitShip,closeOrder:typeof closeOrder==="function"?closeOrder:()=>{orderDetail.value=null}}')(value=>({value}),fn=>({get value(){return fn()}}),()=>({params:{section:'orders'}}),request,{confirm:()=>true})}
test('successful shipping refreshes the expanded order detail',async()=>{let shipped=false;const s=setup(async(url,options)=>{if(options){shipped=true;return {}}if(url.endsWith('/1'))return {id:1,status:shipped?'SHIPPED':'PAID',tracking:shipped?'tracking':''};return []});await s.openOrder({id:1});s.ship({id:1});s.shipForm.value.tracking='tracking';await s.submitShip();assert.equal(s.orderDetail.value.status,'SHIPPED');assert.equal(s.orderDetail.value.tracking,'tracking')})
test('closing a detail during loading prevents the late response reopening it',async()=>{let finish;const s=setup(()=>new Promise(resolve=>finish=resolve));const loading=s.openOrder({id:1});s.closeOrder();finish({id:1});await loading;assert.equal(s.orderDetail.value,null);assert.equal(s.orderLoading.value,false)})
test('switching orders ignores an earlier detail response',async()=>{const pending=[];const s=setup(()=>new Promise(resolve=>pending.push(resolve)));const first=s.openOrder({id:1}),second=s.openOrder({id:2});pending[1]({id:2});await second;pending[0]({id:1});await first;assert.equal(s.orderDetail.value.id,2)})
test('shipping completion preserves another pending order selection and shipping draft',async()=>{let finishShip,finishOther;const s=setup((url,options)=>{if(options)return new Promise(resolve=>finishShip=resolve);if(url.endsWith('/2'))return new Promise(resolve=>finishOther=resolve);return Promise.resolve(url.endsWith('/1')?{id:1,status:'PAID'}:[])});await s.openOrder({id:1});s.ship({id:1});const shipping=s.submitShip();const other=s.openOrder({id:2});s.ship({id:2});s.shipForm.value.tracking='new draft';finishShip({});await shipping;finishOther({id:2});await other;assert.equal(s.orderDetail.value.id,2);assert.equal(s.shipForm.value.tracking,'new draft')})

test('failed switch never keeps the previous order on screen',async()=>{
 const s=setup(async url=>{if(url.endsWith('/2'))throw Error('unavailable');return {id:1}})
 await s.openOrder({id:1})
 const pending=s.openOrder({id:2})
 assert.equal(s.orderDetail.value,null)
 await pending
 assert.equal(s.orderDetail.value,null)
})
