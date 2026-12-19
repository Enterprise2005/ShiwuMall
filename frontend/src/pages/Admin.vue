<script setup>
import {ref,onMounted,computed} from 'vue'
import {useRoute} from 'vue-router'
import {request,account} from '../api.js'
import {statusLabels,money,displayTime,orderItemImage,addressText} from '../utils.js'
const orderDetail=ref(null),orderLoading=ref(false),shipForm=ref(null),returnAddress=ref(''),search=ref(''),page=ref(1),total=ref(0)
const serverPaged=['knowledge','users','audit','catalog','orders','aftersales'].includes(useRoute().params.section)
const section=useRoute().params.section||'dashboard',rows=ref([]),error=ref(''),message=ref(''),busy=ref(false),form=ref({enabled:false,baseUrl:'',model:'',timeoutSeconds:30,apiKey:'',title:'',content:'',status:'DRAFT',name:'',categoryId:1,description:'',parentId:null})
const pageSize=section==='catalog'?24:20
const filteredRows=computed(()=>Array.isArray(rows.value)?rows.value.filter(r=>JSON.stringify(r).toLowerCase().includes(search.value.toLowerCase())):rows.value)
const paginationTotal=computed(()=>serverPaged?total.value:(Array.isArray(filteredRows.value)?filteredRows.value.length:0))
const visibleRows=computed(()=>Array.isArray(filteredRows.value)?filteredRows.value.slice(serverPaged?0:(page.value-1)*pageSize,serverPaged?pageSize:page.value*pageSize):filteredRows.value)
const detail=ref(null),sku=ref({name:'',specs:'{}',price:1,stock:0,enabled:true}),inventory=ref([])
const links={dashboard:'经营概览',catalog:'商品管理',categories:'分类管理',orders:'订单管理',aftersales:'售后处理',users:'用户管理',knowledge:'知识库','ai-config':'模型配置',audit:'操作审计'}
const path=()=>({dashboard:'/admin/catalog/dashboard',catalog:'/admin/catalog/products',categories:'/admin/catalog/categories',orders:'/admin/commerce/orders',aftersales:'/admin/commerce/aftersales',users:'/admin/users',knowledge:'/admin/knowledge','ai-config':'/admin/ai-config',audit:'/admin/audit'}[section])
const configReady=ref(false)
const statusFilter=ref(''),orderIdFilter=ref(''),rejectForm=ref(null)
const commerceStatuses=computed(()=>section==='orders'?['UNPAID','PAID','SHIPPED','COMPLETED','CANCELLED','CLOSED','REFUNDED']:['REQUESTED','RETURN_REQUIRED','RETURNED','REFUNDED','REJECTED','REVOKED'])
function filterOrders(){page.value=1;load()}
async function submitReject(){const draft=rejectForm.value,body={...draft,reason:draft.reason.trim()};if(!body.reason){error.value='请填写拒绝原因';return}const saved=await run(path()+'/'+body.id+'/reject',{reason:body.reason});if(saved&&rejectForm.value===draft&&draft.reason.trim()===body.reason)rejectForm.value=null}
let loadVersion=0,loadedPage=1
async function load(){const version=++loadVersion,requestedPage=page.value,configDraft=form.value,configSnapshot={...form.value};error.value='';try{const d=await request((section==='categories'?'/categories':path())+(serverPaged?'?page='+page.value+'&pageSize='+pageSize+(['orders','aftersales'].includes(section)?'&status='+encodeURIComponent(statusFilter.value)+'&orderId='+encodeURIComponent(orderIdFilter.value):''):''));if(version!==loadVersion)return
 if(serverPaged&&d.items?.length===0&&requestedPage>1&&d.total<=(requestedPage-1)*pageSize){
  page.value=Math.max(1,Math.ceil(d.total/pageSize))
  return load()
 }
 if(section==='ai-config'){if(form.value===configDraft)for(const [key,value] of Object.entries({...d,apiKey:''}))if(form.value[key]===configSnapshot[key])form.value[key]=value;configReady.value=true}else {rows.value=d.items||d;if(serverPaged)loadedPage=requestedPage;else if(section==='categories')page.value=Math.min(page.value,Math.max(1,Math.ceil(filteredRows.value.length/pageSize)));total.value=d.total??(Array.isArray(rows.value)?rows.value.length:0)}}catch(e){if(version===loadVersion){if(serverPaged)page.value=loadedPage;error.value=e.message}}}
async function run(url,body,method='POST',confirmRefund=false){
 if(busy.value||section==='ai-config'&&!configReady.value)return false
 const needsConfirm=confirmRefund||(url.includes('/users/')&&body?.enabled===false)||/\/(reject|receive)$/.test(url)||method==='DELETE'
 if(needsConfirm&&!window.confirm('确认执行此操作？请核对对象，操作将影响账户或订单。'))return
 busy.value=true
 error.value=''
 message.value=''
 const savingConfig=section==='ai-config'&&url===path()&&method==='PUT'
 const draft=form.value
 const snapshot=savingConfig?JSON.stringify(draft):null
 if(savingConfig)++loadVersion
 try{
  await request(url,{method,body})
  message.value='操作成功'
  if(section!=='ai-config')await load()
  else if(savingConfig){
   message.value='配置已保存'
   const version=++loadVersion
   const unchanged=form.value===draft&&JSON.stringify(draft)===snapshot
   if(unchanged)draft.apiKey=''
   const beforeReload=JSON.stringify(draft)
   try{
    const saved=await request(path())
    if(version===loadVersion&&unchanged&&form.value===draft&&JSON.stringify(draft)===beforeReload)
     form.value={...saved,apiKey:''}
   }catch{
    if(version===loadVersion)error.value='读取已保存的配置失败，请刷新后核对'
   }
  }
  return true
 }catch(e){error.value=e.message}
 finally{busy.value=false}
}
async function updateProductDetail(url,body,method){
 const productId=detail.value?.id
 const saved=await run(url,body,method)
 if(saved&&productId===detail.value?.id)await refreshDetail()
}
async function removeImage(image){
 await updateProductDetail('/admin/catalog/images/'+image.id,undefined,'DELETE')
}
async function orderImage(image){
 if(busy.value)return
 const input=prompt('图片排序值（-100000 到 100000 的整数，最小值为封面）')
 if(input===null||!input.trim())return
 const order=Number(input)
 if(Number.isInteger(order)&&order>=-100000&&order<=100000)
  await updateProductDetail('/admin/catalog/images/'+image.id+'/order',{order},'PUT')
}
async function removeCategory(r){
 const saved=await run(path()+'/'+r.id,undefined,'DELETE')
 if(!saved)return
 if(form.value.id===r.id)newForm()
 else if(form.value.parentId===r.id)form.value.parentId=null
}
function closeProduct(){
 ++detailVersion
 detail.value=null
 inventory.value=[]
}
function editRow(row){
 if(section==='catalog'&&detail.value?.id!==row.id)closeProduct()
 form.value={...row,categoryId:row.category_id||row.categoryId,parentId:row.parent_id??row.parentId??null}
}
let returnVersion=0
async function loadReturnAddress(){
 const version=++returnVersion,draft=returnAddress.value
 try{
  const data=await request('/commerce/return-address')
  if(version===returnVersion&&returnAddress.value===draft)returnAddress.value=data.return_address||''
 }catch(e){
  if(version===returnVersion)error.value=e.message
 }
}
async function saveReturnAddress(){
 if(busy.value)return
 ++returnVersion
 return run('/admin/commerce/return-address',{address:returnAddress.value},'PUT')
}
function newForm(){if(section==='catalog')closeProduct();form.value={name:'',title:'',content:'',status:'DRAFT',categoryId:1,enabled:true,parentId:null}}
async function save(){const draft=form.value,body={...draft};const saved=await run(path()+(body.id?'/'+body.id:''),body,section==='ai-config'||body.id?'PUT':'POST');if(saved&&['catalog','categories','knowledge'].includes(section)&&!body.id&&form.value===draft&&JSON.stringify(draft)===JSON.stringify(body))newForm()}
let orderVersion=0,selectedOrderId=null
function closeOrder(){orderVersion++;selectedOrderId=null;orderDetail.value=null;orderLoading.value=false}
async function openOrder(r){const version=++orderVersion;selectedOrderId=r.id;orderDetail.value=null;orderLoading.value=true;error.value='';try{const data=await request('/admin/commerce/orders/'+r.id);if(version===orderVersion)orderDetail.value=data}catch(e){if(version===orderVersion)error.value=e.message}finally{if(version===orderVersion)orderLoading.value=false}}
async function submitShip(){const target=shipForm.value;if(!target)return;const body={...target};const saved=await run('/admin/commerce/orders/'+body.id+'/ship',body);if(saved&&shipForm.value===target&&target.carrier===body.carrier&&target.tracking===body.tracking)shipForm.value=null;if(saved&&selectedOrderId===body.id&&orderDetail.value?.id===body.id)await openOrder({id:body.id})}
function ship(r){shipForm.value={id:r.id,carrier:'演示物流',tracking:''}}
let detailVersion=0
async function refreshDetail(){
 if(!detail.value)return
 const id=detail.value.id,version=++detailVersion
 const current=()=>version===detailVersion&&detail.value?.id===id
 inventory.value=[]
 try{
  const product=await request('/admin/catalog/products/'+id)
  if(!current())return
  detail.value=product
  const audit=await request('/admin/catalog/inventory-audit?productId='+id)
  if(current())inventory.value=audit
 }catch(e){if(current())error.value=e.message}
}
async function openProduct(r){error.value='';if(detail.value?.id!==r.id){inventory.value=[];sku.value={name:'',specs:'{}',price:1,stock:0,enabled:true}}detail.value=r;form.value={...r,categoryId:r.category_id};await refreshDetail()}
async function saveSku(){const draft=sku.value,body={...draft},productId=detail.value.id;const saved=await run('/admin/catalog/skus'+(body.id?'/'+body.id:''),{...body,productId},body.id?'PUT':'POST');if(saved&&!body.id&&detail.value?.id===productId&&sku.value===draft&&JSON.stringify(draft)===JSON.stringify(body))sku.value={name:'',specs:'{}',price:1,stock:0,enabled:true};if(saved&&detail.value?.id===productId)await refreshDetail()}
async function adjust(s){
 if(busy.value)return
 const delta=Number(prompt('库存调整整数数量（负数为减少）'))
 if(!Number.isInteger(delta)||delta===0||delta< -2147483648||delta>2147483647)return
 const reason=prompt('调整原因')
 if(reason)await updateProductDetail('/admin/catalog/skus/'+s.id+'/inventory',{delta,reason},'POST')
}
async function upload(event){
 if(busy.value)return
 const file=event.target.files[0],productId=detail.value?.id
 if(!file||!productId)return
 busy.value=true
 error.value=''
 message.value=''
 try{
  const data=new FormData()
  data.append('file',file)
  await request('/admin/catalog/products/'+productId+'/images',{method:'POST',body:data})
  if(detail.value?.id===productId)await refreshDetail()
  message.value='图片上传成功'
 }catch(e){error.value=e.message}
 finally{busy.value=false;event.target.value=''}
}
onMounted(()=>{load();if(section==='aftersales')loadReturnAddress()})
</script>
<template><div v-if="account.user?.role==='ADMIN'" class="admin-layout"><aside class="sidebar"><p>拾物 / 管理中心</p><RouterLink v-for="(label,key) in links" :to="'/admin/'+key">{{label}}</RouterLink></aside><section><p class="breadcrumb">管理后台 / {{links[section]}}</p><div class="section-head"><h1>{{links[section]}}</h1><button :disabled="busy" @click="load">刷新</button></div><p class="error">{{error}}</p><p role="status">{{message}}</p><form v-if="section==='ai-config'" class="panel" @submit.prevent="save"><label class="inline"><input type="checkbox" v-model="form.enabled">启用模型</label><label>服务地址<input v-model="form.baseUrl" type="url" required></label><label>模型名称<input v-model="form.model" required></label><label>API Key<input type="password" v-model="form.apiKey" :placeholder="form.keyMask"></label><label>超时秒数<input type="number" v-model.number="form.timeoutSeconds" min="2" max="30"></label><button class="primary" :disabled="busy||!configReady">保存</button><button type="button" :disabled="busy||!configReady" @click="run(path()+'/test',{})">测试已保存连接</button></form><template v-else-if="section==='dashboard'"><div class="metrics"><article class="panel" v-for="(label,key) in {orderCount:'订单量',paidAmount:'支付金额',refundAmount:'退款金额',netSales:'净成交额'}"><p>{{label}}</p><strong>{{key==='orderCount'?rows[key]:'¥ '+money(rows[key])}}</strong></article></div><h2>销量排行</h2><div class="panel"><p v-for="r in rows.salesRanking">{{r.name}} · {{r.quantity||r.sold}} 件</p><p v-if="!rows.salesRanking?.length">暂无成交记录</p></div><h2>低库存提醒</h2><div class="panel"><p v-for="r in rows.lowStockItems">{{r.name}} · 可售 {{r.available}}</p><p v-if="!rows.lowStockItems?.length">暂无低库存商品</p></div></template><template v-else><form v-if="shipForm" class="panel" @submit.prevent="submitShip"><h2>发货 · 订单 {{shipForm.id}}（演示物流）</h2><label>物流公司<input v-model="shipForm.carrier" required maxlength="80"></label><label>物流单号<input v-model="shipForm.tracking" required maxlength="100"></label><button class="primary" :disabled="busy">确认发货</button><button type="button" @click="shipForm=null">取消</button></form><form v-if="section==='aftersales'" class="panel" @submit.prevent="saveReturnAddress"><label>退货地址<textarea v-model="returnAddress" required maxlength="500"></textarea></label><button class="primary" :disabled="busy">保存退货地址</button></form><form v-if="['orders','aftersales'].includes(section)" class="filters" @submit.prevent="filterOrders"><label>状态<select v-model="statusFilter"><option value="">全部</option><option v-for="state in commerceStatuses" :value="state">{{statusLabels[state]||state}}</option></select></label><label>订单编号<input type="number" min="1" v-model="orderIdFilter"></label><button>查询全部记录</button></form><form v-if="rejectForm" class="panel" @submit.prevent="submitReject"><h2>拒绝售后 {{rejectForm.id}}</h2><label>拒绝说明<textarea v-model="rejectForm.reason" required maxlength="500"></textarea></label><button :disabled="busy">确认拒绝</button><button type="button" @click="rejectForm=null">取消</button></form><form class="filters" @submit.prevent="!serverPaged&&(page=1)"><input v-model="search" placeholder="筛选本页内容" aria-label="筛选本页内容"><button>查询</button></form><div class="table-wrap"><table><thead><tr><th>编号</th><th>内容</th><th>状态</th><th>操作</th></tr></thead><tbody><tr v-for="(r,key) in visibleRows" :key="r.id??key">
 <td>{{r.id??key}}</td>
 <td>
  <template v-if="section==='orders'">订单 {{r.id}} · ¥ {{money(r.total)}}<small>用户 {{r.user_id}}</small></template>
  <template v-else-if="section==='aftersales'">
   订单 {{r.order_id}} · {{r.type==='RETURN'?'退货退款':'仅退款'}}
   <small>申请原因：{{r.reason}}</small>
   <small v-if="r.tracking">退货物流：{{r.tracking}}</small>
   <small v-if="r.audit_reason">审核说明：{{r.audit_reason}}</small>
  </template>
  <template v-else-if="section==='audit'">{{r.action}}<small>操作人 {{r.actorId??r.actor_id}} · 对象 {{r.target}}</small></template>
  <template v-else-if="section==='users'">{{r.username}} · {{r.nickname}}<small>{{r.role==='ADMIN'?'管理员':'普通用户'}}</small></template>
  <template v-else>{{r.name||r.title||'—'}}</template>
  <small v-if="r.description">{{r.description}}</small>
  <small v-if="r.created_at||r.createdAt">{{displayTime(r.created_at||r.createdAt)}}</small>
 </td>
 <td>
  <template v-if="section==='users'">{{r.enabled?'启用':'停用'}}</template>
  <template v-else-if="section==='catalog'">{{r.enabled?'上架':'下架'}}<small v-if="r.price!=null">¥ {{money(r.price)}}</small></template>
  <template v-else>{{statusLabels[r.status]||r.status||'—'}}</template>
 </td>
 <td><button v-if="section==='catalog'" @click="openProduct(r)">规格 / 图片 / 库存</button><button v-if="['catalog','knowledge','categories'].includes(section)" @click="editRow(r)">编辑</button><button v-if="section==='categories'" :disabled="busy" @click="removeCategory(r)">删除</button><button v-if="section==='users'&&r.role==='USER'" :disabled="busy" @click="run(path()+'/'+r.id,{enabled:!r.enabled},'PATCH')">{{r.enabled?'停用':'启用'}}</button><button v-if="section==='orders'" :disabled="orderLoading" @click="openOrder(r)">查看详情</button><button v-if="section==='orders'&&r.status==='PAID'" @click="ship(r)">发货</button><template v-if="section==='aftersales'">
 <template v-if="r.status==='REQUESTED'">
  <button :disabled="busy" @click="run(path()+'/'+r.id+'/approve',{},'POST',r.type==='REFUND')">{{r.type==='RETURN'?'同意退货':'同意并退款'}}</button>
  <button :disabled="busy" @click="rejectForm={id:r.id,reason:''}">拒绝</button>
 </template>
 <button v-else-if="r.status==='RETURNED'&&r.type==='RETURN'" :disabled="busy" @click="run(path()+'/'+r.id+'/receive',{})">验收并退款</button>
</template></td></tr></tbody></table><p v-if="Array.isArray(visibleRows)&&!visibleRows.length" class="empty">{{search?'未找到匹配记录':'暂无数据'}}</p></div><div class="pagination"><button :disabled="page===1" @click="page--;serverPaged&&load()">上一页</button><span>{{page}}</span><button :disabled="!Array.isArray(rows)||page*pageSize>=paginationTotal" @click="page++;serverPaged&&load()">下一页</button></div><form v-if="['catalog','knowledge','categories'].includes(section)" class="panel" @submit.prevent="save"><h2>{{form.id?'编辑':'新增'}}</h2><label>名称 / 标题<input v-if="section==='knowledge'" v-model="form.title" required><input v-else v-model="form.name" required></label><template v-if="section==='knowledge'"><label>正文<textarea v-model="form.content" required rows="6"></textarea></label><label>状态<select v-model="form.status"><option value="DRAFT">草稿</option><option value="PUBLISHED">发布</option><option value="ARCHIVED">归档</option></select></label></template><label v-if="section==='categories'">父分类<select v-model="form.parentId"><option :value="null">根分类</option><option v-for="c in rows.filter(c=>c.id!==form.id)" :value="c.id">{{c.name}}</option></select></label><template v-if="section==='catalog'"><label>分类编号<input v-model.number="form.categoryId" type="number" min="1" required></label><label>描述<textarea v-model="form.description"></textarea></label><label class="inline"><input type="checkbox" v-model="form.enabled">上架</label></template><button class="primary" :disabled="busy">保存</button><button type="button" @click="newForm">新建</button></form></template><section v-if="orderDetail&&section==='orders'" class="panel"><div class="section-head"><h2>订单 {{orderDetail.order_no||orderDetail.id}} 详情</h2><button @click="closeOrder">收起详情</button></div><p><span class="badge">{{statusLabels[orderDetail.status]||orderDetail.status}}</span> · 创建于 {{displayTime(orderDetail.created_at)}}</p><p>应付金额：¥ {{money(orderDetail.total_amount||orderDetail.total)}}</p><h3>收货信息快照</h3><p>{{addressText(orderDetail.address_snapshot)}}</p><p v-if="orderDetail.tracking">物流：{{orderDetail.carrier}} · {{orderDetail.tracking}}（演示模拟）</p><h3>订单商品快照</h3><div class="table-wrap"><table><thead><tr><th>商品 / 规格</th><th>成交单价</th><th>数量</th></tr></thead><tbody><tr v-for="i in orderDetail.items" :key="i.id||i.sku_id"><td><img v-if="orderItemImage(i)" :src="orderItemImage(i)" @error="$event.target.hidden=true" @load="$event.target.hidden=false" :alt="i.product_name" style="width:56px;height:56px;object-fit:contain;vertical-align:middle"> {{i.product_name||i.name}}<small>{{i.product_name?i.name:i.sku_name}}</small></td><td>¥ {{money(i.price)}}</td><td>{{i.quantity}}</td></tr></tbody></table></div><h3>操作记录</h3><p v-for="(event,index) in orderDetail.events" :key="index">{{statusLabels[event.event]||({CREATE:'创建订单',PAY:'模拟支付',SHIP:'发货',RECEIVE:'确认收货',CANCEL:'取消订单',REFUND:'模拟退款',CLOSE:'超时关闭'}[event.event])||event.event}} · {{displayTime(event.created_at)}}</p><p v-if="!orderDetail.events?.length">暂无操作记录</p></section><section v-if="detail&&section==='catalog'" class="panel"><h2>{{detail.name}} · 规格与库存</h2><table><thead><tr><th>规格</th><th>价格</th><th>库存 / 预占</th><th>操作</th></tr></thead><tbody><tr v-for="s in detail.skus"><td>{{s.name}}<small>{{s.specs}}</small></td><td>¥ {{s.price}}</td><td>{{s.stock}} / {{s.reserved}}</td><td><button @click="sku={...s}">编辑</button><button @click="adjust(s)">调整库存</button></td></tr></tbody></table><form @submit.prevent="saveSku"><h3>{{sku.id?'编辑':'新增'}} SKU</h3><label>规格名称<input v-model="sku.name" required></label><label>规格 JSON<input v-model="sku.specs" required></label><div class="columns"><label>价格<input type="number" v-model.number="sku.price" min="0.01" step="0.01" required></label><label>初始库存<input type="number" v-model.number="sku.stock" min="0" :disabled="!!sku.id"></label></div><label class="inline"><input type="checkbox" v-model="sku.enabled">启用</label><button class="primary" :disabled="busy">保存规格</button><button type="button" @click="sku={name:'',specs:'{}',price:1,stock:0,enabled:true}">新增规格</button></form><h3>商品图片</h3><label>上传 PNG / JPEG 图片<input type="file" accept="image/png,image/jpeg" :disabled="busy" @change="upload"></label><div class="products"><article v-for="image in detail.images"><img style="width:100%" :src="'/api/admin/catalog/images/'+image.id" alt="商品图片"><button @click="orderImage(image)">排序 / 封面</button><button @click="removeImage(image)">删除图片</button></article></div><h3>本商品库存调整记录（最近 200 条）</h3><p v-for="i in inventory">{{i.sku_id}} · {{i.delta}} · {{i.reason}} · {{displayTime(i.created_at)}}</p></section></section></div><section v-else class="empty"><h1>需要管理员权限</h1><RouterLink to="/account">前往登录</RouterLink></section></template>
