import test from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
function setup(user){
 const account={user};let watcher
 const source=readFileSync(new URL('../src/pages/AccountPage.vue',import.meta.url),'utf8').split('<script setup>')[1].split('</script>')[0].replace(/^import .*$/gm,'')
 const state=new Function('ref','reactive','watch','account','request','resetCsrf',source+';return {form,passwords,save,authenticate,busy,mode}') (value=>({value}),value=>value,(get,fn)=>{watcher=fn;fn(get())},account,async()=>({id:1,nickname:'saved'}),()=>{})
 return {...state,account,change:(id,old)=>watcher?.(id,old)}
}
test('profile initializes nickname for current account and replaces registration leftovers on login',()=>{const s=setup({id:1,nickname:'current'});assert.equal(s.form.nickname,'current');s.form.nickname='registration leftover';s.account.user={id:2,nickname:'next user'};s.change(2,1);assert.equal(s.form.nickname,'next user')})
test('saving profile does not overwrite a newer nickname draft for the same account',()=>{const s=setup({id:1,nickname:'current'});s.form.nickname='new draft';s.account.user={id:1,nickname:'saved'};s.change(1,1);assert.equal(s.form.nickname,'new draft')})
test('authentication fields and mode controls are disabled while submitting',()=>{const source=readFileSync(new URL('../src/pages/AccountPage.vue',import.meta.url),'utf8');for(const name of ['username','password'])assert.ok(source.includes('v-model="form.'+name+'" :disabled="busy"'));assert.match(source,/<button :disabled="busy" :aria-pressed="mode==='login'"/);assert.match(source,/<button :disabled="busy" :aria-pressed="mode==='register'"/)})

test('changing accounts clears password drafts from the previous identity',()=>{const s=setup({id:1,nickname:'first'});s.form.password='login secret';s.passwords.oldPassword='old secret';s.passwords.newPassword='new secret';s.account.user={id:2,nickname:'second'};s.change(2,1);assert.equal(s.form.password,'');assert.equal(s.passwords.oldPassword,'');assert.equal(s.passwords.newPassword,'')})
test('profile updates for the same identity retain password drafts',()=>{const s=setup({id:1,nickname:'first'});s.passwords.newPassword='current draft';s.change(1,1);assert.equal(s.passwords.newPassword,'current draft')})
test('saving a nickname preserves the session identity used by pending logout',async()=>{
 const user={id:1,nickname:'before'}
 const s=setup(user)
 s.form.nickname=' saved '
 s.save()
 await new Promise(resolve=>setImmediate(resolve))
 assert.equal(s.account.user,user)
 assert.equal(user.nickname,'saved')
 assert.equal(s.form.nickname,'saved')
})
test('a late login response cannot replace a different active account',async()=>{
 const s=setup(null)
 s.authenticate()
 s.account.user={id:9,nickname:'other'}
 await new Promise(resolve=>setImmediate(resolve))
 assert.equal(s.account.user.id,9)
})

test('registration leaves the login form ready for the next sign-in',async()=>{
 const s=setup(null)
 s.mode.value='register'
 s.authenticate()
 await new Promise(resolve=>setImmediate(resolve))
 assert.equal(s.account.user.id,1)
 assert.equal(s.mode.value,'login')
})
