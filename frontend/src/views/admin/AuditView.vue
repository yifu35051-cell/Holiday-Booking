<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { managementApi } from '@/api/services'
import type { Audit } from '@/api/types'
import { useTask } from '@/composables/useTask'
import { time } from '@/shared/format'
import TaskNotice from '@/components/TaskNotice.vue'
import PageNav from '@/components/PageNav.vue'
const rows = ref<Audit[]>([]),
  page = ref(0),
  { busy, error, run } = useTask()
const search = ref('')
const actions: Record<string, string> = {
  CREATE_TYPE: '创建房型',
  UPDATE_TYPE: '修改房型',
  SET_RATES: '设置日期价',
  BLOCK_ROOM: '新增封房',
  UNBLOCK_ROOM: '解除封房',
  ROOM_ACTIVE_true: '恢复房间',
  ROOM_ACTIVE_false: '停用房间',
  SANDBOX_PIN_SET: '设置支付密码',
  SANDBOX_CREDIT: '模拟充值',
  SANDBOX_PAYMENT_AUTHORIZED: '沙箱支付授权',
  PAYMENT_CONFIRMED: '确认收款',
  CHANGE_ROLE: '调整权限',
  REVIEW_PAYMENT_EXCEPTION: '复核异常',
}
const visible = computed(() =>
  rows.value.filter((item) =>
    [
      item.action,
      actions[item.action],
      item.resourceType,
      item.resourceId,
      item.actorId,
      item.detail,
    ]
      .join(' ')
      .toLowerCase()
      .includes(search.value.trim().toLowerCase()),
  ),
)
async function load(p = page.value) {
  rows.value = await managementApi.audit(p)
  page.value = p
}
onMounted(() => run(() => load()))
</script>
<template>
  <div class="page-heading">
    <div>
      <div class="eyebrow">AUDIT TRAIL</div>
      <h1>审计记录</h1>
      <p>角色调整、业务维护、人工处理与管理员查信记录。</p>
    </div>
    <button :disabled="busy" @click="run(() => load())">刷新</button>
  </div>
  <TaskNotice :busy="busy" :error="error" />
  <section class="panel">
    <div class="row spread local-search">
      <h3>操作日志</h3>
      <input
        type="search"
        aria-label="检索本页记录"
        placeholder="本页搜索操作、资源或编号"
        v-model="search"
      />
    </div>
    <div class="table-wrap">
      <table>
        <thead>
          <tr>
            <th>时间</th>
            <th>操作者</th>
            <th>操作</th>
            <th>资源</th>
            <th>说明</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in visible" :key="item.id">
            <td>{{ time(item.createdAt) }}</td>
            <td>{{ item.actorId || '系统' }}</td>
            <td>
              <strong>{{ actions[item.action] ?? item.action }}</strong
              ><small v-if="actions[item.action]" class="table-sub">{{ item.action }}</small>
            </td>
            <td>{{ item.resourceType }} #{{ item.resourceId }}</td>
            <td>{{ item.detail || '—' }}</td>
          </tr>
        </tbody>
      </table>
    </div>
    <p v-if="!visible.length" class="empty">本页暂无匹配记录。</p>
    <PageNav :page="page" :count="rows.length" :busy="busy" @change="(p) => run(() => load(p))" />
  </section>
</template>
