import test from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
function setup(page){let finish,reject;let resets=0,pushes=0,calls=0;const account={user:{id:1,nickname:'A'}};const source=readFileSync(new URL('../src/'+page+'.vue',import.meta.url),'utf8').split('<script setup>')[1].split('</script>')[0].replace(/^import .*$/gm,'');const state=new Function('ref','reactive','computed','watch','onMounted','useRoute','useRouter','account','request','resetCsrf',source+';return {'+(page==='App'?'logout,logoutError':'save,password,form,passwords,error')+'}')(value=>({value}),value=>value,fn=>({get value(){return fn()}}),()=>{},()=>{},()=>({query:{},path:'/account'}),()=>({push:()=>pushes++}),account,()=>new Promise((resolve,fail)=>{calls++;finish=resolve;reject=fail}),()=>resets++);return {...state,account,finish:()=>finish({id:1,nickname:'updated A'}),reject:()=>reject(Error('offline')),calls:()=>calls,counts:()=>({resets,pushes})}}
for(const action of ['save','password'])test('late '+action+' response preserves a newer account and its drafts',async()=>{const s=setup('pages/AccountPage');s[action]();s.account.user={id:2,nickname:'B'};s.form.nickname='B draft';s.passwords.newPassword='B password';s.finish();await new Promise(resolve=>setImmediate(resolve));assert.equal(s.account.user.id,2);assert.equal(s.form.nickname,'B draft');assert.equal(s.passwords.newPassword,'B password');assert.equal(s.counts().resets,0)})
test('late logout preserves a newer login and route',async()=>{const s=setup('App');const saving=s.logout();s.account.user={id:2};s.finish();await saving;assert.equal(s.account.user.id,2);assert.deepEqual(s.counts(),{resets:0,pushes:0})})
for(const action of ['save','password'])test('current account '+action+' still completes',async()=>{const s=setup('pages/AccountPage');s[action]();s.finish();await new Promise(resolve=>setImmediate(resolve));if(action==='save')assert.equal(s.account.user.nickname,'updated A');else {assert.equal(s.account.user,null);assert.equal(s.counts().resets,1)}})
test('current logout clears session and navigates',async()=>{const s=setup('App');const saving=s.logout();s.finish();await saving;assert.equal(s.account.user,null);assert.deepEqual(s.counts(),{resets:1,pushes:1})})

test('late logout failure cannot show an alert in a newer account',async()=>{const s=setup('App');const pending=s.logout();s.account.user={id:2};s.reject();await pending;assert.equal(s.logoutError.value,'')})
test('current logout failure is visible and retry clears the error immediately',async()=>{const s=setup('App');let pending=s.logout();s.reject();await pending;assert.equal(s.logoutError.value,'offline');pending=s.logout();assert.equal(s.logoutError.value,'');s.finish();await pending;assert.equal(s.logoutError.value,'')})

for(const action of ['save','password'])test('late '+action+' failure cannot show an error for a newer account',async()=>{const s=setup('pages/AccountPage');s[action]();s.account.user={id:2,nickname:'B'};s.reject();await new Promise(resolve=>setImmediate(resolve));assert.equal(s.error.value,'')})
test('repeated clicks send one logout request and only navigate once',async()=>{
 const s=setup('App')
 const first=s.logout()
 const second=s.logout()
 s.finish()
 await new Promise(resolve=>setImmediate(resolve))
 assert.deepEqual(s.counts(),{resets:1,pushes:1})
 assert.equal(s.calls(),1)
})
