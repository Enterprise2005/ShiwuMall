<script setup>
defineProps({ name: String, size: { type: Number, default: 20 } })
const paths = {
 sparkle:'M10 4Q11 12 19 13Q11 14 10 22Q9 14 1 13Q9 12 10 4ZM19 2v6M16 5h6',
 search: 'm21 21-4.4-4.4M19 10.8a8.2 8.2 0 1 1-16.4 0 8.2 8.2 0 0 1 16.4 0Z',
 bag: 'M5 7h14l1 14H4L5 7Zm3 0V5a4 4 0 0 1 8 0v2',
 user: 'M20 21v-2a8 8 0 0 0-16 0v2M16 6a4 4 0 1 1-8 0 4 4 0 0 1 8 0Z',
 heart: 'M20.8 4.6a5.5 5.5 0 0 0-7.8 0l-1 1-1-1a5.5 5.5 0 0 0-7.8 7.8L12 21l8.8-8.6a5.5 5.5 0 0 0 0-7.8Z',
 arrow: 'M4 12h16m-6-6 6 6-6 6',
 chevron: 'm9 5 7 7-7 7',
 grid: 'M3 3h7v7H3V3Zm11 0h7v7h-7V3ZM3 14h7v7H3v-7Zm11 0h7v7h-7v-7Z',
 home: 'm3 10 9-7 9 7v11h-6v-7H9v7H3V10Z',
 book: 'M12 5C8 2 3 3 3 3v16s5-1 9 2m0-16c4-3 9-2 9-2v16s-5-1-9 2V5Z',
 headphones: 'M4 14v-3a8 8 0 0 1 16 0v3M4 12H2v8h5v-8H4Zm16 0h2v8h-5v-8h3Z',
 chat: 'M21 11a9 9 0 0 1-9 9H4l-3 2 2-6a9 9 0 1 1 18-5ZM7 10h10M7 14h7',
 truck: 'M1 4h13v13H1V4Zm13 5h5l4 5v3h-9M8 18a3 3 0 1 1-6 0 3 3 0 0 1 6 0Zm13 0a3 3 0 1 1-6 0 3 3 0 0 1 6 0Z',
 check: 'm5 12 4 4L19 6',
 order: 'M6 3h12v18H6V3ZM9 8h6M9 12h6M9 16h4',
 close: 'm6 6 12 12M18 6 6 18'
}
</script>
<template><svg :width="size" :height="size" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.65" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false"><path :d="paths[name] || paths.grid" /></svg></template>
