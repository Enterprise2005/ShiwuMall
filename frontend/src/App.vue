<script setup>
import { computed, onMounted, ref, watch } from "vue";
import { useRoute, useRouter } from "vue-router";
import { account, restore, request, resetCsrf } from "./api.js";
import Icon from "./components/Icon.vue";
import AccountPage from "./pages/AccountPage.vue";
const route = useRoute(),
  router = useRouter();
const search = ref(""),
  menu = ref(null),
  logoutError = ref(""),
  loggingOut = ref(false);
const admin = computed(() => route.path.startsWith("/admin"));
watch(
  () => route.query.q,
  (value) => {
    search.value = String(value || "");
  },
  { immediate: true },
);
onMounted(() => restore());
watch(
  () => route.fullPath,
  () => {
    if (menu.value) menu.value.open = false;
  },
);
function find() {
  router.push({
    path: "/catalog",
    query: {
      q: search.value.trim() || undefined,
      categoryId: route.query.categoryId,
    },
  });
}
async function logout() {
  if (loggingOut.value) return;
  loggingOut.value = true;
  const user = account.user;
  logoutError.value = "";
  try {
    await request("/auth/logout", { method: "POST" });
    if (account.user !== user) return;
    account.user = null;
    resetCsrf();
    router.push("/");
  } catch (e) {
    if (account.user === user) logoutError.value = e.message;
  } finally {
    loggingOut.value = false;
  }
}
</script>
<template>
  <header class="mast">
    <div class="site-width mast-row">
      <RouterLink class="wordmark" to="/" aria-label="拾物商城首页">
        <span>SHIWU</span> 拾物
      </RouterLink>
      <nav aria-label="主导航">
        <RouterLink to="/" :class="{ active: route.fullPath === '/' }"
          >首页</RouterLink
        >
        <RouterLink
          to="/catalog"
          :class="{
            active:
              route.path === '/catalog' ||
              (route.path === '/' && route.fullPath !== '/'),
          }"
          >全部商品</RouterLink
        >
        <RouterLink to="/guide" class="guide-link"
          ><Icon name="sparkle" :size="18" />智能导购</RouterLink
        >
        <RouterLink to="/orders">我的订单</RouterLink>
      </nav>
      <form class="lookup" @submit.prevent="find">
        <button aria-label="搜索商品"><Icon name="search" :size="18" /></button>
        <input
          type="search"
          v-model="search"
          aria-label="搜索商城商品"
          :placeholder="
            route.query.categoryId ? '在分类中搜索' : '搜索商品名称'
          "
        />
      </form>
      <div class="quick">
        <RouterLink to="/favorites" aria-label="我的收藏" title="我的收藏"
          ><Icon name="heart" :size="22"
        /></RouterLink>
        <RouterLink to="/cart" aria-label="购物车" title="购物车"
          ><Icon name="bag" :size="22"
        /></RouterLink>
        <RouterLink v-if="!account.user" to="/account" aria-label="登录或注册"
          ><Icon name="user" :size="22" /><span>登录</span></RouterLink
        >
        <details
          v-else
          ref="menu"
          @keydown.esc="menu.open = false"
          @focusout="
            !$event.currentTarget.contains($event.relatedTarget) &&
            (menu.open = false)
          "
        >
          <summary aria-label="账户菜单">
            <Icon name="user" :size="22" /><span>{{
              account.user.nickname
            }}</span>
          </summary>
          <div>
            <RouterLink to="/account">个人中心</RouterLink
            ><RouterLink to="/addresses">收货地址</RouterLink
            ><RouterLink v-if="account.user.role === 'ADMIN'" to="/admin"
              >管理后台</RouterLink
            ><button :disabled="loggingOut" @click="logout">退出登录</button>
          </div>
        </details>
      </div>
    </div>
  </header>
  <p v-if="logoutError" class="error site-width" role="alert">
    {{ logoutError }}
  </p>
  <main :class="{ 'admin-main': admin }">
    <p v-if="(route.meta.requiresAuth || route.path === '/account') && !account.ready" role="status">
      正在确认登录状态…
    </p>
    <AccountPage v-else-if="route.meta.requiresAuth && !account.user" :key="route.fullPath" />
    <RouterView v-else :key="route.meta.requiresAuth ? account.user.id + ':' + route.fullPath : route.fullPath" />
  </main>
  <footer class="site-footer">
    <div class="site-width service-strip">
      <div>
        <Icon name="truck" :size="26" /><span
          ><strong>全场免运费</strong
          ><small>结算时清楚查看应付金额</small></span
        >
      </div>
      <div>
        <Icon name="order" :size="26" /><span
          ><strong>订单随时查</strong
          ><small>付款、发货、售后进度可查看</small></span
        >
      </div>
      <div>
        <Icon name="chat" :size="26" /><span
          ><strong>选购有帮助</strong><small>按预算和用途查找商品</small></span
        >
      </div>
    </div>
    <div class="site-width footer-content">
      <div class="footer-about">
        <h2>拾物</h2>
        <p>日常用得上的，慢慢挑，认真选。</p>
        <p class="muted">家居日用 / 阅读文具 / 出行随身 / 数码配件</p>
      </div>
      <div>
        <h3>购物服务</h3>
        <RouterLink to="/orders">订单查询</RouterLink
        ><RouterLink to="/addresses">地址管理</RouterLink
        ><RouterLink to="/cart">购物车</RouterLink>
      </div>
      <div>
        <h3>我的账户</h3>
        <RouterLink to="/account">账户与安全</RouterLink
        ><RouterLink to="/favorites">我的收藏</RouterLink>
      </div>
      <div>
        <h3>需要帮助？</h3>
        <p>商品选择、配送和售后问题</p>
        <RouterLink class="footer-consult" to="/guide"
          >咨询导购 <Icon name="arrow" :size="15"
        /></RouterLink>
      </div>
    </div>
    <div class="footer-bottom">
      拾物商城 · 演示版<span>支付、退款及物流均为模拟演示</span>
    </div>
  </footer>
</template>
