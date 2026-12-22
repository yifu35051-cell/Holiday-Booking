<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { catalogApi } from '@/api/services'
import type { RoomType } from '@/api/types'
import { useTask } from '@/composables/useTask'
import { roomImage, nextDate } from '@/shared/stay'
import { day, money } from '@/shared/format'
import ActionDialog from '@/components/ActionDialog.vue'
import TaskNotice from '@/components/TaskNotice.vue'
const types = ref<RoomType[]>([]),
  editing = ref(''),
  showForm = ref(false),
  rateId = ref('')
const form = reactive({
    name: '',
    description: '',
    capacity: 2,
    basePrice: '100.00',
    active: true,
  }),
  rates = reactive({ start: day(1), end: day(2), price: '100.00' })
const { busy, error, success, run } = useTask()
async function load() {
  types.value = await catalogApi.types(true)
}
onMounted(() => run(load))
function edit(type?: RoomType) {
  editing.value = type?.id ?? ''
  form.name = type?.name ?? ''
  form.description = type?.description ?? ''
  form.capacity = type?.capacity ?? 2
  form.basePrice = type?.basePrice ?? '100.00'
  form.active = type?.active ?? true
  error.value = ''
  showForm.value = true
}
function save() {
  void run(async () => {
    await catalogApi.saveType(form, editing.value || undefined)
    showForm.value = false
    await load()
  }, '房型已保存。')
}

function saveRates() {
  void run(async () => {
    await catalogApi.rates(rateId.value, rates)
    rateId.value = ''
  }, '日期价格已保存；可在客房查询中核对报价。')
}

function editRates(type: RoomType) {
  error.value = ''
  rateId.value = type.id
  Object.assign(rates, { start: day(1), end: day(2), price: type.basePrice })
}
</script>
<template>
  <div class="page-heading">
    <div>
      <div class="eyebrow">CATALOG & RATES</div>
      <h1>房型与价格</h1>
      <p>维护可售房型、入住人数和基础房价，指定日期可单独调价。</p>
    </div>
    <button class="primary" :disabled="busy" @click="edit()">＋ 创建房型</button>
  </div>
  <TaskNotice v-if="!showForm && !rateId" :busy="busy" :error="error" :success="success" />
  <ActionDialog
    v-if="showForm"
    :title="editing ? '编辑房型 #' + editing : '创建房型'"
    :busy="busy"
    :error="error"
    @dismiss="showForm = false"
  >
    <form @submit.prevent="save">
      <fieldset :disabled="busy">
        <label>名称<input v-model="form.name" required maxlength="100" /></label
        ><label>说明<textarea v-model="form.description" maxlength="2000" /></label>
        <div class="grid">
          <label
            >入住人数上限<input
              v-model.number="form.capacity"
              type="number"
              min="1"
              max="20"
              required /></label
          ><label
            >基础房价（元/晚）<input
              v-model="form.basePrice"
              type="number"
              min="0.01"
              step="0.01"
              required
          /></label>
        </div>
        <label v-if="editing" class="check"
          ><input v-model="form.active" type="checkbox" />启用房型</label
        >
        <div class="row">
          <button class="primary">保存</button
          ><button type="button" @click="showForm = false">取消</button>
        </div>
      </fieldset>
    </form></ActionDialog
  >
  <section class="panel">
    <div class="row spread">
      <h3>客房目录 · {{ types.length }} 种房型</h3>
      <RouterLink to="/admin/rooms">管理实体客房 →</RouterLink>
    </div>
    <div class="table-wrap">
      <table>
        <thead>
          <tr>
            <th>名称</th>
            <th>容量</th>
            <th>基础价</th>
            <th>状态</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="type in types" :key="type.id">
            <td>
              <div class="row">
                <img class="catalog-thumb" :src="roomImage(type.name)" alt="" />
                <div>
                  <strong>{{ type.name }}</strong
                  ><small class="table-sub">房型 #{{ type.id }}</small>
                </div>
              </div>
            </td>
            <td>{{ type.capacity }} 人</td>
            <td>
              <strong>{{ money(type.basePrice) }}</strong> / 晚
            </td>
            <td>
              <span class="pill" :data-status="type.active ? 'ACTIVE' : 'CLOSED'">{{
                type.active ? '启用' : '停用'
              }}</span>
            </td>
            <td>
              <div class="row">
                <button :disabled="busy" @click="edit(type)">编辑</button
                ><button :disabled="busy" @click="editRates(type)">设置日期价</button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
    <p v-if="!types.length" class="empty">暂无房型，请先创建房型，再到客房页面添加实体房间。</p>
  </section>
  <ActionDialog v-if="rateId" title="设置日期价" :error="error" :busy="busy" @dismiss="rateId = ''"
    ><form @submit.prevent="saveRates">
      <h3>{{ types.find((t) => t.id === rateId)?.name }} · 日期价</h3>
      <fieldset :disabled="busy">
        <div class="grid">
          <label>开始日期<input v-model="rates.start" type="date" required /></label
          ><label
            >结束日期（不含）<input
              v-model="rates.end"
              type="date"
              :min="nextDate(rates.start)"
              required /></label
          ><label
            >每晚价格<input v-model="rates.price" type="number" step="0.01" min="0.01" required
          /></label>
        </div>
        <div class="row">
          <button class="primary">保存日期价</button
          ><button type="button" @click="rateId = ''">取消</button>
        </div>
      </fieldset>
    </form></ActionDialog
  >
</template>
