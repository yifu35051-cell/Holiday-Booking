<script setup lang="ts">
import { useRoute } from 'vue-router'
import { roomImage, nextDate } from '@/shared/stay'
import { computed, onMounted, reactive, ref } from 'vue'
import { catalogApi } from '@/api/services'
import type { RoomType, Room, Block } from '@/api/types'
import { useTask } from '@/composables/useTask'
import { day } from '@/shared/format'
import ActionDialog from '@/components/ActionDialog.vue'
import TaskNotice from '@/components/TaskNotice.vue'
const route = useRoute()
const target = ref<Room | null>(null)
const types = ref<RoomType[]>([]),
  typeId = ref(''),
  rooms = ref<Room[]>([]),
  room = ref<Room | null>(null),
  blocks = ref<Block[]>([]),
  number = ref('')
const current = computed(() => types.value.find((type) => type.id === typeId.value))
const form = reactive({ start: day(1), end: day(2), reason: '' }),
  { busy, error, success, run } = useTask()
async function loadRooms() {
  rooms.value = typeId.value ? await catalogApi.rooms(typeId.value) : []
}
onMounted(() =>
  run(async () => {
    types.value = await catalogApi.types(true)
    typeId.value =
      types.value.find((t) => t.id === route.query.type)?.id ?? types.value[0]?.id ?? ''
    await loadRooms()
  }),
)
function showBlocks(selected: Room) {
  void run(async () => {
    await loadRooms()
    blocks.value = await catalogApi.blocks(selected.id)
    room.value = rooms.value.find((item) => item.id === selected.id) ?? null
    Object.assign(form, { start: day(1), end: day(2), reason: '' })
  })
}

function selectType() {
  void run(async () => {
    room.value = null
    rooms.value = []
    await loadRooms()
  })
}

function createRoom() {
  void run(async () => {
    await catalogApi.room(typeId.value, number.value)
    number.value = ''
    await loadRooms()
  }, '房间已创建。')
}

function closeRoomDialog() {
  target.value = null
  error.value = ''
}

function toggleRoom(item: Room) {
  void run(async () => {
    await catalogApi.active(item.id, !item.active)
    target.value = null
    await loadRooms()
  })
}

function createBlock() {
  void run(async () => {
    if (!room.value?.active || room.value.reservedFrom) return
    try {
      await catalogApi.block(room.value.id, form)
    } catch (failure) {
      await loadRooms()
      room.value = rooms.value.find((item) => item.id === room.value?.id) ?? null
      throw failure
    }
    blocks.value = await catalogApi.blocks(room.value!.id)
  }, '封房已创建。')
}

function releaseBlock(block: Block) {
  void run(async () => {
    await catalogApi.unblock(block.id)
    blocks.value = await catalogApi.blocks(room.value!.id)
  })
}
</script>
<template>
  <div class="page-heading">
    <div>
      <div class="eyebrow">ROOM OPERATIONS</div>
      <h1>客房与封房</h1>
      <p>维护实体房间与日期占用；停用不会删除预订记录。</p>
    </div>
  </div>
  <TaskNotice v-if="!room && !target" :busy="busy" :error="error" :success="success" />
  <section class="panel inventory-panel">
    <div class="room-tools">
      <img v-if="current" :src="roomImage(current.name)" alt="" />
      <div class="toolbar">
        <label
          >房型<select v-model="typeId" :disabled="busy" @change="selectType">
            <option v-for="type in types" :key="type.id" :value="type.id">
              {{ type.name }}{{ !type.active ? '（已停用）' : '' }}
            </option>
          </select></label
        >
      </div>
      <form class="toolbar" @submit.prevent="createRoom">
        <label
          >新房号<input v-model="number" required maxlength="30" placeholder="例如 A-101" /></label
        ><button class="primary" :disabled="busy || !typeId">添加房间</button>
      </form>
    </div>
    <div class="row spread">
      <h2>{{ current?.name }}</h2>
      <small>共 {{ rooms.length }} 间 · 启用 {{ rooms.filter((r) => r.active).length }} 间</small>
    </div>
    <div class="table-wrap">
      <table>
        <thead>
          <tr>
            <th>房号</th>
            <th>状态</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in rooms" :key="item.id">
            <td>
              <strong class="door">{{ item.number }}</strong>
            </td>
            <td>
              <span class="pill" :data-status="item.active ? 'ACTIVE' : 'CLOSED'">{{
                item.reservedFrom ? '已有预订' : item.active ? '启用' : '停用'
              }}</span>
              <small v-if="item.reservedFrom" class="reservation-note"
                >最近占用 {{ item.reservedFrom }} · 禁止封房</small
              >
            </td>
            <td>
              <div class="row">
                <button
                  :disabled="busy"
                  @click="
                    () => {
                      error = ''
                      target = item
                    }
                  "
                >
                  {{ item.active ? '停用' : '恢复' }}</button
                ><button :disabled="busy" @click="showBlocks(item)">维护封房</button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
    <p v-if="!busy && !rooms.length" class="empty">该房型暂无实体房间。</p>
  </section>
  <ActionDialog
    v-if="target"
    :title="(target.active ? '停用' : '恢复') + '房间 ' + target.number"
    :busy="busy"
    :error="error"
    @dismiss="closeRoomDialog"
  >
    <p>
      {{
        target.active
          ? '停用后此房间将停止接收预订。已有未来占用的房间会受到保护。'
          : '恢复后可在未占用日期分配此房间。'
      }}
    </p>
    <div class="row">
      <button
        :class="target.active ? 'danger' : 'primary'"
        :disabled="busy"
        @click="toggleRoom(target)"
      >
        确认{{ target.active ? '停用' : '恢复' }}</button
      ><button :disabled="busy" @click="closeRoomDialog">返回</button>
    </div>
  </ActionDialog>
  <ActionDialog
    v-if="room"
    :title="current?.name + ' · ' + room.number"
    :busy="busy"
    :error="error"
    :success="success"
    @dismiss="room = null"
  >
    <h3 id="room-blocks">{{ room.number }} · 封房安排</h3>
    <p v-if="room.reservedFrom" class="notice error" role="alert">
      {{ room.number }} 房在
      {{
        room.reservedFrom
      }}
      有预订或待付款占用。只要存在当日或未来预订，就不能新增封房，即使维护日期不重叠。请选择其他房间。
    </p>
    <p v-else-if="!room.active" class="notice" role="status">客房已停用，不能新增封房。</p>
    <form v-else @submit.prevent="createBlock">
      <fieldset :disabled="busy">
        <div class="grid">
          <label>开始日期<input v-model="form.start" type="date" :min="day(0)" required /></label
          ><label
            >结束日期（不含）<input
              v-model="form.end"
              type="date"
              :min="nextDate(form.start)"
              required
          /></label>
        </div>
        <label>封房原因<input v-model="form.reason" required maxlength="500" /></label
        ><button :disabled="!form.reason.trim()">新增封房</button>
      </fieldset>
    </form>
    <hr class="divider" />
    <div v-for="block in blocks" :key="block.id" class="row spread">
      <p>
        {{ block.start_date }} → {{ block.end_date }} · {{ block.reason }} ·
        {{ block.released ? '已释放' : '生效中' }}
      </p>
      <button v-if="!block.released" :disabled="busy" @click="releaseBlock(block)">解除封房</button>
    </div>
    <p v-if="!blocks.length" class="empty">暂无封房记录。</p>
  </ActionDialog>
</template>

<style scoped>
.reservation-note {
  display: block;
  color: #87420d;
  margin-top: 5px;
}
</style>
