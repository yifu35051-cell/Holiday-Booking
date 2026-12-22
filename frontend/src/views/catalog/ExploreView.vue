<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { catalogApi, bookingApi } from '@/api/services'
import type { RoomType, Availability, StayInput, Quote } from '@/api/types'
import { commandKey } from '@/api/client'
import { useAuth } from '@/stores/auth'
import { useTask } from '@/composables/useTask'
import { day, money, time, discount } from '@/shared/format'
import { defaultStay, saveStay, takeStay, roomImage } from '@/shared/stay'
import RoomCard from '@/components/RoomCard.vue'
import PublicHeader from '@/components/PublicHeader.vue'
import TaskNotice from '@/components/TaskNotice.vue'
import StayFields from '@/components/StayFields.vue'
import PriceBreakdown from '@/components/PriceBreakdown.vue'
const auth = useAuth(),
  router = useRouter(),
  { busy, error, success, run } = useTask()
const types = ref<RoomType[]>([]),
  available = ref<Availability[] | null>(null),
  detail = ref<RoomType | null>(null),
  quote = ref<Quote | null>(null)
const browsingOnly = computed(() => !!auth.user && auth.user.role !== 'CUSTOMER')
const saved = takeStay()
const route = useRoute()
const stay = ref<StayInput>(saved ?? defaultStay())
const planner = ref<HTMLFormElement>()
const results = ref<HTMLElement>()
const confirmation = ref<HTMLElement>()
const roomDialog = ref<HTMLDialogElement>()
function focusOn(element?: HTMLElement) {
  element?.focus({ preventScroll: true })
  element?.scrollIntoView({ block: 'start' })
}
const contact = reactive({
  contactName: auth.user?.displayName ?? '',
  contactEmail: auth.user?.email ?? '',
  contactPhone: '',
})
const key = commandKey()
const nights = computed(
  () =>
    Math.max(0, (Date.parse(stay.value.checkOut) - Date.parse(stay.value.checkIn)) / 86400000) || 0,
)
const selectedType = computed(() =>
  types.value.find((type) => type.id === stay.value.rooms[0]?.roomTypeId),
)
async function editStay() {
  quote.value = null
  await nextTick()
  focusOn(planner.value)
}
onMounted(() =>
  run(async () => {
    types.value = await catalogApi.types()
    const requested = types.value.find((type) => type.id === route.query.room)
    if (requested) await showRoomType(requested)
    await search()
    if (saved) {
      await nextTick()
      if (!stay.value.rooms[0]?.roomTypeId) focusOn(results.value)
    }
  }),
)
// Query all requested room types in one snapshot. Repeated rows share inventory.
const requests = computed(() => {
  const counts = new Map<string, number>()
  for (const group of stay.value.rooms) {
    if (group.roomTypeId) {
      counts.set(group.roomTypeId, (counts.get(group.roomTypeId) ?? 0) + Number(group.rooms))
    }
  }
  return counts
})
const rows = computed(() => {
  if (available.value) return available.value.map((item) => item.roomType)
  return types.value.filter((type) => !requests.value.size || requests.value.has(type.id))
})
const shortage = computed(() => {
  if (!available.value) return false
  return [...requests.value].some(
    ([id, count]) =>
      (available.value?.find((row) => row.roomType.id === id)?.availableRooms ?? 0) < count,
  )
})
const requestedRooms = (id: string) => requests.value.get(id) ?? stay.value.rooms[0]!.rooms

const checking = ref(false)
const stockError = ref('')
let refreshTimer: ReturnType<typeof setTimeout> | undefined
let revision = 0

// The empty room selector means "all types". Invalid dates and partial numeric
// inputs must not trigger a request or leave the previous stay's counts on screen.
function canCheckStock() {
  const { checkIn, checkOut, rooms } = stay.value
  return (
    checkIn >= day(0) &&
    checkOut > checkIn &&
    rooms.every(
      (row) =>
        Number.isInteger(row.rooms) &&
        row.rooms >= 1 &&
        row.rooms <= 10 &&
        Number.isInteger(row.guestsPerRoom) &&
        row.guestsPerRoom >= 1 &&
        row.guestsPerRoom <= (types.value.find((t) => t.id === row.roomTypeId)?.capacity ?? 20),
    )
  )
}

watch(
  stay,
  () => {
    clearTimeout(refreshTimer)
    revision++
    quote.value = null
    available.value = null
    error.value = ''
    stockError.value = ''
    checking.value = canCheckStock()
    if (checking.value) refreshTimer = setTimeout(search, 200)
  },
  { deep: true },
)
onUnmounted(() => {
  clearTimeout(refreshTimer)
  revision++
})

async function search() {
  clearTimeout(refreshTimer)
  if (!canCheckStock()) return
  const current = ++revision
  const ids = [...requests.value.keys()]
  const first = stay.value.rooms[0]!
  checking.value = true
  stockError.value = ''
  try {
    const data = await catalogApi.availability({
      checkIn: stay.value.checkIn,
      checkOut: stay.value.checkOut,
      roomTypeId: ids.join(','),
      rooms: first.rooms,
      guestsPerRoom: ids.length > 1 ? 1 : first.guestsPerRoom,
      includeUnavailable: true,
    })
    // A slower response for a previous selection cannot replace the newest one.
    if (current !== revision) return
    available.value = data.filter((item) => !ids.length || ids.includes(item.roomType.id))
  } catch (cause) {
    if (current !== revision) return
    available.value = null
    stockError.value =
      cause instanceof Error ? cause.message : '暂时无法获取余量，请点击「查询可用客房」重试。'
  } finally {
    if (current === revision) checking.value = false
  }
}
function showAll() {
  const first = stay.value.rooms[0]!
  stay.value.rooms = [{ ...first, roomTypeId: '' }]
  available.value = null
  focusOn(planner.value)
}
function availability() {
  if (!planner.value) return
  for (const input of planner.value.querySelectorAll('input')) {
    if (!input.reportValidity()) return
  }
  if (stay.value.rooms.length > 1 && !planner.value.reportValidity()) return
  void run(async () => {
    await search()
    await nextTick()
    focusOn(results.value)
  })
}
async function selectRoom(room: RoomType) {
  const selection = stay.value.rooms[0]!
  roomDialog.value?.close()
  if (!requests.value.has(room.id)) {
    // Narrow an existing all-room search without losing its date-specific stock.
    const match = available.value?.find((item) => item.roomType.id === room.id)
    selection.roomTypeId = room.id
    await nextTick()
    if (match) available.value = [match]
  }
  focusOn(planner.value)
}
function getQuote() {
  if (shortage.value || checking.value) {
    focusOn(results.value)
    return
  }
  if (!auth.user) {
    saveStay(stay.value)
    void router.push({ path: '/login/customer', query: { next: '/customer/explore' } })
    return
  }
  if (auth.user.role !== 'CUSTOMER') return
  void run(async () => {
    quote.value = await bookingApi.quote(stay.value)
    await nextTick()
    focusOn(confirmation.value)
  })
}
function create() {
  void run(async () => {
    if (!quote.value) return
    const input = { quoteId: quote.value.id, ...contact }
    const result = await bookingApi.create(input, key(input))
    await router.push('/customer/bookings/' + result.id)
  })
}

async function showRoomType(type: RoomType) {
  detail.value = await catalogApi.detail(type.id)
  roomDialog.value?.showModal()
}
</script>
<template>
  <PublicHeader v-if="!auth.user || browsingOnly" />
  <div :class="{ 'page-width public-explore': !auth.user || browsingOnly }">
    <div class="page-heading">
      <div>
        <div class="eyebrow">FIND YOUR STAY</div>
        <h1>{{ quote ? '确认入住信息' : '探索客房' }}</h1>
        <p>
          {{
            quote
              ? '核对房价与联系方式，提交后即可前往收银台。'
              : '按入住日期查找空房，选择一间或组合多种房型。'
          }}
        </p>
      </div>
      <ol v-if="!browsingOnly" class="progress-steps">
        <li :class="{ done: quote }">选房</li>
        <li :class="{ current: quote }">核对预订</li>
        <li>付款</li>
      </ol>
    </div>
    <TaskNotice :busy="busy" :error="error" :success="success" />
    <dialog ref="roomDialog" aria-label="客房详情">
      <template v-if="detail">
        <img class="detail-photo" :src="roomImage(detail.name)" alt="客房示意图" />
        <div class="row spread">
          <h3>{{ detail.name }}</h3>
          <button @click="roomDialog?.close()">关闭</button>
        </div>
        <p>{{ detail.description }}</p>
        <p>基础价 {{ money(detail.basePrice) }} / 晚 · 最多 {{ detail.capacity }} 人</p>
        <button class="primary" @click="selectRoom(detail)">
          {{ shortage ? '调整入住安排' : '选择房型' }}
        </button>
      </template>
    </dialog>
    <form
      v-show="!quote"
      ref="planner"
      tabindex="-1"
      class="panel stay-planner"
      @submit.prevent="browsingOnly ? availability() : getQuote()"
    >
      <div class="row spread search-caption">
        <div class="row">
          <img v-if="selectedType" :src="roomImage(selectedType.name)" alt="" /><strong>{{
            selectedType?.name ?? '安排入住'
          }}</strong>
          <span v-if="stay.rooms.length > 1">等 {{ stay.rooms.length }} 组</span>
        </div>
        <span
          >{{ nights }} 晚　·　{{
            stay.rooms.reduce((sum, r) => sum + Number(r.rooms), 0)
          }}
          间　·　{{ stay.rooms.reduce((sum, r) => sum + r.rooms * r.guestsPerRoom, 0) }} 人</span
        >
      </div>
      <fieldset :disabled="busy" :class="{ single: stay.rooms.length === 1 }">
        <StayFields v-model="stay" :types="types" />
        <div class="row">
          <button type="button" :class="{ primary: browsingOnly }" @click="availability">
            查询可用客房
          </button>
          <button v-if="!browsingOnly" class="primary" :disabled="shortage || checking">
            {{ auth.user ? '获取本次报价' : '登录后获取报价' }} →
          </button>
        </div>
      </fieldset>
      <p v-if="shortage" class="notice error" role="alert">
        所选日期余量不足，请调整间数、日期或房型。
      </p>
    </form>
    <section v-if="quote" ref="confirmation" tabindex="-1" class="quote-layout">
      <article class="panel itinerary">
        <img
          v-if="quote.snapshot.rooms[0]"
          :src="roomImage(quote.snapshot.rooms[0].roomTypeName)"
          alt=""
          class="itinerary-photo"
        />
        <div class="itinerary-content">
          <div class="row spread">
            <h2>本次报价</h2>
            <span class="booking-total">{{ money(quote.totalAmount) }}</span>
          </div>
          <div class="quote-room" v-for="(room, i) in quote.snapshot.rooms" :key="i">
            <img
              v-if="quote.snapshot.rooms.length > 1"
              :src="roomImage(room.roomTypeName)"
              alt=""
            />
            <div>
              <strong>{{ room.roomTypeName }}</strong>
              <p>
                {{ quote.snapshot.checkIn }} 至 {{ quote.snapshot.checkOut }} ·
                {{ room.nights.length }} 晚 · {{ room.guests }} 人
              </p>
            </div>
          </div>
          <div class="row spread">
            <span class="pill">{{ discount(quote.snapshot.discountRatio) }}</span
            ><button type="button" class="text-button" :disabled="busy" @click="editStay">
              修改入住安排
            </button>
          </div>
          <p class="hint">报价有效至 {{ time(quote.expiresAt) }}，提交预订后保留客房。</p>
          <PriceBreakdown :snapshot="quote.snapshot" />
        </div>
      </article>
      <form class="panel contact-form" @submit.prevent="create">
        <div>
          <div class="eyebrow">GUEST DETAILS</div>
          <h2>预订联系人</h2>
          <p class="muted">请留下可联系的电话与邮箱，以便接收预订信息。</p>
        </div>
        <fieldset :disabled="busy">
          <div class="grid">
            <label>联系人<input v-model="contact.contactName" required maxlength="80" /></label
            ><label
              >联系邮箱<input
                v-model="contact.contactEmail"
                type="email"
                required
                maxlength="254" /></label
            ><label
              >联系电话<input
                v-model="contact.contactPhone"
                type="tel"
                required
                minlength="5"
                maxlength="30"
            /></label>
          </div>
          <p class="hint">已确认的预订可在入住前至少 24 小时取消或改订。</p>
          <button class="primary">确认预订，查看订单</button>
        </fieldset>
      </form>
    </section>
    <section v-show="!quote" ref="results" tabindex="-1" class="available-rooms">
      <div class="row spread">
        <h2 aria-live="polite">
          {{ available || checking ? '入住期间余量' : requests.size ? '已选房型' : '全部客房' }}
        </h2>
        <button v-if="requests.size" :disabled="busy" type="button" @click="showAll">
          查看全部房型
        </button>
      </div>
      <p v-if="stockError" class="notice error" role="alert">余量查询失败：{{ stockError }}</p>
      <p v-else-if="checking" class="stay-period" role="status">正在更新入住期间余量…</p>
      <p v-else-if="available" class="stay-period">
        {{ stay.checkIn }} 至 {{ stay.checkOut }} · {{ nights }} 晚
        <span>余量按同一间客房全程可住计算，离店日不计入。</span>
      </p>
      <p v-if="available && !available.length" class="empty">
        暂无符合条件的客房，请调整日期或入住人数。
      </p>
      <p v-else-if="!busy && !error && !types.length" class="empty">暂未开放房型，请稍后再来。</p>
      <div :class="['room-grid', { focused: rows.length === 1 }]">
        <RoomCard
          v-for="room in rows"
          :key="room.id"
          :room="room"
          :availability="available?.find((item) => item.roomType.id === room.id)"
          :busy="busy"
          :requested="requestedRooms(room.id)"
          :chosen="requests.has(room.id)"
          :can-book="!browsingOnly && !checking && !shortage && stay.rooms.length === 1"
          @book="planner?.requestSubmit()"
          @select="selectRoom(room)"
          @detail="run(() => showRoomType(room))"
        />
      </div>
    </section>
  </div>
</template>
<style scoped>
.stay-period {
  display: flex;
  gap: 6px 18px;
  flex-wrap: wrap;
  color: var(--accent);
  font-weight: 600;
}
.stay-period span {
  color: var(--muted);
  font-size: 14px;
  font-weight: 400;
}
.room-grid.focused {
  grid-template-columns: minmax(0, 1fr);
}
@media (min-width: 860px) {
  .focused :deep(.room-card) {
    display: grid;
    grid-template-columns: 38% 1fr;
  }
  .focused :deep(.room-photo),
  .focused :deep(.room-photo img) {
    height: 100%;
    aspect-ratio: auto;
  }
  .focused :deep(.room-copy) {
    padding: 24px;
  }
}
.detail-photo {
  width: 100%;
  border-radius: 12px;
  margin-bottom: 18px;
}
.available-rooms > .row {
  margin: 26px 0 16px;
}
.available-rooms h2 {
  margin: 0;
  font-size: 23px;
}
.quote-room {
  display: flex;
  gap: 18px;
  align-items: center;
  margin-block: 14px;
}
.quote-room img {
  width: 110px;
  aspect-ratio: 1.5;
  object-fit: cover;
  border-radius: 10px;
}
.quote-room p {
  margin: 4px 0 0;
  color: var(--muted);
  font-size: 14px;
}
@media (min-width: 1100px) {
  .stay-planner .single {
    grid-template-columns: minmax(360px, 2fr) 3fr;
    align-items: start;
  }
  .single :deep(.selection-row) {
    grid-template-columns: 2fr 1fr 1fr;
  }
  .single :deep(.selection-row button:disabled) {
    display: none;
  }
  .stay-planner {
    padding: 22px;
  }
}
</style>
