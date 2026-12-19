<script setup>
import { computed, ref } from "vue";
import { productImage } from "../catalogImages.js";
import { money } from "../utils.js";
import Icon from "./Icon.vue";
const props = defineProps({ product: Object, category: String });
const cover = computed(() => productImage(props.product));
const failedCover = ref(null);
</script>
<template>
  <component
    :is="product.price == null ? 'div' : 'RouterLink'"
    :to="product.price == null ? undefined : '/product/' + product.id"
    class="product-card"
  >
    <div class="card-photo">
      <img
        v-if="cover && cover !== failedCover"
        :key="cover"
        :src="cover"
        @error="failedCover = $event.target.getAttribute('src')"
        :alt="product.name"
        loading="lazy"
      />
      <span v-else class="placeholder">{{ product.name.slice(0, 2) }}</span>
      <span v-if="product.price != null" class="card-view">查看商品 <Icon name="arrow" :size="16" /></span>
    </div>
    <div class="card-body">
      <span class="card-category">{{ category || "日常好物" }}</span>
      <h3>{{ product.name }}</h3>
      <div class="card-bottom">
        <strong v-if="product.price != null"
          ><small>¥</small>{{ money(product.price) }}</strong
        ><strong v-else class="unavailable-price">暂不可售</strong
        ><span
          >{{ product.price == null ? "暂无在售规格" : "选规格" }}
          <Icon v-if="product.price != null" name="chevron" :size="13"
        /></span>
      </div>
    </div>
  </component>
</template>
