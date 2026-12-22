<script setup lang="ts">
import type { Snapshot } from '@/api/types'
import { money, discount } from '@/shared/format'
defineProps<{ snapshot: Snapshot }>()
</script>
<template>
  <details class="panel nightly-prices">
    <summary>逐晚价格明细 · {{ snapshot.checkIn }} 至 {{ snapshot.checkOut }}</summary>
    <p>{{ discount(snapshot.discountRatio) }}</p>
    <section v-for="(room, i) in snapshot.rooms" :key="i">
      <h4>{{ room.roomTypeName }} · 第 {{ i + 1 }} 间 · {{ room.guests }} 人</h4>
      <div v-for="night in room.nights" :key="night.date" class="row spread">
        <span>{{ night.date }}</span
        ><span
          ><del v-if="Number(night.basePrice) !== Number(night.payablePrice)">{{
            money(night.basePrice)
          }}</del
          >　<strong>{{ money(night.payablePrice) }}</strong></span
        >
      </div>
    </section>
  </details>
</template>
