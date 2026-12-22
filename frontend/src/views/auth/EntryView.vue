<script setup lang="ts">
import { nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useAuth, portal } from '@/stores/auth'
import PublicHeader from '@/components/PublicHeader.vue'
import RoomCard from '@/components/RoomCard.vue'
import Icon from '@/components/Icon.vue'
import TaskNotice from '@/components/TaskNotice.vue'
import { catalogApi } from '@/api/services'
import { useTask } from '@/composables/useTask'
import type { RoomType } from '@/api/types'
import { day } from '@/shared/format'
import { defaultStay, nextDate, saveStay } from '@/shared/stay'
import coast from '@/assets/coast.avif'
import terrace from '@/assets/terrace.avif'
import garden from '@/assets/garden.avif'
const scenes = [
  { src: coast, alt: '海边的无边泳池与遮阳伞' },
  { src: terrace, alt: '木屋旁的泳池露台' },
  { src: garden, alt: '群山环抱的热带花园' },
]
const slide = ref(0)
const banner = ref<HTMLElement>()
const showBanner = ref(false)
// Avoid competing with the room search response on a cold connection.
const observer = new IntersectionObserver(
  (entries) => {
    if (entries.some((entry) => entry.isIntersecting)) {
      showBanner.value = true
      observer.disconnect()
    }
  },
  { rootMargin: '120px' },
)
onUnmounted(() => observer.disconnect())
const searchForm = ref<HTMLFormElement>()
const stay = ref(defaultStay())
const selection = stay.value.rooms[0]!
const rooms = ref<RoomType[]>([])
const router = useRouter()
const auth = useAuth()
const { run, busy, error } = useTask()
onMounted(async () => {
  await run(async () => {
    rooms.value = (await catalogApi.types()).slice(0, 3)
  })
  await nextTick()
  if (banner.value) observer.observe(banner.value)
})
watch(
  () => stay.value.checkIn,
  (date) => {
    if (date && stay.value.checkOut <= date) stay.value.checkOut = nextDate(date)
  },
)
function explore(type?: RoomType) {
  if (!searchForm.value?.reportValidity()) return
  selection.roomTypeId = type?.id ?? ''
  saveStay(stay.value)
  void router.push('/explore')
}
</script>
<template>
  <main class="home-page">
    <section class="resort" aria-label="度假酒店风光">
      <img class="scene" :src="scenes[slide]!.src" :alt="scenes[slide]!.alt" fetchpriority="high" />
      <PublicHeader />
      <div class="page-width welcome">
        <div>
          <p class="kicker">HOLIDAY RESORT</p>
          <h1>把时光，留给假日。</h1>
          <p>从一间心仪的客房开始，享受属于你的慢时光。</p>
          <RouterLink to="/explore">探索客房 <Icon name="next" /></RouterLink>
        </div>
        <div class="slides">
          <span aria-live="polite">0{{ slide + 1 }} <i></i> 03</span>
          <button
            aria-label="上一张风景"
            @click="slide = (slide + scenes.length - 1) % scenes.length"
          >
            <Icon name="next" />
          </button>
          <button aria-label="下一张风景" @click="slide = (slide + 1) % scenes.length">
            <Icon name="next" />
          </button>
        </div>
      </div>
    </section>
    <div class="page-width">
      <form ref="searchForm" class="stay-search" @submit.prevent="explore()">
        <label
          ><Icon name="calendar" />入住日期<input
            v-model="stay.checkIn"
            type="date"
            :min="day(0)"
            required
        /></label>
        <label
          ><Icon name="calendar" />离店日期<input
            v-model="stay.checkOut"
            type="date"
            :min="nextDate(stay.checkIn)"
            required
        /></label>
        <label
          ><Icon name="bed" />房间数<select v-model="selection.rooms">
            <option v-for="n in 10" :key="n" :value="n">{{ n }} 间</option>
          </select></label
        >
        <label
          ><Icon name="people" />每间人数<select v-model="selection.guestsPerRoom">
            <option v-for="n in 20" :value="n" :key="n">{{ n }} 人</option>
          </select></label
        >
        <button class="primary"><Icon name="search" />查询空房</button>
      </form>
      <section class="featured">
        <div class="row spread">
          <div>
            <p class="kicker">ROOMS &amp; SUITES</p>
            <h2>精选客房</h2>
          </div>
          <RouterLink to="/explore">全部客房 <Icon name="next" /></RouterLink>
        </div>
        <TaskNotice :busy="busy" :error="error" />
        <p class="empty" v-if="!busy && !error && !rooms.length">暂未开放房型，请稍后再来。</p>
        <div class="room-grid">
          <RoomCard
            v-for="room in rooms"
            :key="room.id"
            :room="room"
            @select="explore(room)"
            @detail="router.push({ path: '/explore', query: { room: room.id } })"
          />
        </div>
      </section>
      <section
        v-if="!auth.user || auth.user.role === 'CUSTOMER'"
        class="club-banner"
        ref="banner"
        :class="{ visible: showBanner }"
      >
        <p class="kicker">HOLIDAY CLUB</p>
        <h2>会员礼遇</h2>
        <p>查看会员方案，预订时享受专属房价。</p>
        <RouterLink class="button cream" to="/customer/membership"
          >查看会员权益　<Icon name="next"
        /></RouterLink>
      </section>
      <footer class="row spread">
        <span>Holiday · 假日旅居</span>
        <RouterLink v-if="auth.user && auth.user.role !== 'CUSTOMER'" :to="portal(auth.user.role)"
          >返回工作台 <Icon name="next"
        /></RouterLink>
        <RouterLink v-else to="/customer/bookings">查看我的预订 <Icon name="next" /></RouterLink>
      </footer>
    </div>
  </main>
</template>
<style scoped>
.club-banner {
  margin: 48px 0 32px;
  padding: clamp(30px, 5vw, 76px);
  background: #123d34;
  border-radius: 16px;
  color: white;
}
.club-banner.visible {
  background:
    linear-gradient(90deg, #0c302fee, transparent),
    url('@/assets/garden.avif') center 54% / cover;
}
.club-banner .kicker {
  color: #fff0c9;
}
.club-banner h2 {
  font: 500 34px var(--serif);
}
.club-banner .button {
  margin-top: 14px;
}
footer {
  color: var(--muted);
  font-size: 14px;
}
</style>
