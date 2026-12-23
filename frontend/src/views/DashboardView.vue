<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useAuth, portal } from '@/stores/auth'
import { mailApi, bookingApi, membershipApi, catalogApi } from '@/api/services'
import type { BookingSummary, Membership, RoomType } from '@/api/types'
import { useTask } from '@/composables/useTask'
import { day, discount, money, label } from '@/shared/format'
import { roomImage } from '@/shared/stay'
import Icon from '@/components/Icon.vue'
import TaskNotice from '@/components/TaskNotice.vue'
const user = useAuth().user!
const base = portal(user.role)
const guest = user.role === 'CUSTOMER'
const admin = user.role === 'ADMIN'
const { busy, error, run } = useTask()
const bookings = ref<BookingSummary[]>([])
const unread = ref<number>()
const pending = ref<number>()
const confirmed = ref<number>()
const member = ref<Membership>()
const types = ref<RoomType[]>([])
const tiles = computed(
  () =>
    [
      {
        title: '待付款',
        count: pending.value,
        path: 'bookings?status=PENDING_PAYMENT',
        icon: 'wallet',
      },
      {
        title: '已确认',
        count: confirmed.value,
        path: 'bookings?status=CONFIRMED',
        icon: 'calendar',
      },
      { title: '未读邮件', count: unread.value, path: 'mail', icon: 'mail' },
    ] as const,
)
onMounted(() =>
  run(async () => {
    const tasks = [
      mailApi.unread().then((result) => (unread.value = result.count)),
      bookingApi.list({}, !guest).then((result) => (bookings.value = result.items.slice(0, 4))),
      bookingApi
        .list({ status: 'PENDING_PAYMENT' }, !guest)
        .then((result) => (pending.value = result.total)),
      bookingApi
        .list({ status: 'CONFIRMED' }, !guest)
        .then((result) => (confirmed.value = result.total)),
      guest
        ? membershipApi.me().then((result) => (member.value = result))
        : catalogApi.types(true).then((result) => (types.value = result)),
    ]
    const outcomes = await Promise.allSettled(tasks)
    const failure = outcomes.find((item) => item.status === 'rejected')
    if (failure) throw failure.reason
  }),
)
</script>
<template>
  <section class="welcome-stay" :class="{ desk: !guest }">
    <div class="kicker">{{ guest ? 'MY HOLIDAY' : admin ? 'HOTEL MANAGEMENT' : 'FRONT DESK' }}</div>
    <h1>{{ guest ? '欢迎回来，' + user.displayName : admin ? '酒店运营概览' : '前台工作台' }}</h1>
    <p v-if="guest">
      {{
        member?.active
          ? '会员房价 · ' + discount(member.discountRatio)
          : '计划下一段旅程，或查看已有预订'
      }}
    </p>
    <p v-else>{{ day(0) }}　·　{{ user.displayName }}，欢迎回来</p>
    <RouterLink
      class="button cream"
      :to="base + (guest ? '/explore' : admin ? '/catalog' : '/bookings')"
      >{{ guest ? '探索客房' : admin ? '管理房型与价格' : '查看全部预订' }}　<Icon name="next"
    /></RouterLink>
  </section>
  <div class="hotel-metrics">
    <RouterLink v-for="tile in tiles" :key="tile.path" :to="base + '/' + tile.path"
      ><Icon :name="tile.icon" /><span>{{ tile.title }}</span
      ><strong>{{ tile.count ?? '—' }}</strong></RouterLink
    >
  </div>
  <TaskNotice :busy="busy" :error="error" />
  <div class="desk-grid">
    <section class="panel">
      <div class="row spread">
        <h2>最近预订</h2>
        <RouterLink :to="base + '/bookings'">查看全部 →</RouterLink>
      </div>
      <RouterLink
        v-for="b in bookings"
        :key="b.id"
        :to="base + '/bookings/' + b.id"
        class="dash-line"
      >
        <div class="date-tile">
          <small>{{ Number(b.checkIn.slice(5, 7)) }} 月</small>{{ b.checkIn.slice(-2) }}
        </div>
        <div>
          <strong>{{ guest ? '预订 #' + b.id : b.contactName + ' · #' + b.id }}</strong
          ><small>{{ b.checkIn }} 至 {{ b.checkOut }}</small>
        </div>
        <span class="pill" :data-status="b.status">{{ label(b.status) }}</span
        ><strong>{{ money(b.totalAmount) }}</strong>
      </RouterLink>
      <p v-if="!busy && !bookings.length" class="empty">还没有预订记录。</p>
    </section>
    <div v-if="guest" class="panel guest-account">
      <Icon name="star" />
      <h2>假日会员</h2>
      <p>
        {{ member?.active ? '专属房价 ' + discount(member.discountRatio) : '查看年度会员专属优惠' }}
      </p>
      <RouterLink class="button cream" to="/customer/membership">会员权益 →</RouterLink>
      <details>
        <summary>账户信息</summary>
        <p>{{ user.email }} · #{{ user.id }}</p>
      </details>
    </div>
    <section v-else class="panel">
      <div class="row spread">
        <h2>客房管理</h2>
        <RouterLink :to="base + '/rooms'">全部房间 →</RouterLink>
      </div>
      <RouterLink
        v-for="type in types"
        :key="type.id"
        class="dash-line"
        :to="{ path: base + '/rooms', query: { type: type.id } }"
      >
        <img :src="roomImage(type.name)" alt="" /><strong>{{ type.name }}</strong
        ><small>{{ type.active ? money(type.basePrice) : '已停用' }}</small></RouterLink
      >
    </section>
  </div>
</template>
