<script setup>
import {reactive,ref,watch} from 'vue'
import {account,request,resetCsrf} from '../api.js'
const mode=ref('login'),busy=ref(false),error=ref(''),message=ref('')
const form=reactive({username:'',password:'',nickname:''})

const passwords=reactive({oldPassword:'',newPassword:''})
watch(()=>account.user?.id,(id,previous)=>{if(id!==previous){form.nickname=account.user?.nickname||'';form.password='';passwords.oldPassword='';passwords.newPassword=''}},{immediate:true})
async function submit(action){if(busy.value)return;const user=account.user;busy.value=true;error.value='';message.value='';try{await action()}catch(e){if(account.user===user)error.value=e.message}finally{busy.value=false}}
function authenticate(){submit(async()=>{
 const user=account.user
 const body={username:form.username,password:form.password,...(mode.value==='register'?{nickname:form.nickname}:{})}
 const authenticated=await request('/auth/'+mode.value,{method:'POST',body})
 if(account.user!==user)return
 mode.value='login'
 account.user=authenticated
 form.password=''
 message.value='登录成功'
})}
function save(){submit(async()=>{
 const user=account.user,nickname=form.nickname
 const updated=await request('/auth/me',{method:'PATCH',body:{nickname}})
 if(account.user!==user)return
 if(updated.id!==user.id)throw Error('账户已变化，请刷新页面')
 user.nickname=updated.nickname
 if(form.nickname===nickname)form.nickname=updated.nickname
 message.value='资料已保存'
})}
function password(){submit(async()=>{const user=account.user;await request('/auth/password',{method:'POST',body:{...passwords}});if(account.user!==user)return;account.user=null;resetCsrf();passwords.oldPassword='';passwords.newPassword='';message.value='密码已修改，请重新登录'})}
</script>
<template>
 <div v-if="!account.user" class="account-login"><aside class="login-scene"><img src="/collection/reading-lamp-yellow.webp" alt="书桌上的阅读台灯"/><div><span>拾物 · 日常用品商店</span><h1>家里的小物，<br>桌上的好搭配。</h1><p>登录后，收藏喜欢的商品，<br>管理订单与收货地址。</p></div></aside><section class="login-form"><RouterLink class="text-link" to="/">返回商城 →</RouterLink><h1>{{mode==='login'?'欢迎回来':'创建拾物账户'}}</h1><p class="muted">{{mode==='login'?'登录后继续挑选你的日常所需。':'填好下面的信息，开始逛逛。'}}</p><div class="tabs"><button :disabled="busy" :aria-pressed="mode==='login'" @click="mode='login'">账户登录</button><button :disabled="busy" :aria-pressed="mode==='register'" @click="mode='register'">注册账户</button></div><p v-if="error" class="error" role="alert">{{error}}</p><p v-if="message" class="notice" role="status">{{message}}</p><form @submit.prevent="authenticate"><label>用户名<input v-model="form.username" :disabled="busy" autocomplete="username" required minlength="4" maxlength="32" pattern="[a-zA-Z0-9_]{4,32}" placeholder="4–32位字母、数字或下划线"></label><label v-if="mode==='register'">昵称<input v-model="form.nickname" :disabled="busy" required maxlength="40" autocomplete="nickname" placeholder="怎么称呼你"></label><label>密码<input v-model="form.password" :disabled="busy" type="password" :autocomplete="mode==='register'?'new-password':'current-password'" required :minlength="mode==='register'?10:1" maxlength="72" placeholder="请输入密码"></label><p v-if="mode==='register'" class="muted">密码至少10个字符，UTF-8编码最多72字节。</p><button class="primary full-width" :disabled="busy">{{busy?'处理中…':mode==='login'?'登录':'注册并登录'}}</button></form></section></div>
 <template v-else><section class="account-welcome"><span class="account-avatar">{{account.user.nickname[0]}}</span><div><p class="muted">个人中心</p><h1>你好，{{account.user.nickname}}</h1><p>管理账户资料和登录安全。</p></div><div class="account-shortcuts"><RouterLink to="/orders">查看订单 →</RouterLink><RouterLink to="/addresses">收货地址 →</RouterLink><RouterLink to="/favorites">我的收藏 →</RouterLink></div></section><p v-if="error" class="error" role="alert">{{error}}</p><p v-if="message" class="notice" role="status">{{message}}</p><div class="columns"><form class="panel" @submit.prevent="save"><h2>个人资料</h2><p class="muted">用户名：{{account.user.username}}</p><label>昵称<input v-model="form.nickname" required maxlength="40" :placeholder="account.user.nickname"></label><button class="primary" :disabled="busy">保存资料</button></form><form class="panel" @submit.prevent="password"><h2>登录安全</h2><label>原密码<input v-model="passwords.oldPassword" type="password" autocomplete="current-password" required maxlength="72"></label><label>新密码<input v-model="passwords.newPassword" type="password" autocomplete="new-password" required minlength="10" maxlength="72"></label><p class="muted">修改密码后，所有设备需重新登录。</p><button class="primary" :disabled="busy">修改密码</button></form></div></template>
</template>
