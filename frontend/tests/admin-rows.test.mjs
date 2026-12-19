import test from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
import * as Vue from 'vue'
import {compile} from '@vue/compiler-dom'
import {renderToString} from '@vue/server-renderer'
import {statusLabels,displayTime,money,addressText} from '../src/utils.js'

const source=readFileSync(new URL('../src/pages/Admin.vue',import.meta.url),'utf8')
const template=source.slice(source.indexOf('<template>')+10,source.lastIndexOf('</template>'))
const render=new Function('Vue',compile(template,{mode:'function',prefixIdentifiers:true}).code)(Vue)

async function table(section,row){
 const handlers=Object.fromEntries([...source.matchAll(/(?:async )?function (\w+)\(/g)].map(m=>[m[1],()=>{}]))
 const app=Vue.createSSRApp({
  render,
  setup:()=>({...handlers,account:{user:{role:'ADMIN'}},section,links:{},error:'',message:'',busy:false,
   rows:[row],visibleRows:[row],orderLoading:false,orderDetail:null,shipForm:null,rejectForm:null,
   returnAddress:'',statusFilter:'',orderIdFilter:'',commerceStatuses:[],search:'',page:1,pageSize:20,
   paginationTotal:1,detail:null,statusLabels,displayTime,money,addressText})
 })
 app.component('RouterLink',{setup:(_,ctx)=>()=>Vue.h('a',ctx.slots.default?.())})
 return renderToString(app)
}

test('order summary avoids dumping the entire row including the shipping address',async()=>{
 const html=await table('orders',{id:10,user_id:88,total:58,status:'PAID',address_snapshot:'PRIVATE_ADDRESS',idempotency_key:'PRIVATE_KEY'})
 assert.doesNotMatch(html,/PRIVATE_ADDRESS|PRIVATE_KEY/)
 assert.match(html,/58\.00/)
 assert.match(html,/查看详情/)
})

test('aftersale actions follow the state and distinguish approval from receipt',async()=>{
 const row={id:10,order_id:83,type:'RETURN',reason:'test'}
 for(const status of ['REQUESTED','RETURN_REQUIRED','RETURNED','REJECTED','REVOKED','REFUNDED']){
  const html=await table('aftersales',{...row,status,tracking:'ABC123'})
  assert.match(html,/订单\s*83/)
  assert.equal(html.includes('同意退货'),status==='REQUESTED')
  assert.equal(html.includes('>拒绝<'),status==='REQUESTED')
  assert.equal(html.includes('验收并退款'),status==='RETURNED')
  if(status==='RETURNED')assert.match(html,/ABC123/)
 }
 const refund=await table('aftersales',{...row,type:'REFUND',status:'REQUESTED'})
 assert.match(refund,/同意并退款/)
 assert.doesNotMatch(refund,/同意退货|验收并退款/)
})

test('administrator row has no invalid disable action',async()=>{
 const html=await table('users',{id:2,role:'ADMIN',username:'admin',enabled:true})
 assert.doesNotMatch(html,/>停用</)
 assert.match(await table('users',{id:3,role:'USER',username:'member',enabled:true}),/>停用</)
})

test('audit table identifies both operator and target',async()=>{
 const html=await table('audit',{id:42,actorId:72,action:'SHIP',target:'order-900'})
 assert.match(html,/72/)
 assert.match(html,/order-900/)
})
