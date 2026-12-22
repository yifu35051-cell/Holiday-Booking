<script setup lang="ts">
import { onMounted, onBeforeUnmount, ref } from 'vue'
import TaskNotice from './TaskNotice.vue'
defineProps<{ title: string; busy?: boolean; error?: string; success?: string }>()
const emit = defineEmits<{ dismiss: [] }>()
const windowRef = ref<HTMLDialogElement>()
onMounted(() => windowRef.value?.showModal())
onBeforeUnmount(() => windowRef.value?.close())
</script>
<template>
  <dialog
    ref="windowRef"
    class="action-dialog"
    :aria-label="title"
    @cancel.prevent="!busy && emit('dismiss')"
  >
    <header class="row spread">
      <h2>{{ title }}</h2>
      <button type="button" aria-label="关闭" :disabled="busy" @click="emit('dismiss')">×</button>
    </header>
    <TaskNotice :busy="busy" :error="error" :success="success" />
    <slot />
  </dialog>
</template>
