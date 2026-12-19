import test from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
async function loadReviews(fail,beforeLoad=()=>{},skus=[]){let mount;const source=readFileSync(new URL('../src/pages/Product.vue',import.meta.url),'utf8').split('<script setup>')[1].split('</script>')[0].replace(/^import .*$/gm,'');const state=new Function('ref','computed','watch','onMounted','useRoute','useRouter','account','request',source+`;return {skuId,reviews,reviewsError,reviewLoading:()=>reviewsLoading.value}`)(value=>({value}),fn=>({get value(){return fn()}}),()=>{},fn=>mount=fn,()=>({params:{id:'1'}}),()=>({}),{user:null},async path=>{if(path==='/products/1')return {id:1,category_id:2,skus};if(path.endsWith('/reviews')&&fail)throw Error('review network offline');return []});beforeLoad(state);await mount();return state}
test('failed review request is distinguished from an empty review list',async()=>{const s=await loadReviews(true);assert.match(s.reviewsError.value,/评价加载失败/);assert.deepEqual(s.reviews.value,[])})
test('successful empty review response does not create a loading error',async()=>{const s=await loadReviews(false);assert.equal(s.reviewsError.value,'');assert.deepEqual(s.reviews.value,[])})

test('review loading is separate from a successful zero-review response',async()=>{const s=await loadReviews(false,state=>assert.equal(state.reviewLoading(),true));assert.equal(s.reviewLoading(),false)})

test('initial SKU prefers available stock and still displays a sold-out option',async()=>{
 const sold={id:1,enabled:true,stock:3,reserved:3}
 const available={id:2,enabled:true,stock:1,reserved:0}
 assert.equal((await loadReviews(false,undefined,[sold,available])).skuId.value,2)
 assert.equal((await loadReviews(false,undefined,[sold])).skuId.value,1)
})

test('initial available SKU matches the lowest purchasable card price',async()=>{
 const options=[{id:1,enabled:true,stock:2,price:20},{id:2,enabled:true,stock:2,price:9},{id:3,enabled:true,stock:0,price:1}]
 assert.equal((await loadReviews(false,undefined,options)).skuId.value,2)
})

test('gallery keeps the selected photo if an earlier thumbnail fails and falls back when all fail',()=>{
 const source=readFileSync(new URL('../src/pages/Product.vue',import.meta.url),'utf8').split('<script setup>')[1].split('</script>')[0].replace(/^import .*$/gm,'')
 const s=new Function('ref','computed','watch','onMounted','useRoute','useRouter','account',source+';return {p,activeImage,images,imageFailed}')(
  value=>({value}),fn=>({get value(){return fn()}}),()=>{},()=>{},()=>({}),()=>({}),{user:null})
 s.p.value={images:[{id:1},{id:2},{id:3}]}
 s.activeImage.value=2
 const fail=id=>s.imageFailed({target:{getAttribute:()=>'/api/catalog/images/'+id}})
 fail(1)
 fail(1)
 assert.equal(s.images.value[s.activeImage.value],'/api/catalog/images/3')
 fail(3)
 assert.equal(s.images.value[s.activeImage.value],'/api/catalog/images/2')
 fail(2)
 assert.deepEqual(s.images.value,[])
})
