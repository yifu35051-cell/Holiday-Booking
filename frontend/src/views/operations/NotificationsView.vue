<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { managementApi } from '@/api/services'
import type { Notification } from '@/api/types'
import { useTask } from '@/composables/useTask'
import { time, label } from '@/shared/format'
import ActionDialog from '@/components/ActionDialog.vue'
import TaskNotice from '@/components/TaskNotice.vue'
import PageNav from '@/components/PageNav.vue'
const rows = ref<Notification[]>([]),
  page = ref(0),
  selected = ref<Notification | null>(null),
  acknowledge = ref(false)
const { busy, error, success, run } = useTask()
const mode = ref('all')
const booking = ref('')
const shown = computed(() =>
  rows.value.filter(
    (task) =>
      (!booking.value || String(task.bookingId) === booking.value.replace(/^#/, '')) &&
      (mode.value === 'all' ||
        (mode.value === 'attention'
          ? ['FAILED', 'UNKNOWN'].includes(task.state)
          : ['READY', 'RETRY', 'SENDING'].includes(task.state))),
  ),
)
async function load(p = page.value) {
  rows.value = await managementApi.notifications(p)
  page.value = p
}
onMounted(() => run(() => load()))

function retryTask() {
  void run(async () => {
    await managementApi.retryNotification(selected.value!.id, acknowledge.value)
    selected.value = null
    await load()
  }, '已重新加入投递队列。')
}

function selectTask(item: Notification) {
  selected.value = item
  acknowledge.value = false
}
</script>
<template>
  <div class="page-heading">
    <div>
      <div class="eyebrow">BUSINESS NOTIFICATIONS</div>
      <h1>通知任务</h1>
      <p>预订确认与入住提醒；此处不展示个人邮件正文。</p>
    </div>
    <button :disabled="busy" @click="run(() => load())">刷新</button>
  </div>
  <TaskNotice v-if="!selected" :busy="busy" :error="error" :success="success" />
  <section class="panel">
    <div class="row spread local-search">
      <div class="tabs">
        <button
          v-for="filter in [
            { id: 'all', name: '全部任务' },
            { id: 'queued', name: '等待投递' },
            { id: 'attention', name: '待核对' },
          ]"
          :key="filter.id"
          :class="{ selected: mode === filter.id }"
          @click="mode = filter.id"
        >
          {{ filter.name }}
        </button>
      </div>
      <input
        type="search"
        aria-label="本页预订编号"
        placeholder="按预订编号筛选本页"
        v-model.trim="booking"
      />
    </div>
    <div class="table-wrap">
      <table>
        <thead>
          <tr>
            <th>任务 / 预订</th>
            <th>类型</th>
            <th>收件人</th>
            <th>状态 / 尝试</th>
            <th>计划时间</th>
            <th>处理</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in shown" :key="item.id">
            <td>#{{ item.id }} / #{{ item.bookingId }}</td>
            <td>{{ label(item.type) }}</td>
            <td>{{ item.recipient }}</td>
            <td>
              <span class="pill" :data-status="item.state">{{ label(item.state) }}</span> /
              {{ item.attempts }}
            </td>
            <td>{{ time(item.dueAt) }}</td>
            <td>
              <button
                v-if="['FAILED', 'UNKNOWN'].includes(item.state)"
                :disabled="busy"
                @click="selectTask(item)"
              >
                核对并重试
              </button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
    <p v-if="!shown.length" class="empty">本页暂无匹配的通知任务。</p>
    <PageNav :page="page" :count="rows.length" :busy="busy" @change="(p) => run(() => load(p))" />
  </section>
  <ActionDialog
    v-if="selected"
    title="核对投递情况"
    :busy="busy"
    :error="error"
    @dismiss="selected = null"
  >
    <h3>任务 #{{ selected.id }}</h3>
    <p>{{ selected.lastError }}</p>
    <label v-if="selected.state === 'UNKNOWN'" class="check"
      ><input v-model="acknowledge" type="checkbox" />已核对并接受可能重复投递的风险</label
    >
    <div class="row">
      <button :disabled="busy || (selected.state === 'UNKNOWN' && !acknowledge)" @click="retryTask">
        确认重试</button
      ><button @click="selected = null">关闭</button>
    </div>
  </ActionDialog>
</template>
