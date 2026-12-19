import test from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
function setup(){
 const pending=[],account={user:{id:1}},watchers=[]
 const source=readFileSync(new URL('../src/pages/Product.vue',import.meta.url),'utf8').split('<script setup>')[1].split('</script>')[0].replace(/^import .*$/gm,'').replace(/onMounted\([\s\S]*$/,'')
 const state=new Function('ref','computed','watch','useRoute','useRouter','account','request',source+';return {favorite,toggleFavorite,p,busy,error}') (value=>({value}),fn=>({get value(){return fn()}}),(get,fn,options)=>{if(options?.immediate){watchers.push(fn);fn(account.user)}},()=>({params:{id:'1'}}),()=>({}),account,(path,options)=>new Promise((resolve,reject)=>pending.push({path,options,resolve,reject})))
 state.p.value={id:1};return {...state,account,pending,change:()=>watchers[0](account.user)}
}
test('initial favorite loading blocks mutation and logout invalidates its result',async()=>{const s=setup();const ignored=s.toggleFavorite();assert.equal(s.pending.length,1);s.account.user=null;await s.change();s.pending[0].resolve([{id:1}]);await Promise.resolve();assert.equal(s.favorite.value,false)})
test('old account mutation cannot overwrite the new account favorite state',async()=>{const s=setup();s.pending[0].resolve([]);await Promise.resolve();const saving=s.toggleFavorite();s.account.user={id:2};const loading=s.change();s.pending[2].resolve([{id:1}]);await loading;s.pending[1].resolve(null);await saving;assert.equal(s.favorite.value,true);assert.equal(s.pending[1].options.method,'POST')})
test('failed favorite loading can be retried without issuing a blind write',async()=>{const s=setup();s.pending[0].reject(Error('offline'));await Promise.resolve();const retry=s.toggleFavorite();assert.equal(s.pending[1].path,'/favorites');assert.equal(s.pending[1].options,undefined);s.pending[1].resolve([{id:1}]);await retry;assert.equal(s.error.value,'');const removing=s.toggleFavorite();assert.equal(s.pending[2].options.method,'DELETE');s.pending[2].resolve(null);await removing;assert.equal(s.favorite.value,false)})
