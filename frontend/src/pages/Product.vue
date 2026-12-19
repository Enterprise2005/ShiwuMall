<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { account, request } from '../api.js'
import { productImage, productDescription } from '../catalogImages.js'
import { money } from '../utils.js'
import Icon from '../components/Icon.vue'
import ProductCard from '../components/ProductCard.vue'
const route = useRoute(), router = useRouter()
const p = ref(null), skuId = ref(''), quantity = ref(1), error = ref(''), message = ref(''), busy = ref(false)
const reviewsError = ref(''), reviewsLoading = ref(true)
const reviews = ref([]), related = ref([]), categories = ref([]), favorite = ref(false), activeImage = ref(0), tab = ref('description')
const sku = computed(() => p.value?.skus.find(s => s.id === skuId.value))
const available = computed(() => Math.max(0, (sku.value?.stock || 0) - (sku.value?.reserved || 0)))
const failedImages = ref([])
const images = computed(() => {
 const urls = p.value?.images?.length ? p.value.images.map(i => '/api/catalog/images/' + i.id) : p.value?.image_path ? [productImage(p.value)] : []
 return urls.filter(url => !failedImages.value.includes(url))
})
function imageFailed(event) {
 const url = event.target.getAttribute('src')
 if (!images.value.includes(url)) return
 const selected = images.value[activeImage.value]
 failedImages.value.push(url)
 activeImage.value = Math.max(0, images.value.indexOf(selected))
}
const specs = computed(() => { try { return Object.entries(typeof sku.value?.specs === 'string' ? JSON.parse(sku.value.specs) : sku.value?.specs || {}) } catch { return [] } })
const categoryName = computed(() => categories.value.find(c => c.id === p.value?.category_id)?.name || '商品')
watch(skuId, () => { quantity.value = 1 })
let purchaseActive = true
watch(() => route.fullPath, () => { purchaseActive = false }, { flush: 'sync' })
const favoriteLoading = ref(false), favoriteReady = ref(false)
let favoriteVersion = 0
async function loadFavorite(user = account.user) {
 const version = ++favoriteVersion
 favorite.value = false; favoriteReady.value = false; favoriteLoading.value = !!user
 if (!user) return
 try { const data = await request('/favorites'); if (version === favoriteVersion && user === account.user) { favorite.value = data.some(i => i.id === Number(route.params.id)); favoriteReady.value = true } }
 catch (e) { if (version === favoriteVersion && user === account.user) error.value = e.message }
 finally { if (version === favoriteVersion) favoriteLoading.value = false }
}
watch(() => account.user, loadFavorite, { immediate: true })
function switchInfoTab(event) {
 const tabs = ['description', 'specs', 'reviews']
 const keys = ['ArrowRight', 'ArrowLeft', 'Home', 'End']
 if (!keys.includes(event.key)) return
 event.preventDefault()
 const current = tabs.indexOf(tab.value)
 const next = event.key === 'Home' ? 0 : event.key === 'End' ? 2 : (current + (event.key === 'ArrowRight' ? 1 : 2)) % 3
 tab.value = tabs[next]
 event.currentTarget.querySelectorAll('[role=tab]')[next].focus()
}
async function addToCart(goToCart = false) {
 if (busy.value) return
 if (!Number.isInteger(quantity.value) || quantity.value < 1 || quantity.value > Math.min(99, available.value)) { error.value = '请选择可售库存范围内的整数数量'; return }
 const purchasePath = route.fullPath
 busy.value = true; error.value = ''; message.value = ''
 try { await request('/cart/add', { method: 'POST', body: { skuId: skuId.value, quantity: quantity.value } }); message.value = '已加入购物车'; if (goToCart && purchaseActive && route.fullPath === purchasePath) router.push('/cart') }
 catch (e) { error.value = e.message } finally { busy.value = false }
}
async function toggleFavorite() {
 if (busy.value || favoriteLoading.value) return
 if (account.user && !favoriteReady.value) { error.value = ''; await loadFavorite(); return }
 const user = account.user, version = ++favoriteVersion, target = !favorite.value
 busy.value = true; error.value = ''
 try { await request('/favorites/' + p.value.id, { method: target ? 'POST' : 'DELETE' }); if (version === favoriteVersion && user === account.user) { favorite.value = target; message.value = target ? '已收藏商品' : '已取消收藏' } }
 catch (e) { if (version === favoriteVersion && user === account.user) error.value = e.message } finally { busy.value = false }
}
onMounted(async () => {
 try {
  p.value = await request('/products/' + route.params.id)
  const enabled = p.value.skus.filter(s => s.enabled)
  const inStock = enabled.filter(s => s.stock > (s.reserved ?? 0))
  const choices = inStock.length ? inStock : enabled
  skuId.value = choices.reduce((best, s) => !best || Number(s.price) < Number(best.price) ? s : best, null)?.id
  const results = await Promise.allSettled([request('/products/' + route.params.id + '/reviews'), request('/categories'), request('/products?categoryId=' + p.value.category_id)])
  reviewsLoading.value = false
  if (results[0].status === 'fulfilled') reviews.value = results[0].value
  else reviewsError.value = '评价加载失败，请刷新页面重试'
  if (results[1].status === 'fulfilled') categories.value = results[1].value
  if (results[2].status === 'fulfilled') related.value = (results[2].value.items || results[2].value).filter(i => i.id !== p.value.id).slice(0, 4)
 } catch (e) { error.value = e.message }
})
</script>
<template>
 <p v-if="error" class="error" role="alert">{{ error }} <RouterLink v-if="!account.user" to="/account">登录账户</RouterLink></p>
 <template v-if="p">
  <div class="breadcrumb"><RouterLink to="/">首页</RouterLink><Icon name="chevron" :size="12"/><RouterLink :to="{ path: '/', query: { categoryId: p.category_id } }">{{ categoryName }}</RouterLink><Icon name="chevron" :size="12"/><span>{{ p.name }}</span></div>
  <section class="product-purchase">
   <div class="product-gallery"><div class="detail-photo"><img v-if="images.length" :key="images[activeImage]" @error="imageFailed" :src="images[activeImage]" :alt="p.name"/><span v-else class="placeholder">暂无商品图片</span></div><div class="photo-thumbs"><button v-for="(image, i) in images" :key="image" :class="{ selected: activeImage === i }" :aria-label="'查看第' + (i + 1) + '张商品图片'" @click="activeImage = i"><img @error="imageFailed" :src="image" :alt="p.name + ' 图片' + (i + 1)"/></button><span>商品图片</span></div></div>
   <div class="purchase-info"><div class="detail-category">{{ categoryName }}<span>商品编号 {{ String(p.id).padStart(5, '0') }}</span></div><h1>{{ p.name }}</h1><p class="product-description">{{ productDescription(p) }}</p><div class="purchase-price"><span>售价</span><strong><small>¥</small>{{ money(sku?.price) }}</strong><span class="price-note">以所选规格为准</span></div><div class="delivery-line"><span>配送</span><p>快递配送 <b>免运费</b></p></div><div class="delivery-line"><span>服务</span><p>支持售后申请 · 订单进度可查询</p></div>
    <fieldset class="sku-picker"><legend>选择规格</legend><button v-for="s in p.skus" :key="s.id" type="button" :class="{ selected: skuId === s.id }" :aria-pressed="skuId === s.id" :disabled="!s.enabled" @click="skuId = s.id">{{ s.name }}<Icon v-if="skuId === s.id" name="check" :size="13"/></button></fieldset>
    <div class="quantity-row"><span>购买数量</span><div class="quantity-stepper"><button aria-label="减少数量" :disabled="quantity <= 1" @click="quantity--">−</button><input v-model.number="quantity" type="number" min="1" :max="Math.max(1, Math.min(99, available))" aria-label="购买数量"/><button aria-label="增加数量" :disabled="quantity >= Math.min(99, available)" @click="quantity++">＋</button></div><small>{{ available ? '可售库存 ' + available + ' 件' : '该规格暂时无货' }}</small></div>
    <div class="purchase-buttons"><button class="primary" :disabled="busy || !sku || !available" @click="addToCart(true)">立即选购</button><button class="add-cart" :disabled="busy || !sku || !available" @click="addToCart()"><Icon name="bag" :size="18"/>加入购物车</button><button class="favorite-button" :class="{ saved: favorite }" :aria-pressed="favorite" :disabled="busy || favoriteLoading" @click="toggleFavorite"><Icon name="heart" :size="19"/>{{ favorite ? '已收藏' : '收藏' }}</button></div>
    <p class="notice" role="status">{{ message }}</p><RouterLink class="detail-consult" :to="{path:'/guide',query:{product:p.name}}"><Icon name="chat" :size="17"/>有选购问题？问问导购 <Icon name="chevron" :size="13"/></RouterLink>
   </div>
  </section>
  <section class="product-information"><div class="information-tabs" role="tablist" aria-label="商品信息" @keydown="switchInfoTab"><button v-for="item in [['description', '商品详情'], ['specs', '规格参数'], ['reviews', '买家评价']]" :key="item[0]" role="tab" :id="'info-tab-' + item[0]" aria-controls="info-panel" :tabindex="tab === item[0] ? 0 : -1" :aria-selected="tab === item[0]" :class="{ selected: tab === item[0] }" @click="tab = item[0]">{{ item[1] }}<span v-if="item[0] === 'reviews' && !reviewsLoading && !reviewsError"> {{ reviews.length }}</span></button></div><div id="info-panel" role="tabpanel" :aria-labelledby="'info-tab-' + tab" class="information-body"><template v-if="tab === 'description'"><div class="description-overview"><img v-if="images.length" :src="images[0]" :alt="p.name"/><div><span>{{ categoryName }}</span><h2>{{ p.name }}</h2><p>{{ productDescription(p) }}</p><dl><template v-for="[key, value] in specs" :key="key"><dt>{{ key }}</dt><dd>{{ value }}</dd></template></dl><RouterLink to="/guide" class="text-link">了解配送与售后 <Icon name="arrow" :size="16"/></RouterLink></div></div></template><template v-else-if="tab === 'specs'"><h3>当前规格：{{ sku?.name }}</h3><table class="spec-table"><tbody><tr><th>商品名称</th><td>{{ p.name }}</td></tr><tr><th>商品分类</th><td>{{ categoryName }}</td></tr><tr v-for="[key, value] in specs" :key="key"><th>{{ key }}</th><td>{{ value }}</td></tr><tr><th>规格编号</th><td>{{ sku?.id }}</td></tr></tbody></table></template><template v-else><article v-for="r in reviews" :key="r.id" class="review-item"><div class="review-avatar">{{ (r.nickname || '匿名')[0] }}</div><div><strong>{{ r.nickname || '匿名用户' }}</strong><span class="review-stars">{{ '★'.repeat(r.rating) }}{{ '☆'.repeat(5 - r.rating) }}</span><p>{{ r.content }}</p><small v-if="r.refunded" class="muted">该评价订单已退款</small></div></article><p v-if="reviewsLoading" role="status">正在加载评价…</p><p v-else-if="reviewsError" class="error" role="alert">{{ reviewsError }}</p><div v-if="!reviewsLoading && !reviews.length && !reviewsError" class="empty"><Icon name="chat" :size="30"/><h3>这件商品还没有评价</h3><p>完成购买并确认收货后，可以在订单中分享使用感受。</p></div></template></div></section>
  <section v-if="related.length"><div class="section-head"><div><h2>同类商品，再看看</h2><p>更多{{ categoryName }}商品</p></div><RouterLink :to="{ path: '/', query: { categoryId: p.category_id } }" class="text-link">浏览分类 <Icon name="arrow" :size="16"/></RouterLink></div><div class="products"><ProductCard v-for="item in related" :key="item.id" :product="item" :category="categoryName"/></div></section>
 </template><div v-else-if="!error" class="empty">正在加载商品信息…</div>
</template>
