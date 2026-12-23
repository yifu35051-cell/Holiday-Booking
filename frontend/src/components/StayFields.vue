<script setup lang="ts">
import type { RoomType, StayInput } from '@/api/types'
import { day } from '@/shared/format'
import { nextDate } from '@/shared/stay'
const model = defineModel<StayInput>({ required: true })
const props = defineProps<{ types: RoomType[] }>()
function capacity(id: string) {
  return props.types.find((type) => type.id === id)?.capacity ?? 20
}
</script>
<template>
  <div class="grid stay-dates">
    <label>入住日期<input v-model="model.checkIn" type="date" :min="day(0)" required /></label
    ><label
      >离店日期<input v-model="model.checkOut" type="date" :min="nextDate(model.checkIn)" required
    /></label>
    <p
      v-if="model.checkOut && model.checkIn && model.checkOut <= model.checkIn"
      class="capacity-warning"
      role="alert"
    >
      离店日期需晚于入住日期，请至少选择一晚。
    </p>
  </div>
  <div v-for="(selection, index) in model.rooms" :key="index" class="selection-row">
    <label
      >房型<select v-model="selection.roomTypeId" required>
        <option value="" disabled>请选择房型</option>
        <option v-for="type in types" :key="type.id" :value="type.id">
          {{ type.name }}（最多{{ type.capacity }}人）
        </option>
      </select></label
    ><label
      >房间数<input
        v-model.number="selection.rooms"
        type="number"
        min="1"
        max="10"
        required /></label
    ><label
      >每间人数<input
        v-model.number="selection.guestsPerRoom"
        type="number"
        min="1"
        :max="capacity(selection.roomTypeId)"
        :aria-invalid="selection.guestsPerRoom > capacity(selection.roomTypeId)"
        required /></label
    ><button
      type="button"
      :disabled="model.rooms.length === 1"
      @click="model.rooms.splice(index, 1)"
    >
      移除
    </button>
    <p
      v-if="selection.guestsPerRoom > capacity(selection.roomTypeId)"
      role="alert"
      class="capacity-warning"
    >
      此房型每间最多入住
      {{ capacity(selection.roomTypeId) }} 人。请减少每间人数，或选择容量更大的房型。
    </p>
  </div>
  <button
    type="button"
    :disabled="model.rooms.length >= 10"
    @click="model.rooms.push({ roomTypeId: '', rooms: 1, guestsPerRoom: 1 })"
  >
    ＋ 添加其他房型
  </button>
</template>
