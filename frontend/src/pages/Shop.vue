<script setup>
import { computed, onMounted, ref } from "vue";
import { useRoute, useRouter } from "vue-router";
import { request } from "../api.js";
import HomeCarousel from "../components/HomeCarousel.vue";
import Icon from "../components/Icon.vue";
import ProductCard from "../components/ProductCard.vue";
const route = useRoute(),
  router = useRouter();
const products = ref([]),
  categories = ref([]),
  error = ref(""),
  loading = ref(true),
  removing = ref(false);
const q = ref(String(route.query.q || "")),
  category = ref(String(route.query.categoryId || ""));
const page = ref(1),
  hasNext = ref(false),
  sort = ref("default");
const favorites = computed(() => route.path === "/favorites");
const discovery = computed(
  () => route.path === "/" && !route.query.q && !route.query.categoryId,
);
const question = ref("");
function consult(text) {
  router.push({ path: "/guide", state: { guideDraft: text.trim() } });
}
function categoryName(id) {
  return categories.value.find((c) => c.id === id)?.name || "日常好物";
}
let loadVersion = 0,
  loadedSort = sort.value,
  loadedPage = 1;
async function load() {
  if (removing.value) return;
  const version = ++loadVersion,
    requestedSort = sort.value,
    requestedPage = page.value;
  loading.value = true;
  error.value = "";
  try {
    const params = new URLSearchParams({
      q: q.value,
      categoryId: category.value,
      page: String(page.value),
      sort: requestedSort,
      includeHasNext: "true",
    });
    const data = await request(
      favorites.value ? "/favorites" : "/products?" + params,
    );
    if (version === loadVersion) {
      products.value = data.items || data;
      hasNext.value = data.hasNext ?? products.value.length === 24;
      loadedSort = requestedSort;
      loadedPage = requestedPage;
    }
  } catch (e) {
    if (version === loadVersion) {
      page.value = loadedPage;
      sort.value = loadedSort;
      error.value = e.message;
    }
  } finally {
    if (version === loadVersion) loading.value = false;
  }
}
async function removeFavorite(id) {
  if (!favorites.value || loading.value || removing.value) return;
  removing.value = true;
  error.value = "";
  try {
    await request("/favorites/" + id, { method: "DELETE" });
    products.value = products.value.filter((p) => p.id !== id);
  } catch (e) {
    error.value = e.message;
  } finally {
    removing.value = false;
  }
}
function searchCatalog() {
  const query = {};
  if (q.value.trim()) query.q = q.value.trim();
  if (category.value) query.categoryId = category.value;
  router.push({ path: "/catalog", query });
}
function filter(id) {
  category.value = String(id);
  searchCatalog();
}
onMounted(async () => {
  await Promise.all([
    load(),
    request("/categories")
      .then((data) => (categories.value = data))
      .catch(() => {}),
  ]);
});
</script>
<template>
  <div v-if="discovery" class="front">
    <HomeCarousel />
    <section class="site-width concierge">
      <h2><Icon name="sparkle" :size="23" />智能导购</h2>
      <form @submit.prevent="consult(question)">
        <input
          v-model="question"
          maxlength="2000"
          placeholder="试试输入「200 元内的阅读灯」"
          aria-label="输入选购需求"
        />
        <button aria-label="带着问题进入导购">
          问一问 <Icon name="arrow" :size="17" />
        </button>
      </form>
      <div>
        <button
          v-for="hint in ['通勤背什么包？', '百元内的杯子']"
          :key="hint"
          @click="consult(hint)"
        >
          {{ hint }}
        </button>
      </div>
    </section>
  </div>
  <section id="catalog" class="catalog-section">
    <div class="collection">
      <h2>
        {{
          favorites
            ? "我的收藏"
            : route.query.q
              ? "“" + route.query.q + "”的搜索结果"
              : category
                ? categoryName(Number(category))
                : discovery
                  ? "日常选物"
                  : "全部商品"
        }}
      </h2>
      <RouterLink v-if="favorites" class="text-link" to="/"
        >继续逛逛 <Icon name="arrow" :size="16"
      /></RouterLink>
      <template v-else>
        <div class="choices" aria-label="按分类筛选">
          <button :aria-pressed="!category" @click="filter('')">全部</button>
          <button
            v-for="c in categories"
            :key="c.id"
            :aria-pressed="category === String(c.id)"
            @click="filter(c.id)"
          >
            {{ c.name }}
          </button>
        </div>
        <select
          aria-label="商品排序"
          v-model="sort"
          @change="
            page = 1;
            load();
          "
        >
          <option value="default">最新上架</option>
          <option value="price_asc">价格从低到高</option>
          <option value="price_desc">价格从高到低</option>
        </select>
      </template>
    </div>
    <div v-if="error" class="error" role="alert">
      {{ error }} <button @click="load">重新加载</button>
    </div>
    <div v-if="loading" class="loading-grid" aria-label="正在加载商品">
      <div v-for="n in 4" :key="n" class="skeleton-card"></div>
    </div>
    <div v-else class="products">
      <template v-for="p in products" :key="p.id"
        ><article v-if="favorites">
          <ProductCard
            :product="
              p.enabled === false || p.enabled === 0 ? { ...p, price: null } : p
            "
            :category="categoryName(p.category_id)"
          />
          <p v-if="p.enabled === false || p.enabled === 0">
            商品已下架，暂不可售
          </p>
          <button
            type="button"
            :disabled="loading || removing"
            :aria-label="'取消收藏' + p.name"
            @click="removeFavorite(p.id)"
          >
            取消收藏
          </button>
        </article>
        <ProductCard
          v-else
          :product="p"
          :category="categoryName(p.category_id)"
      /></template>
    </div>
    <div v-if="!loading && !error && !products.length" class="empty">
      <Icon :name="favorites ? 'heart' : 'search'" :size="35" />
      <h3>{{ favorites ? "还没有收藏的商品" : "没有找到符合条件的商品" }}</h3>
      <p>
        {{
          favorites
            ? "逛逛商城，把喜欢的商品收藏起来。"
            : "换个关键词，或者试试其他分类。"
        }}
      </p>
      <RouterLink class="primary" to="/">浏览全部商品</RouterLink>
    </div>
    <div v-if="!favorites && (products.length || page > 1)" class="pagination">
      <button
        :disabled="page === 1 || loading"
        @click="
          page--;
          load();
        "
      >
        上一页</button
      ><span class="current-page">{{ page }}</span
      ><button
          :disabled="!hasNext || loading"
        @click="
          page++;
          load();
        "
      >
        下一页
      </button>
    </div>
  </section>
</template>
