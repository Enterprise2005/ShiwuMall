import test from 'node:test'
import assert from 'node:assert/strict'
import {request,resetCsrf,account,restore} from '../src/api.js'
test('multipart uploads use shared CSRF/session handling and preserve FormData',async()=>{const original=globalThis.fetch,calls=[];globalThis.fetch=async(path,options)=>{calls.push({path,options});return {ok:true,status:200,json:async()=>({data:path.endsWith('/csrf')?{token:'test-token'}:{id:1}})}};try{resetCsrf();const form=new FormData();form.append('file',new Blob(['image'],{type:'image/png'}),'image.png');await request('/admin/catalog/products/1/images',{method:'POST',body:form});const upload=calls[1];assert.equal(upload.options.body,form);assert.equal(upload.options.headers['Content-Type'],undefined);assert.equal(upload.options.headers['X-CSRF-Token'],'test-token');assert.equal(upload.options.credentials,'same-origin');account.user={id:1};globalThis.fetch=async()=>({ok:false,status:401,json:async()=>({message:'请先登录'})});await assert.rejects(request('/cart'),/请先登录/);assert.equal(account.user,null)}finally{globalThis.fetch=original;resetCsrf()}})

test('an old unauthorized response cannot clear a newer login',async()=>{
 const original=globalThis.fetch;let release;
 try{account.user={id:1};globalThis.fetch=()=>new Promise(r=>release=r);const pending=request('/cart');account.user={id:2};release({status:401,ok:false,json:async()=>({message:'expired'})});await assert.rejects(pending,/expired/);assert.equal(account.user.id,2)}finally{globalThis.fetch=original;account.user=null}
})
test('late session restore cannot overwrite a newer login on success or failure',async()=>{
 const original=globalThis.fetch;
 try{for(const status of [200,401]){let release;account.user=null;account.ready=false;globalThis.fetch=()=>new Promise(r=>release=r);const pending=restore();account.user={id:2};release({status,ok:status===200,json:async()=>({data:{id:1},message:'expired'})});await pending;assert.equal(account.user.id,2);assert.equal(account.ready,true)}}finally{globalThis.fetch=original;account.user=null}
})

test('JSON request captures submitted fields before awaiting CSRF',async()=>{
 const original=globalThis.fetch;let release;const submitted={nickname:'submitted'},calls=[];
 try{resetCsrf();globalThis.fetch=async(path,options)=>{if(path.endsWith('/csrf'))return new Promise(r=>release=r);calls.push(options);return {status:200,ok:true,json:async()=>({data:{}})}};const pending=request('/auth/me',{method:'PATCH',body:submitted});submitted.nickname='next draft';release({status:200,ok:true,json:async()=>({data:{token:'test'}})});await pending;assert.deepEqual(JSON.parse(calls[0].body),{nickname:'submitted'})}finally{globalThis.fetch=original;resetCsrf()}
})

test('successful HTTP status still rejects malformed API responses',async()=>{
 const original=globalThis.fetch;
 try{for(const json of [async()=>{throw Error('HTML response')},async()=>null,async()=>({message:'login page'})]){globalThis.fetch=async()=>({status:200,ok:true,json});await assert.rejects(request('/cart'),/服务器响应格式异常/)}globalThis.fetch=async()=>({status:200,ok:true,json:async()=>({data:null})});assert.equal(await request('/cart'),null)}finally{globalThis.fetch=original}
})

test('API failures preserve the business code for price confirmation recovery',async()=>{const original=globalThis.fetch;try{resetCsrf();globalThis.fetch=async path=>path.endsWith('/csrf')?{status:200,ok:true,json:async()=>({data:{token:'test'}})}:{status:409,ok:false,json:async()=>({code:'PRICE_CHANGED',message:'price changed',data:null})};await assert.rejects(request('/orders',{method:'POST',body:{}}),error=>error.code==='PRICE_CHANGED')}finally{globalThis.fetch=original;resetCsrf()}})

test('concurrent mutations share one CSRF bootstrap request',async()=>{
 const original=globalThis.fetch,calls=[];let release;
 try{resetCsrf();globalThis.fetch=async(path,options)=>{calls.push({path,options});if(path.endsWith('/csrf'))return new Promise(resolve=>release=resolve);return {status:200,ok:true,json:async()=>({data:{}})}};
 const first=request('/cart',{method:'POST',body:{}}),second=request('/addresses',{method:'POST',body:{}});
 assert.equal(calls.filter(c=>c.path.endsWith('/csrf')).length,1);release({status:200,ok:true,json:async()=>({data:{token:'shared'}})});await Promise.all([first,second]);assert.equal(calls.filter(c=>c.options.headers['X-CSRF-Token']==='shared').length,2)
 }finally{globalThis.fetch=original;resetCsrf()}
})

test('CSRF bootstrap failure can be retried',async()=>{const original=globalThis.fetch;let attempts=0;try{resetCsrf();globalThis.fetch=async path=>{if(path.endsWith('/csrf')&&++attempts===1)throw Error('offline');return {status:200,ok:true,json:async()=>({data:path.endsWith('/csrf')?{token:'retry'}:{}})}};await assert.rejects(request('/cart',{method:'POST'}),/offline/);await request('/cart',{method:'POST'});assert.equal(attempts,2)}finally{globalThis.fetch=original;resetCsrf()}})
test('obsolete CSRF failure cannot discard a newer session token',async()=>{const original=globalThis.fetch;let release;const tokens=[];try{resetCsrf();globalThis.fetch=async(path,options)=>{if(path.endsWith('/csrf'))return {status:200,ok:true,json:async()=>({data:{token:'token'+tokens.length}})};tokens.push(options.headers['X-CSRF-Token']);if(tokens.length===1)return new Promise(resolve=>release=resolve);return {status:200,ok:true,json:async()=>({data:{}})}};const old=request('/cart',{method:'POST'});await new Promise(resolve=>setImmediate(resolve));resetCsrf();await request('/cart',{method:'POST'});release({status:403,ok:false,json:async()=>({code:'CSRF_INVALID',message:'old invalid'})});await assert.rejects(old,/old invalid/);await request('/cart',{method:'POST'});assert.deepEqual(tokens,['token0','token1','token1'])}finally{globalThis.fetch=original;resetCsrf()}})

test('resetting session during token bootstrap prevents the old mutation from being sent',async()=>{const original=globalThis.fetch;let release,writes=0;try{resetCsrf();globalThis.fetch=async path=>path.endsWith('/csrf')?new Promise(resolve=>release=resolve):(writes++,{status:200,ok:true,json:async()=>({data:{}})});const pending=request('/cart',{method:'POST'});resetCsrf();release({status:200,ok:true,json:async()=>({data:{token:'obsolete'}})});await assert.rejects(pending,/安全令牌已变化/);assert.equal(writes,0)}finally{globalThis.fetch=original;resetCsrf()}})

test('expired authenticated session refreshes token before the next login',async()=>{
 const original=globalThis.fetch
 let bootstraps=0,loginToken
 try{
  resetCsrf()
  account.user={id:1}
  globalThis.fetch=async(path,options)=>{
   if(path.endsWith('/csrf'))return {ok:true,status:200,json:async()=>({data:{token:'t'+(++bootstraps)}})}
   if(path.endsWith('/orders'))return {ok:false,status:401,json:async()=>({code:'SESSION_EXPIRED',message:'expired'})}
   if(path.endsWith('/login'))loginToken=options.headers['X-CSRF-Token']
   return {ok:true,status:200,json:async()=>({data:{}})}
  }
  await request('/cart',{method:'POST'})
  await assert.rejects(request('/orders'),/expired/)
  await request('/auth/login',{method:'POST'})
  assert.equal(loginToken,'t2')
 }finally{globalThis.fetch=original;account.user=null;resetCsrf()}
})

test('a write waiting for a token is cancelled when the account changes',async()=>{
 const original=globalThis.fetch
 let release,writes=0
 try{
  resetCsrf()
  account.user={id:1}
  globalThis.fetch=async path=>{
   if(path.endsWith('/csrf'))return new Promise(resolve=>{release=resolve})
   writes++
   return {ok:true,status:200,json:async()=>({data:{}})}
  }
  const pending=request('/cart',{method:'POST'})
  account.user={id:2}
  release({ok:true,status:200,json:async()=>({data:{token:'old'}})})
  await assert.rejects(pending,/账户/)
  assert.equal(writes,0)
 }finally{globalThis.fetch=original;account.user=null;resetCsrf()}
})

test('invalid CSRF checks the session without repeating the submitted operation',async()=>{
 const original=globalThis.fetch
 try{
  for(const current of [null,{id:1},{id:2}]){
   resetCsrf()
   account.user={id:1}
   const calls=[]
   globalThis.fetch=async path=>{
    calls.push(path)
    if(path.endsWith('/csrf'))return {ok:true,status:200,json:async()=>({data:{token:'test'}})}
    if(path.endsWith('/me'))return current?{ok:true,status:200,json:async()=>({data:current})}:{ok:false,status:401,json:async()=>({message:'expired'})}
    return {ok:false,status:403,json:async()=>({code:'CSRF_INVALID',message:'refresh'})}
   }
   await assert.rejects(request('/orders',{method:'POST'}),/refresh/)
   assert.deepEqual(calls,['/api/auth/csrf','/api/orders','/api/auth/me'])
   assert.equal(account.user?.id,current?.id===1?1:undefined)
  }
 }finally{globalThis.fetch=original;account.user=null;resetCsrf()}
})

test('a lost write response times out without replaying the mutation',async t=>{
 resetCsrf()
 let writes=0
 t.mock.timers.enable({apis:['setTimeout']})
 t.mock.method(globalThis,'fetch',async(path,{signal})=>{
  if(path.endsWith('/csrf'))return {ok:true,status:200,json:async()=>({data:{token:'fixture'}})}
  writes++
  return {ok:true,status:200,json:()=>new Promise((_,reject)=>{
   signal.addEventListener('abort',()=>reject(signal.reason))
   queueMicrotask(()=>t.mock.timers.tick(45000))
  })}
 })
 try{
  await assert.rejects(request('/orders',{method:'POST',body:{}}),/超时.*核对/)
  assert.equal(writes,1)
 }finally{resetCsrf()}
})

test('another tab invalidates the old profile and only the latest restore can finish',async t=>{
 const {startSessionSync}=await import('../src/api.js')
 const sent=[],pending=[]
 let channel
 const Original=globalThis.BroadcastChannel
 globalThis.BroadcastChannel=class {
  constructor(){channel=this}
  postMessage(value){sent.push(value)}
  close(){this.closed=true}
 }
 t.mock.method(globalThis,'fetch',async path=>{
  const data=path.endsWith('/me')?await new Promise(resolve=>pending.push(resolve)):path.endsWith('/csrf')?{token:'fixture'}:null
  return {status:200,ok:true,json:async()=>({data})}
 })
 resetCsrf()
 const stop=startSessionSync()
 try{
  account.user={id:1}
  await request('/auth/logout',{method:'POST'})
  assert.deepEqual(sent,['changed'])
  channel.onmessage()
  assert.equal(account.user,null)
  assert.equal(account.ready,false)
  channel.onmessage()
  pending[0]({id:1})
  await new Promise(resolve=>setImmediate(resolve))
  assert.equal(account.user,null)
  assert.equal(account.ready,false)
  pending[1]({id:2})
  await new Promise(resolve=>setImmediate(resolve))
  assert.equal(account.user.id,2)
  assert.equal(account.ready,true)
  assert.deepEqual(sent,['changed'])
 }finally{
  stop()
  globalThis.BroadcastChannel=Original
  resetCsrf()
  account.user=null
 }
 assert.equal(channel.closed,true)
})
