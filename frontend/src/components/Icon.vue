<script setup lang="ts">
const paths = {
  calendar:
    'M5 5h14q2 0 2 2v12q0 2-2 2H5q-2 0-2-2V7q0-2 2-2ZM7 3v4m10-4v4M3 10h18M7 14h2m4 0h2m-8 3h2',
  people:
    'M15 21v-2a6 5 0 0 0-12 0v2M9 11a4 4 0 1 0 0-8 4 4 0 1 0 0 8Zm7-7a4 4 0 0 1 0 7m1 4q4 1 4 5',
  user: 'M12 12a4.5 4.5 0 1 0 0-9 4.5 4.5 0 1 0 0 9ZM4 21a8 6 0 0 1 16 0',
  search: 'M10 18a8 8 0 1 0 0-16 8 8 0 1 0 0 16Zm6-2 6 6',
  bed: 'M2 20v-8h20v8M2 17h20M4 12V5h16v7M6 12V9h5v3m2 0V9h5v3',
  down: 'm6 9 6 6 6-6',
  next: 'M3 12h18m-7-7 7 7-7 7',
  home: 'M3 10 12 3l9 7v11H3ZM9 21v-7h6v7',
  mail: 'M2 5h20v14H2ZM2 6l10 8L22 6',
  wallet: 'M20 8V4L4 6a2 2 0 0 0-1 2v12h18V8H3m18 4h-6v4h6',
  star: 'm12 2 3 7 7 1-5 5 1 7-6-4-6 4 1-7-5-5 7-1Z',
  list: 'M5 3h14v18H5ZM9 8h6m-6 4h6m-6 4h4',
  check: 'm4 12 5 5L20 6',
}
defineProps<{ name: keyof typeof paths }>()
</script>
<template>
  <svg
    class="icon"
    width="20"
    height="20"
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    stroke-width="1.65"
    stroke-linecap="round"
    stroke-linejoin="round"
    aria-hidden="true"
  >
    <path :d="paths[name]" />
  </svg>
</template>
