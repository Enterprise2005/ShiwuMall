import test from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
import * as Vue from 'vue'
import {compile} from '@vue/compiler-dom'
import {renderToString} from '@vue/server-renderer'
const source=readFileSync(new URL('../src/pages/Commerce.vue',import.meta.url),'utf8')
const template=source.slice(source.indexOf('<template>')+10,source.lastIndexOf('</template>'))
const render=new Function('Vue',compile(template,{mode:'function',prefixIdentifiers:true}).code)(Vue)
async function reviewOptions(items){
 const handlers=Object.fromEntries([...source.matchAll(/(?:async )?function (\w+)\(/g)].map(m=>[m[1],()=>{}]))
 const app=Vue.createSSRApp({render,setup:()=>({...handlers,kind:'orders',error:'',message:'',busy:false,statusFilter:'',orderIdFilter:'',page:1,total:1,labels:{COMPLETED:'已完成'},items:[{id:1,status:'COMPLETED',total:1,items}],aftersales:[],reviewForm:{orderId:1,skuId:11,rating:5,content:'',anonymous:false},afterForm:null,returnForm:null,returnAddress:'',money:()=> '1.00',displayTime:()=>'',addressText:()=>'',orderItemImage:()=>''})})
 app.component('RouterLink',{props:['to'],setup:(props,{slots})=>()=>Vue.h('a',{href:props.to},slots.default?.())})
 return renderToString(app)
}
test('review choices distinguish products sharing a SKU name',async()=>{const html=await reviewOptions([{sku_id:11,name:'标准款',product_name:'台灯'},{sku_id:22,name:'标准款',product_name:'耳机'}]);assert.match(html,/<option value="11"[^>]*>台灯 · 标准款<\/option>/);assert.match(html,/<option value="22"[^>]*>耳机 · 标准款<\/option>/)})
test('older order snapshots without product names keep their SKU label',async()=>{const html=await reviewOptions([{sku_id:11,name:'旧规格'}]);assert.match(html,/<option value="11"[^>]*>旧规格<\/option>/)})

test('review options omit variants already reviewed',async()=>{
 const html=await reviewOptions([{sku_id:11,name:'已完成',reviewed:1},{sku_id:22,name:'未完成',reviewed:0}])
 assert.doesNotMatch(html,/<option value="11"/)
 assert.match(html,/<option value="22"/)
})
