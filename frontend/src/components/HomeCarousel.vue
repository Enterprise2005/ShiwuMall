<script setup>
import { computed, onUnmounted, ref, watchEffect } from "vue";
import Icon from "./Icon.vue";

const slides = [
  {
    image: "hero",
    alt: "阳光下的阅读角，黄色台灯、书本和陶瓷杯",
    lines: ["为阅读，", "留一盏灯"],
    query: "灯",
    action: "选购台灯",
  },
  {
    image: "sound",
    alt: "木柜上的黑色便携蓝牙音箱",
    lines: ["让音乐", "住进客厅"],
    query: "音箱",
    action: "选购音箱",
  },
  {
    image: "coffee",
    alt: "晨光下的陶瓷咖啡杯和早餐",
    lines: ["慢一点，", "喝杯咖啡"],
    query: "杯",
    action: "选购杯子",
  },
];
const index = ref(0);
const current = computed(() => slides[index.value]);
const motion = window.matchMedia("(prefers-reduced-motion: reduce)");
const paused = ref(motion.matches);
const hovering = ref(false);
const hidden = ref(document.hidden);
const playing = computed(
  () => !paused.value && !hovering.value && !hidden.value,
);
function syncVisibility() {
  hidden.value = document.hidden;
}
function syncMotion() {
  if (motion.matches) paused.value = true;
}
document.addEventListener("visibilitychange", syncVisibility);
motion.addEventListener("change", syncMotion);
onUnmounted(() => {
  document.removeEventListener("visibilitychange", syncVisibility);
  motion.removeEventListener("change", syncMotion);
});

function show(next) {
  index.value = (next + slides.length) % slides.length;
}
watchEffect((cleanup) => {
  if (!playing.value) return;
  const next = index.value + 1;
  const timer = window.setTimeout(() => show(next), 6000);
  cleanup(() => window.clearTimeout(timer));
});

let start;
function touchStart(event) {
  start = event.touches.length === 1 ? event.touches[0] : null;
}
function touchEnd(event) {
  if (!start) return;
  const end = event.changedTouches[0];
  const dx = end.clientX - start.clientX;
  if (
    Math.abs(dx) > 42 &&
    Math.abs(dx) > Math.abs(end.clientY - start.clientY)
  ) {
    show(index.value + (dx < 0 ? 1 : -1));
  }
  start = null;
}
</script>

<template>
  <section
    class="scene"
    aria-roledescription="轮播图"
    aria-label="生活提案"
    @pointerenter="hovering = $event.pointerType === 'mouse'"
    @pointerleave="hovering = false"
    @keydown.left.prevent="show(index - 1)"
    @keydown.right.prevent="show(index + 1)"
    @touchstart.passive="touchStart"
    @touchend.passive="touchEnd"
  >
    <img
      v-for="(slide, i) in slides"
      :key="slide.image"
      :src="'/collection/' + slide.image + '.webp'"
      :alt="slide.alt"
      :aria-hidden="i !== index"
      :class="{ visible: i === index, stillLife: i > 0 }"
      :fetchpriority="i === 0 ? 'high' : 'low'"
    />
    <div class="site-width">
      <div
        class="scene-copy"
        :aria-live="playing ? 'off' : 'polite'"
        aria-atomic="true"
      >
        <div class="issue">生活提案 <i></i> VOL. 0{{ index + 1 }}</div>
        <h1>{{ current.lines[0] }}<br />{{ current.lines[1] }}</h1>
        <RouterLink
          :to="{ path: '/catalog', query: { q: current.query } }"
          @focus="paused = true"
        >
          {{ current.action }} <Icon name="arrow" :size="19" />
        </RouterLink>
      </div>
      <div class="carousel-controls">
        <button aria-label="上一张" @click="show(index - 1)">
          <Icon name="chevron" :size="17" />
        </button>
        <button
          v-for="(slide, i) in slides"
          :key="slide.image"
          class="marker"
          :aria-label="'第' + (i + 1) + '张，' + slide.action"
          :aria-current="i === index ? 'true' : undefined"
          @click="show(i)"
        ></button>
        <button aria-label="下一张" @click="show(index + 1)">
          <Icon name="chevron" :size="17" />
        </button>
        <button
          :aria-label="paused ? '播放轮播' : '暂停轮播'"
          @click="paused = !paused"
        >
          <svg
            viewBox="0 0 16 16"
            width="14"
            height="14"
            fill="currentColor"
            aria-hidden="true"
          >
            <path
              :d="paused ? 'M4 2L14 8 4 14Z' : 'M4 2h2v12H4zM10 2h2v12h-2z'"
            />
          </svg>
        </button>
      </div>
    </div>
  </section>
</template>

<style scoped>
.scene {
  touch-action: pan-y pinch-zoom;
}
.scene img {
  opacity: 0;
  transition: opacity 0.65s ease;
}
.scene img.visible {
  opacity: 1;
}
.site-width {
  position: relative;
}
.carousel-controls {
  position: absolute;
  bottom: 24px;
  right: 24px;
  display: flex;
  align-items: center;
  background: #fffaf0df;
  backdrop-filter: blur(12px);
  border-radius: 30px;
  padding: 0 4px;
}
.carousel-controls button {
  display: grid;
  place-items: center;
  background: none;
  border: 0;
  padding: 0;
  width: 38px;
  height: 40px;
  border-radius: 50%;
}
.carousel-controls button:first-child svg {
  transform: rotate(180deg);
}
.carousel-controls button:last-child {
  border-left: 1px solid #34291f35;
  height: 22px;
  border-radius: 0;
}
.carousel-controls button:hover {
  color: #805122;
}
button.marker {
  width: 26px;
}
.marker:after {
  content: "";
  width: 6px;
  height: 6px;
  border-radius: 5px;
  background: currentColor;
  opacity: 0.35;
  transition: width 0.3s;
}
.marker[aria-current]:after {
  width: 20px;
  opacity: 1;
}
@media (max-width: 700px) {
  .scene img.stillLife {
    object-position: 60% 50%;
  }
  .scene-copy {
    padding-bottom: 58px;
  }
  .carousel-controls {
    bottom: 10px;
    right: 14px;
  }
  .carousel-controls button {
    width: 34px;
    height: 34px;
  }
}
</style>
