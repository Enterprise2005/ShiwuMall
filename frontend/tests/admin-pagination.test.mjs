import test from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
const file=readFileSync(new URL('../src/pages/Admin.vue',import.meta.url),'utf8')
const source=file.split('<script setup>')[1].split('</script>')[0].replace(/^import .*$/gm,'').replace(/^onMounted.*$/gm,'')
function setup(section,request){return new Function('ref','computed','useRoute','request',source+';return {load,page,rows,total,error,search,visibleRows,filter:()=>{'+file.match(/class="filters" @submit.prevent="(!serverPaged[^"]+)"/)[1].replace(/\bpage\b/g,'page.value')+'},count:()=>typeof paginationTotal!=="undefined"?paginationTotal.value:total.value}')(value=>({value}),fn=>({get value(){return fn()}}),()=>({params:{section}}),request)}
test('latest page wins over older success and failure',async()=>{for(const fail of [false,true]){const pending=[];const s=setup('users',()=>new Promise((resolve,reject)=>pending.push({resolve,reject})));const old=s.load();s.page.value=2;const current=s.load();pending[1].resolve({items:[{id:2}],total:40});await current;if(fail)pending[0].reject(Error('stale'));else pending[0].resolve({items:[{id:1}],total:1});await old;assert.deepEqual(s.rows.value,[{id:2}]);assert.equal(s.total.value,40);assert.equal(s.error.value,'')}})
test('filtering current server page preserves its page number',()=>{const s=setup('catalog',async()=>[]);s.page.value=2;s.filter();assert.equal(s.page.value,2)})
test('client filter resets to page one and counts filtered rows',async()=>{const s=setup('categories',async()=>Array.from({length:41},(_,id)=>({id,name:id===40?'match':'other'})));await s.load();s.page.value=3;s.search.value='match';s.filter();assert.equal(s.page.value,1);assert.equal(s.visibleRows.value.length,1);assert.equal(s.count(),1)})

test('failed server page keeps the successful page paired with retained records',async()=>{
 let fail=false;const s=setup('users',async()=>{if(fail)throw Error('offline');return {items:[{id:21}],total:60}})
 s.page.value=2;await s.load();s.page.value=3;fail=true;await s.load()
 assert.equal(s.page.value,2);assert.deepEqual(s.rows.value,[{id:21}]);assert.equal(s.error.value,'offline')
})

test('knowledge management can access entries beyond the latest 200',async()=>{
 let path
 const s=setup('knowledge',async url=>{path=url;return {items:[{id:7}],total:201}})
 s.page.value=11
 await s.load()
 assert.equal(path,'/admin/knowledge?page=11&pageSize=20')
 assert.deepEqual(s.visibleRows.value,[{id:7}])
 assert.equal(s.count(),201)
})
