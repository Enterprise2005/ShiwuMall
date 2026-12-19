import test from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
function setup(request){
 const source=readFileSync(new URL('../src/pages/Commerce.vue',import.meta.url),'utf8').split('<script setup>')[1].split('</script>')[0].replace(/^import .*$/gm,'').replace(/^onMounted.*$/gm,'')
 return new Function('ref','computed','watch','useRoute','request','statusLabels',source+';return {run,form,error,message,makeDefault}') (value=>({value}),fn=>({get value(){return fn()}}),()=>{},()=>({path:'/addresses'}),request,{})
}
const address={recipient:'李明',phone:'13800000000',detail:'地址',isDefault:false}
test('saving a new address clears its submitted fields',async()=>{const s=setup(async(path,options)=>options?{id:1}:[]);s.form.value={...address};await s.run('/addresses',s.form.value);assert.equal(s.form.value.recipient,'');assert.equal(s.form.value.id,undefined)})
test('failed address saving preserves edits',async()=>{const s=setup(async()=>{throw Error('offline')});s.form.value={id:1,...address};await s.run('/addresses/1',s.form.value,'PUT');assert.deepEqual(s.form.value,{id:1,...address});assert.equal(s.error.value,'offline')})
test('deleting an edited address exits edit mode even with null response',async()=>{const s=setup(async(path,options)=>options?null:[]);s.form.value={id:1,...address};await s.run('/addresses/1',undefined,'DELETE');assert.equal(s.form.value.id,undefined);assert.equal(s.form.value.recipient,'')})

test('pending address save snapshots request and preserves edits made while waiting',async()=>{
 let finish,sent
 const s=setup(async(path,options)=>{if(!options)return [];sent=options.body;return new Promise(resolve=>finish=resolve)})
 s.form.value={...address};const saving=s.run('/addresses',s.form.value);s.form.value.detail='changed while saving'
 assert.equal(sent.detail,address.detail);finish({id:1});await saving;assert.equal(s.form.value.detail,'changed while saving')
})
test('pending address save and deletion preserve a newly selected address draft',async()=>{
 let finish
 const s=setup(async(path,options)=>options?new Promise(resolve=>finish=resolve):[])
 s.form.value={id:1,...address};const saving=s.run('/addresses/1',s.form.value,'PUT');s.form.value={id:2,...address};finish({id:1});await saving;assert.equal(s.form.value.id,2)
 s.form.value={id:1,...address};const deleting=s.run('/addresses/1',undefined,'DELETE');s.form.value={id:2,...address};finish(null);await deleting;assert.equal(s.form.value.id,2)
})

test('a failed new customer operation cannot retain an old success notice',async()=>{const s=setup(async()=>{throw Error('new failure')});s.message.value='操作成功';await s.run('/addresses',address);assert.equal(s.message.value,'');assert.equal(s.error.value,'new failure')})
test('selecting a default only changes the flag and preserves address edits',async()=>{
 const calls=[]
 const s=setup(async(path,options)=>{if(options)calls.push([path,options.method,options.body]);return []})
 s.form.value={id:2,...address,detail:'unsaved'}
 await s.makeDefault(2)
 assert.equal(s.form.value.isDefault,true)
 await s.makeDefault(3)
 assert.equal(s.form.value.isDefault,false)
 assert.equal(s.form.value.detail,'unsaved')
 assert.deepEqual(calls,[['/addresses/2/default','PUT',undefined],['/addresses/3/default','PUT',undefined]])
})
