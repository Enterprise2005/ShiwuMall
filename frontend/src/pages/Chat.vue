<script setup>
import { ref, onMounted } from "vue";
import { useRoute } from "vue-router";
import { request } from "../api.js";
const categories = ref([]),
  categoryError = ref(""),
  categoryId = ref("");
const messages = ref([]),
  message = ref(""),
  budget = ref(""),
  keyword = ref(""),
  busy = ref(false),
  error = ref("");
const product = useRoute().query?.product;
if (typeof product === "string" && product.trim()) {
  const name = product.trim().slice(0, 80);
  suggest("想了解一下「" + name + "」的规格和价格", "", name);
}
async function load() {
  if (busy.value) return;
  busy.value = true;
  error.value = "";
  try {
    messages.value = await request("/chat");
  } catch (e) {
    error.value = e.message;
  } finally {
    busy.value = false;
  }
}
onMounted(initialize);
async function initialize() {
  const draft = window.history.state?.guideDraft;
  if (typeof draft === "string" && !product) message.value = draft;
  await Promise.all([load(), loadCategories()]);
}
async function loadCategories() {
  categoryError.value = "";
  try {
    categories.value = await request("/categories");
  } catch (e) {
    categoryError.value = e.message;
  }
}
function suggest(text, limit = "", word = "") {
  message.value = text;
  budget.value = limit;
  keyword.value = word;
}
async function send() {
  if (busy.value) return;
  busy.value = true;
  error.value = "";
  const text = message.value;
  try {
    const d = await request("/chat", {
      method: "POST",
      body: {
        message: text,
        categoryId: categoryId.value ? Number(categoryId.value) : null,
        budget: budget.value === "" ? null : Number(budget.value),
        keyword: keyword.value,
      },
    });
    messages.value.push(
      { role: "user", content: text },
      { role: "assistant", content: d.answer, ...d },
    );
    if (messages.value.length > 30) messages.value = messages.value.slice(-30);
    if (message.value === text) message.value = "";
  } catch (e) {
    if (e.code === "CHAT_CLEARED") messages.value = [];
    error.value = e.message;
  } finally {
    busy.value = false;
  }
}
async function clear() {
  if (busy.value) return;
  if (!confirm("清空你的聊天记录？")) return;
  busy.value = true;
  error.value = "";
  try {
    await request("/chat", { method: "DELETE" });
    messages.value = [];
  } catch (e) {
    error.value = e.message;
  } finally {
    busy.value = false;
  }
}
</script>
<template>
  <section class="intro">
    <p class="eyebrow">拾物 · 选购服务</p>
    <h1>智能导购</h1>
    <p>按预算找商品，查询配送和售后规则，也可以看看自己的订单。</p>
  </section>
  <div class="chat-layout">
    <aside class="panel">
      <h2>选购偏好</h2>
      <p v-if="categoryError" class="error" role="alert">
        分类加载失败，{{ categoryError }}
        <button type="button" @click="loadCategories">重新加载分类</button>
      </p>
      <label
        >商品分类<select v-model="categoryId">
          <option value="">全部分类</option>
          <option v-for="c in categories" :key="c.id" :value="c.id">
            {{ c.name }}
          </option>
        </select></label
      ><label
        >预算上限<input
          v-model="budget"
          form="guide-question"
          type="number"
          min="0"
          step="0.01"
          max="9999999"
          placeholder="不限" /></label
      ><label
        >关键词<input v-model="keyword" form="guide-question" maxlength="100" placeholder="例如：台灯、保温杯"
      /></label>
      <p class="muted">
        这里会根据商城在售商品与已发布规则回答，订单仅查询你自己的账户。
      </p>
      <button :disabled="busy" @click="clear">清空聊天记录</button>
    </aside>
    <section class="panel">
      <div v-if="!messages.length" class="guide-welcome">
        <h2>你好，想找点什么？</h2>
        <p>可以先选一个问题，也可以直接输入你的需求。</p>
        <div class="guide-suggestions">
          <button
            type="button"
            @click="suggest('推荐200元以内的台灯', '200', '台灯')"
          >
            200元以内的台灯</button
          ><button type="button" @click="suggest('配送和运费怎么计算？')">
            配送与运费</button
          ><button type="button" @click="suggest('查一下我的订单')">
            查询我的订单
          </button>
        </div>
      </div>
      <article
        v-for="(m, i) in messages"
        :key="i"
        class="bubble"
        :class="m.role"
      >
        <strong>{{ m.role === "user" ? "你" : "拾物导购" }}</strong>
        <p>{{ m.content }}</p>
        <p v-if="m.filters" class="muted">
          本次筛选：分类
          {{
            categories.find((c) => c.id === m.filters.categoryId)?.name ||
            "不限"
          }}
          · 预算 {{ m.filters.budget ?? "不限" }} · 关键词
          {{ m.filters.keyword || "不限" }}
        </p>
        <small v-if="m.degraded">当前根据商品数据与商城规则回答</small>
        <div class="recommendations">
          <RouterLink v-for="p in m.products" :to="'/product/' + p.id"
            >{{ p.name }} · ¥ {{ p.price }} →</RouterLink
          >
        </div>
        <details v-if="m.sources?.length">
          <summary>查看规则来源</summary>
          <article v-for="s in m.sources">
            <h4>{{ s.title }}</h4>
            <p>{{ s.content }}</p>
          </article>
        </details>
      </article>
      <p class="error" role="alert">
        {{ error }}
        <button v-if="error" :disabled="busy" @click="load">
          重新加载记录
        </button>
      </p>
      <form id="guide-question" class="filters" @submit.prevent="send">
        <input
          v-model="message"
          required
          maxlength="2000"
          placeholder="输入你的问题"
          aria-label="导购问题"
        /><button class="primary" :disabled="busy">
          {{ busy ? "正在查询…" : "发送" }}
        </button>
      </form>
    </section>
  </div>
</template>
