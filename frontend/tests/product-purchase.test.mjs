import test from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
function setup(){
 const route={params:{id:'1'},fullPath:'/product/1'},pushes=[];let finish,navigated=()=>{}
 const source=readFileSync(new URL('../src/pages/Product.vue',import.meta.url),'utf8').split('<script setup>')[1].split('</script>')[0].replace(/^import .*$/gm,'').replace(/onMounted\([\s\S]*$/,'')
 const state=new Function('ref','computed','watch','useRoute','useRouter','account','request',source+';return {p,skuId,addToCart,busy}') (value=>({value}),fn=>({get value(){return fn()}}),(get,callback)=>{if(typeof get==='function'&&get()===route.fullPath)navigated=callback},()=>route,()=>({push:path=>pushes.push(path)}),{user:null},()=>new Promise(resolve=>finish=resolve))
 state.p.value={skus:[{id:11,stock:10,reserved:0}]};state.skuId.value=11;return {...state,route,pushes,finish:()=>finish({}),navigate:path=>{route.fullPath=path;navigated()}}
}
test('late buy-now response preserves a newer user navigation',async()=>{const s=setup();const adding=s.addToCart(true);s.route.fullPath='/favorites';s.finish();await adding;assert.deepEqual(s.pushes,[])})
test('buy-now still opens cart when the user stays on the product',async()=>{const s=setup();const adding=s.addToCart(true);s.finish();await adding;assert.deepEqual(s.pushes,['/cart'])})

test('buy-now from a discarded product visit cannot redirect a later visit to the same URL',async()=>{const s=setup();const adding=s.addToCart(true);s.navigate('/favorites');s.navigate('/product/1');s.finish();await adding;assert.deepEqual(s.pushes,[])})
