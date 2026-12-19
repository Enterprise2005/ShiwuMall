<script setup>
import {ref,onMounted,watch,computed} from 'vue'
import {useRoute} from 'vue-router'
import {request} from '../api.js'
import {checkoutItems,statusLabels,cartIssue,displayTime,addressText,money,orderItemImage} from '../utils.js'
const route=useRoute(),items=ref([]),addresses=ref([]),addressId=ref(''),error=ref(''),message=ref(''),busy=ref(false),quote=ref(null),form=ref({recipient:'',phone:'',detail:'',isDefault:false})
const statusFilter=ref(''),afterForm=ref(null),returnForm=ref(null),returnAddress=ref('')
watch([()=>items.value.map(i=>[i.sku_id,i.quantity,i.selected]),addressId],()=>quote.value=null,{deep:true})
const kind=route.path.slice(1),aftersales=ref([]),reviewForm=ref(null)
const labels=statusLabels
const page=ref(1),total=ref(0),orderIdFilter=ref('')
let loadVersion=0,reviewVersion=0,loadedPage=1
async function filterOrders(){if(busy.value)return;page.value=1;await reload()}
async function detailOrder(o,force=false){if(o.detailLoading)return;if(o.items&&!force&&!o.detailError)return o;o.detailLoading=true;o.detailError='';try{const data=await request('/orders/'+o.id);if(!items.value.includes(o))return null;Object.assign(o,data);return o}catch(e){if(items.value.includes(o))o.detailError=e.message;return null}finally{o.detailLoading=false}}
function toggleOrder(event,o){o.expanded=event.target.open;if(o.expanded)detailOrder(o)}
let purchaseActive=true
watch(()=>route.fullPath,()=>{purchaseActive=false},{flush:'sync'})
let orderKey,orderSignature
const checkoutBlocked=computed(()=>!items.value.some(i=>i.selected!==false)||items.value.some(i=>i.selected!==false&&cartIssue(i)))
async function load(){
 const version=++loadVersion,requestedPage=page.value
 error.value=''
 try{
  const d=await request('/'+kind+(kind==='orders'?'?page='+page.value+'&pageSize=10&status='+encodeURIComponent(statusFilter.value)+'&orderId='+encodeURIComponent(orderIdFilter.value):''));if(version!==loadVersion)return;const rows=d.items||d
  if(kind==='orders'){
   if(rows.length===0&&requestedPage>1&&d.total<=(requestedPage-1)*10){
    page.value=Math.max(1,Math.ceil(d.total/10))
    return load()
   }
   const previous=new Map(items.value.map(o=>[o.id,o]));const errors=[];items.value=rows.map(o=>({...o,expanded:!!previous.get(o.id)?.expanded}));total.value=d.total??rows.length;loadedPage=requestedPage
   if(reviewForm.value&&!items.value.some(o=>o.id===reviewForm.value.orderId)){reviewForm.value=null;++reviewVersion}
   await Promise.all(items.value.filter(o=>o.expanded||o.id===reviewForm.value?.orderId).map(o=>detailOrder(o,true)))
   if(version!==loadVersion)return
   const [sales,address]=await Promise.allSettled([request('/aftersales'),request('/commerce/return-address')])
   if(version!==loadVersion)return
   if(sales.status==='fulfilled')aftersales.value=sales.value;else errors.push('售后记录加载失败，请重新加载')
   if(address.status==='fulfilled')returnAddress.value=address.value?.return_address||'';else errors.push('退货地址加载失败，请重新加载')
   error.value=[...new Set(errors)].join('；')
  }else{
   const previous=new Map(items.value.map(i=>[i.sku_id,i.selected]))
   items.value=rows.map(i=>kind==='cart'?{...i,selected:previous.get(i.sku_id)??true}:i)
   if(kind==='cart'){const loadedAddresses=await request('/addresses');if(version!==loadVersion)return;addresses.value=loadedAddresses;addressId.value=addresses.value.find(a=>String(a.id)===String(addressId.value))?.id||addresses.value.find(a=>a.is_default)?.id||addresses.value[0]?.id}
  }
 }catch(e){if(version===loadVersion){if(kind==='orders')page.value=loadedPage;error.value=e.message}}
}
async function reload(){if(busy.value)return;busy.value=true;try{await load()}finally{busy.value=false}}

function updateQuantity(item){
 const quantity=item.quantity
 if(!Number.isInteger(quantity)||quantity<1||quantity>99){
  message.value=''
  error.value='数量应为1到99的整数，如需删除请点击移除'
  return
 }
 return run('/cart',{skuId:item.sku_id,quantity})
}
function resetAddress(){form.value={recipient:'',phone:'',detail:'',isDefault:false}}
async function run(path,body,method='POST'){if(busy.value)return;busy.value=true;error.value='';message.value='';const addressForm=kind==='addresses'&&body===form.value?form.value:null;const addressSnapshot=addressForm?{...body}:null;try{const d=await request(path,{method,body:addressSnapshot||body});if(kind==='addresses'&&(addressForm===form.value&&JSON.stringify(form.value)===JSON.stringify(addressSnapshot)||method==='DELETE'&&path==='/addresses/'+form.value.id))resetAddress();message.value=path.endsWith('/pay')&&d?.status==='CLOSED'?'订单已超时关闭，未扣款':'操作成功';await load();return d}catch(e){error.value=e.message;if(['PRICE_CHANGED','QUOTE_CHANGED','AFTERSALE_CHANGED'].includes(e.code)){quote.value=null;await load();error.value=e.message}}finally{busy.value=false}}
async function submitReview(){const draft=reviewForm.value,snapshot={...draft};const result=await run('/reviews',snapshot);if(result&&reviewForm.value===draft&&JSON.stringify(draft)===JSON.stringify(snapshot))reviewForm.value=null}
async function submitAfter(){const draft=afterForm.value,snapshot={...draft};const result=await run('/aftersales',snapshot);if(result&&afterForm.value===draft&&JSON.stringify(draft)===JSON.stringify(snapshot))afterForm.value=null}
async function makeDefault(id){
 const draft=form.value,wasDefault=draft.isDefault
 const saved=await run('/addresses/'+id+'/default',undefined,'PUT')
 if(saved&&draft.id&&draft===form.value&&draft.isDefault===wasDefault)draft.isDefault=draft.id===id
}
async function submitReturn(){
 const draft=returnForm.value,snapshot={...draft}
 const carrier=snapshot.carrier.trim(),tracking=snapshot.trackingNo.trim()
 if(!carrier||!tracking){
  error.value='请填写物流公司和物流单号'
  message.value=''
  return
 }
 const result=await run('/aftersales/'+snapshot.id+'/return',{tracking:carrier+' '+tracking})
 if(result&&returnForm.value===draft&&JSON.stringify(draft)===JSON.stringify(snapshot))returnForm.value=null
}
function orderBody(){return {addressId:Number(addressId.value),items:checkoutItems(items.value)}}
async function checkout(){if(busy.value)return;busy.value=true;error.value='';quote.value=null;try{const body=orderBody();const result=await request('/checkout',{method:'POST',body});if(JSON.stringify(body)===JSON.stringify(orderBody()))quote.value=result}catch(e){error.value=e.message}finally{busy.value=false}}
async function create(){if(busy.value||!quote.value)return;const body={...orderBody(),expectedTotal:quote.value.total,quoteFingerprint:quote.value.quoteFingerprint},signature=JSON.stringify(body);if(signature!==orderSignature){orderSignature=signature;orderKey=crypto.randomUUID()}const d=await run('/orders',{...body,idempotencyKey:orderKey});if(d&&purchaseActive)location.href='/orders'}
function confirm(text){return window.confirm(text)}
const activeOrderIds=computed(()=>new Set(aftersales.value
 .filter(s=>['REQUESTED','RETURN_REQUIRED','RETURNED'].includes(s.status))
 .map(s=>s.order_id)))
function hasActiveSale(order){
 return activeOrderIds.value.has(order.id)
}
function apply(o){
 if(busy.value||hasActiveSale(o))return
 afterForm.value={orderId:o.id,type:o.status==='PAID'?'REFUND':'RETURN',reason:''}}
async function review(o){const version=++reviewVersion;if(!await detailOrder(o)||version!==reviewVersion||!items.value.includes(o))return;
 const next=o.items?.find(i=>!i.reviewed)
 if(!next){message.value='该订单的商品均已评价';return}
 message.value=''
 reviewForm.value={orderId:o.id,skuId:next.sku_id,rating:5,content:'',anonymous:false}
}
onMounted(load)
</script>
<template><section class="intro"><p class="eyebrow">我的拾物</p><h1>{{{cart:'购物袋',orders:'我的订单',addresses:'收货地址'}[kind]}}</h1><div class="actions"><RouterLink to="/orders">订单</RouterLink><RouterLink to="/addresses">收货地址</RouterLink><RouterLink to="/account">账户设置</RouterLink></div></section><p class="error" role="alert" v-if="error">{{error}} <button :disabled="busy" @click="reload">重新加载</button></p><p class="notice" v-if="message">{{message}}</p><template v-if="kind==='addresses'"><form class="panel" @submit.prevent="run('/addresses'+(form.id?'/'+form.id:''),form,form.id?'PUT':'POST')"><h2>{{form.id?'编辑地址':'新增地址'}}</h2><div class="columns"><label>收货人<input v-model="form.recipient" required maxlength="40"></label><label>手机号码<input v-model="form.phone" required pattern="1[0-9]{10}"></label></div><label>详细地址<input v-model="form.detail" required maxlength="255"></label><label class="inline"><input type="checkbox" v-model="form.isDefault">设为默认地址</label><button class="primary" :disabled="busy">保存地址</button><button type="button" :disabled="busy" @click="resetAddress">{{form.id?'取消编辑 / 新增地址':'清空'}}</button></form><article class="panel" v-for="a in items"><h3>{{a.recipient}} · {{a.phone}}</h3><p>{{a.detail}}</p><span v-if="a.is_default" class="badge">默认地址</span><button @click="form={...a,isDefault:!!a.is_default}">编辑</button><button @click="makeDefault(a.id)">设为默认</button><button @click="confirm('确定删除此地址？')&&run('/addresses/'+a.id,undefined,'DELETE')">删除</button></article></template><template v-if="kind==='cart'"><div class="checkout-steps"><span :class="{current:!quote}"><b>1</b>确认购物车</span><i>→</i><span :class="{current:!!quote}"><b>2</b>核对订单</span><i>→</i><span><b>3</b>完成支付</span></div><article v-for="i in items" class="cart-row"><input type="checkbox" v-model="i.selected" :true-value="true" :false-value="false" :aria-label="'选择'+(i.product_name||i.name)"><div><h3>{{i.product_name||i.name}} {{i.sku_name}}</h3><p>¥ {{money(i.price)}} · 可售库存 {{i.available??(i.stock-i.reserved)}}</p><p v-if="cartIssue(i)" class="error">{{cartIssue(i)}}</p><p v-if="i.price_changed" class="notice">价格已变更：加入时 ¥ {{i.quoted_price}}，当前 ¥ {{i.price}}。结算将使用当前价格。</p></div><input type="number" min="1" max="99" v-model.number="i.quantity" :disabled="busy" @change="updateQuantity(i)" aria-label="数量"><button :disabled="busy" @click="run('/cart',{skuId:i.sku_id,quantity:0})">移除</button></article><div v-if="items.length" class="panel"><label>配送至<select v-model="addressId"><option v-for="a in addresses" :value="a.id">{{a.recipient}} {{a.detail}}</option></select></label><RouterLink to="/addresses">管理收货地址</RouterLink><div class="actions"><button class="primary" :disabled="busy||!addressId||checkoutBlocked" @click="checkout">确认结算金额</button></div><template v-if="quote"><h3>请核对收货信息与商品</h3><p v-if="quote.address">{{addressText(quote.address)}}</p><p v-for="line in quote.items" :key="line.id">{{line.product_name}} · {{line.name}} · {{line.specs}} · ¥ {{money(line.price)}} × {{line.quantity}}</p><p>商品 ¥ {{quote.subtotal||quote.goodsAmount||quote.total}} / 运费 ¥ {{quote.shipping||quote.shippingAmount||0}}</p><h3>应付 ¥ {{quote.total||quote.totalAmount}}</h3><button class="primary" :disabled="busy" @click="create">提交订单</button></template></div></template><template v-if="kind==='orders'"><form class="filters" @submit.prevent="filterOrders"><label>订单状态<select v-model="statusFilter"><option value="">全部订单</option><option v-for="key in ['UNPAID','PAID','SHIPPED','COMPLETED','CANCELLED','CLOSED','REFUNDED']" :value="key">{{labels[key]}}</option></select></label><label>订单编号<input v-model="orderIdFilter" type="number" min="1"></label><button :disabled="busy">查询</button></form><div class="pagination"><button :disabled="busy||page===1" @click="page--;reload()">上一页</button><span>{{page}} · 共 {{total}} 条</span><button :disabled="busy||page*10>=total" @click="page++;reload()">下一页</button></div><article v-for="o in items" :key="o.id" class="panel order-card"><div class="section-head"><h3>订单 {{o.order_no||o.id}}</h3><span class="badge">{{labels[o.status]||o.status}}</span></div><p>应付 ¥ {{money(o.total_amount||o.total)}} · {{displayTime(o.created_at)}}</p><p v-if="o.detailError" class="error">{{o.detailError}}</p><details :open="!!o.expanded" @toggle="toggleOrder($event,o)"><summary>订单详情</summary><p v-if="o.detailLoading">正在加载详情…</p><button v-if="o.detailError" @click="detailOrder(o,true)">重新加载该订单</button><p>收货信息：{{addressText(o.address_snapshot)}}</p><p v-if="o.tracking">配送：{{o.carrier}} {{o.tracking}}（演示物流）</p><p v-for="event in o.events">{{labels[event.event]||event.event}} · {{displayTime(event.created_at)}}</p><p v-for="i in o.items"><img v-if="orderItemImage(i)" :src="orderItemImage(i)" @error="$event.target.hidden=true" @load="$event.target.hidden=false" :alt="i.product_name" style="width:56px;height:56px;object-fit:contain;vertical-align:middle"> {{i.product_name||i.name}} {{i.product_name?i.name:i.sku_name}} × {{i.quantity}}</p></details><div class="actions"><button v-if="o.status==='UNPAID'" :disabled="busy" @click="run('/orders/'+o.id+'/pay')">模拟支付</button><button v-if="o.status==='UNPAID'" :disabled="busy" @click="run('/orders/'+o.id+'/cancel')">取消订单</button><button v-if="o.status==='SHIPPED'" :disabled="busy||hasActiveSale(o)" @click="run('/orders/'+o.id+'/receive')">确认收货</button><button v-if="['PAID','SHIPPED','COMPLETED'].includes(o.status)" :disabled="busy||hasActiveSale(o)" @click="apply(o)">{{hasActiveSale(o)?'售后处理中':'申请售后'}}</button><button v-if="o.status==='COMPLETED'" :disabled="busy||o.detailLoading||o.items?.every(i=>i.reviewed)" @click="review(o)">{{o.items?.every(i=>i.reviewed)?'已评价':'评价商品'}}</button></div></article><form v-if="reviewForm" class="panel" @submit.prevent="submitReview"><h2>评价商品</h2><label>订单商品<select v-model="reviewForm.skuId"><template v-for="o in items.filter(x=>x.id===reviewForm.orderId)"><option v-for="i in (o.items||[]).filter(item=>!item.reviewed)" :value="i.sku_id">{{i.product_name?i.product_name+' · '+i.name:i.name}}</option></template></select></label><label>评分<select v-model.number="reviewForm.rating"><option v-for="n in 5" :value="n">{{n}} 星</option></select></label><label class="inline"><input type="checkbox" v-model="reviewForm.anonymous">匿名评价</label><label>评价内容<textarea v-model="reviewForm.content" required maxlength="2000"></textarea></label><button class="primary" :disabled="busy">提交评价</button></form><form v-if="afterForm" class="panel" @submit.prevent="submitAfter"><h2>申请售后 · 订单 {{afterForm.orderId}}</h2><p>{{afterForm.type==='REFUND'?'未发货整单仅退款':'退货退款，审核通过后按退货地址寄回'}}</p><label>申请原因<textarea v-model="afterForm.reason" required maxlength="500" autofocus></textarea></label><button class="primary" :disabled="busy">提交申请</button><button type="button" @click="afterForm=null">取消</button></form><h2>售后记录</h2><article class="panel" v-for="a in aftersales"><h3>订单 {{a.order_id}} · {{labels[a.status]||a.status}}</h3><p>{{a.reason}}</p><p v-if="a.audit_reason">审核说明：{{a.audit_reason}}</p><p v-if="a.status==='RETURN_REQUIRED'&&returnAddress">退货地址：{{returnAddress}}</p><p v-if="a.return_address">退货地址：{{a.return_address}}</p><p v-if="a.tracking_no||a.tracking">退货物流：{{a.carrier}} {{a.tracking_no||a.tracking}}</p><button v-if="a.status==='RETURN_REQUIRED'" @click="returnForm={id:a.id,carrier:'',trackingNo:''}">填写退货物流</button><button v-if="['PENDING','REQUESTED'].includes(a.status)" @click="run('/aftersales/'+a.id+'/revoke',{})">撤销申请</button></article><form v-if="returnForm" class="panel" @submit.prevent="submitReturn"><h2>填写退货物流（演示）</h2><label>物流公司<input v-model="returnForm.carrier" required maxlength="30"></label><label>物流单号<input v-model="returnForm.trackingNo" required maxlength="60"></label><button class="primary" :disabled="busy">确认寄回</button><button type="button" @click="returnForm=null">取消</button></form></template><p v-if="!items.length" class="empty">暂无记录</p></template>
