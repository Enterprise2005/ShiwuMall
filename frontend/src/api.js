import {reactive} from 'vue'
export const account=reactive({user:null,ready:false})
let csrf,csrfPending,csrfVersion=0
let sessionChannel,restoreSequence=0
const sessionActions=new Set(['/auth/login','/auth/register','/auth/logout','/auth/password'])

// 同源标签只通知身份变更，用户资料和令牌始终由当前页向服务器重新获取。
export function startSessionSync(){
 if(typeof BroadcastChannel==='undefined'||sessionChannel)return
 let channel
 try{channel=new BroadcastChannel('shiwu-mall-session')}catch{return}
 sessionChannel=channel
 channel.onmessage=()=>{
  resetCsrf()
  account.ready=false
  account.user=null
  restore()
 }
 return ()=>{
  channel.close()
  sessionChannel=undefined
 }
}
export async function request(path,options={}) {
 const user=account.user
 const method=options.method||'GET'
 const multipart=options.body instanceof FormData
 const body=options.body===undefined?undefined:multipart?options.body:JSON.stringify(options.body)
 if(method!=='GET'&&!csrf){
  const version=csrfVersion
  const pending=csrfPending||(csrfPending=request('/auth/csrf'))
  try{
   const result=await pending
   if(version!==csrfVersion)throw new Error('安全令牌已变化，请重新操作')
   if(account.user?.id!==user?.id){
    if(csrfPending===pending)resetCsrf()
    throw new Error('账户已变化，请重新操作')
   }
   if(!result?.token)throw new Error('未获取到安全令牌，请重新操作')
   if(csrfPending===pending)csrf=result.token
  }finally{
   if(csrfPending===pending)csrfPending=undefined
  }
 }
 const sentCsrf=csrf
 const controller=new AbortController()
 const cancel=()=>controller.abort(options.signal.reason)
 if(options.signal?.aborted)cancel()
 else options.signal?.addEventListener('abort',cancel,{once:true})
 const timer=setTimeout(()=>controller.abort(new DOMException('请求超时','TimeoutError')),45000)
 let response,result
 try{
  response=await fetch('/api'+path,{
   ...options,signal:controller.signal,credentials:'same-origin',
   headers:{...(!multipart?{'Content-Type':'application/json'}:{}),...(method!=='GET'?{'X-CSRF-Token':sentCsrf}:{}),...options.headers},body
  })
  result=await response.json().catch(()=>null)
  controller.signal.throwIfAborted()
 }catch(error){
  if(controller.signal.reason?.name==='TimeoutError'){
   throw new Error(method==='GET'?'请求超时，请稍后重试':'请求超时，操作结果未知，请先刷新核对')
  }
  throw error
 }finally{
  clearTimeout(timer)
  options.signal?.removeEventListener('abort',cancel)
 }
 if(response.status===401&&account.user===user){
  account.user=null
  if(user)resetCsrf()
 }
 if(method!=='GET'&&response.status===403&&result?.code==='CSRF_INVALID'&&csrf===sentCsrf){
  resetCsrf()
  // 写请求先检查令牌。会话已过期时也可能先返回 403，只核对身份，不重放写请求。
  if(user&&account.user===user){
   const current=await request('/auth/me').catch(()=>null)
   if(account.user===user&&current?.id!==user.id)account.user=null
  }
 }
 if(!result||typeof result!=='object'||response.ok&&!Object.hasOwn(result,'data'))throw new Error('服务器响应格式异常')
 if(!response.ok) throw Object.assign(new Error(result.message||'请求失败'),{code:result.code})
 if(method==='POST'&&sessionActions.has(path))sessionChannel?.postMessage('changed')
 return result.data
}
export async function restore(){
 const user=account.user,version=++restoreSequence
 try{
  const restored=await request('/auth/me')
  if(version===restoreSequence&&account.user===user)account.user=restored
 }catch{
  if(version===restoreSequence&&account.user===user)account.user=null
 }finally{
  if(version===restoreSequence)account.ready=true
 }
}
export function resetCsrf(){csrfVersion++;csrf=undefined;csrfPending=undefined}
