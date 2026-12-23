<script setup lang="ts">
import { ref, watch, nextTick } from 'vue'
const props = defineProps<{ busy?: boolean; error?: string; success?: string }>()
const notice = ref<HTMLElement>()
watch(
  () => props.error,
  async (value) => {
    if (!value) return
    await nextTick()
    const element = notice.value
    if (!element) return
    const box = element.getBoundingClientRect()
    if (box.top < 0 || box.bottom > window.innerHeight || element.closest('dialog'))
      element.scrollIntoView({ block: 'nearest' })
  },
)
</script>
<template>
  <div v-if="error" class="notice error" role="alert" ref="notice">
    <strong>{{ error.split('（追踪号：')[0] }}</strong>
    <details v-if="error.includes('（追踪号：')">
      <summary>查看追踪号</summary>
      {{ error.split('（追踪号：')[1]?.replace('）', '') }}
    </details>
  </div>
  <p v-else-if="success" class="notice success" role="status">{{ success }}</p>
  <p v-else-if="busy" class="loading" role="status">正在处理，请稍候…</p>
</template>
