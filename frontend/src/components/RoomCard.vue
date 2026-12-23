<script setup lang="ts">
import type { RoomType, Availability } from '@/api/types'
import { money } from '@/shared/format'
import { roomImage } from '@/shared/stay'
import Icon from './Icon.vue'
import { computed } from 'vue'
const props = withDefaults(
  defineProps<{
    room: RoomType
    availability?: Availability
    requested?: number
    busy?: boolean
    chosen?: boolean
    canBook?: boolean
  }>(),
  { requested: 1 },
)
const short = computed(
  () => !!props.availability && props.availability.availableRooms < props.requested,
)
const ready = computed(() => props.chosen && props.canBook && props.availability && !short.value)
defineEmits<{ select: []; detail: []; book: [] }>()
</script>
<template>
  <article class="room-card">
    <button
      type="button"
      class="room-photo"
      :aria-label="'查看' + room.name + '详情'"
      :disabled="busy"
      @click="$emit('detail')"
    >
      <img :src="roomImage(room.name)" alt="" />
    </button>
    <div class="room-copy">
      <div class="row spread">
        <h3>{{ room.name }}</h3>
        <small><Icon name="people" />{{ room.capacity }} 人</small>
      </div>
      <p>{{ room.description }}</p>
      <div v-if="availability" class="inventory" :class="{ limited: short }">
        <strong>剩余 {{ availability.availableRooms }} 间</strong>
        <span v-if="!availability.availableRooms">该时段已满房</span>
        <span v-else-if="short">需要 {{ requested }} 间，余量不足</span>
        <span v-else
          >{{ availability.nights }} 晚每间合计 {{ money(availability.totalPerRoom) }}</span
        >
      </div>
      <div class="row spread room-action">
        <span
          ><strong>{{ money(room.basePrice) }}</strong> / 晚起</span
        >
        <button v-if="ready" type="button" :disabled="busy" @click="$emit('book')">
          继续预订 <Icon name="next" />
        </button>
        <button v-else type="button" :disabled="busy" @click="$emit('select')">
          {{ short ? '调整入住安排' : chosen ? '返回选房区' : '选择房型' }} <Icon name="next" />
        </button>
      </div>
    </div>
  </article>
</template>

<style scoped>
.room-card .room-copy .inventory {
  background: #e8f3ed;
  padding: 12px 15px;
  margin: 14px 0;
  border-radius: 10px;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 16px;
  color: #14584a;
}
.inventory strong {
  font-size: 20px;
  font-variant-numeric: tabular-nums;
}
.room-card .room-copy .inventory.limited {
  background: #fcf0e6;
  color: #8b3a18;
}
</style>
