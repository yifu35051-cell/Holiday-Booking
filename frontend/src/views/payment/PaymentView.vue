<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import ActionDialog from '@/components/ActionDialog.vue'
import PaymentPin from '@/components/PaymentPin.vue'
import Icon from '@/components/Icon.vue'
import { useRoute } from 'vue-router'
import { paymentApi } from '@/api/services'
import type { Attempt, Payment, SandboxWallet } from '@/api/types'
import { commandKey } from '@/api/client'
import { useTask } from '@/composables/useTask'
import { label, money, time } from '@/shared/format'
import TaskNotice from '@/components/TaskNotice.vue'
import SandboxWalletPanel from '@/components/SandboxWalletPanel.vue'

const route = useRoute()
const id = String(route.params.id)
const bookingId =
  typeof route.query.booking === 'string' && /^\d+$/.test(route.query.booking)
    ? route.query.booking
    : ''

const payment = ref<Payment | null>(null)
const method = ref('Alipay')
const pin = ref('')
const selected = ref<Attempt | null>(null)
const wallet = ref<SandboxWallet | null>(null)
const editingWallet = ref(false)
const prompt = ref<'setup' | 'credit' | null>(null)
const locked = computed(
  () => !!wallet.value?.lockedUntil && Date.parse(wallet.value.lockedUntil) > now.value,
)
const walletTask = computed(() => {
  if (!sandbox.value || !wallet.value) return null
  if (!wallet.value.configured) return 'setup'
  return needsCredit.value ? 'credit' : null
})
const channelName = (channel: string) => (channel === 'Alipay' ? '支付宝' : '微信支付')

async function loadWallet() {
  if (sandbox.value) wallet.value = await paymentApi.wallet()
}

function completed(value: SandboxWallet) {
  wallet.value = value
  prompt.value = null
  error.value = ''
  success.value =
    walletTask.value === 'credit'
      ? '支付密码已设置。请补足余额后继续付款。'
      : '钱包已就绪，请核对金额后继续付款。'
}
const now = ref(Date.now())
let key = commandKey()
const { busy, error, success, run } = useTask()
const secondsLeft = computed(() =>
  payment.value
    ? Math.max(0, Math.floor((Date.parse(payment.value.expiresAt) - now.value) / 1000))
    : 0,
)
const payable = computed(() => payment.value?.status === 'PENDING' && secondsLeft.value > 0)
const sandbox = computed(() => ['MOCK', 'WIREMOCK'].includes(payment.value?.provider ?? ''))
const needsCredit = computed(
  () => wallet.value?.configured && Number(wallet.value.balance) < Number(payment.value?.amount),
)
const pending = computed(() =>
  payment.value?.attempts.some((a) => ['CREATED', 'PENDING', 'UNKNOWN'].includes(a.status)),
)
let timer: ReturnType<typeof setInterval> | undefined
let ticks = 0
let polling = false
onMounted(() => {
  timer = setInterval(() => {
    now.value = Date.now()
    ticks++
    if (
      !prompt.value &&
      ticks % 3 === 0 &&
      payable.value &&
      pending.value &&
      !busy.value &&
      !polling
    ) {
      polling = true
      void paymentApi
        .get(id)
        .then((result) => {
          if (!busy.value && payable.value && pending.value) {
            payment.value = result
            if (result.status === 'SUCCEEDED') void loadWallet().catch(() => {})
          }
        })
        .catch(() => {
          /* Manual query remains available after a temporary network failure. */
        })
        .finally(() => {
          polling = false
        })
    }
  }, 1000)
  void run(async () => {
    payment.value = await paymentApi.get(id)
    await loadWallet()
  })
})
onUnmounted(() => {
  clearInterval(timer)
  pin.value = ''
})

// Never start a gateway attempt until the guest can actually authorise it.
function start(existing?: Attempt) {
  void run(async () => {
    if (!payment.value || !payable.value) return
    await loadWallet()
    if (locked.value || !payable.value) return
    if (walletTask.value) {
      prompt.value = walletTask.value
      return
    }
    if (existing) {
      openCheckout(existing)
      return
    }
    if (pending.value) return
    const input = { id, amount: payment.value.amount, method: method.value }
    payment.value = await paymentApi.start(id, input.amount, input.method, key(input))
    key = commandKey()
    const attempt = payment.value.attempts.find(
      (item) =>
        ['MOCK', 'WIREMOCK'].includes(item.provider) &&
        ['CREATED', 'PENDING'].includes(item.status),
    )
    if (attempt && wallet.value?.configured && !locked.value && payable.value) openCheckout(attempt)
  })
}
function refreshPayment() {
  void run(async () => {
    payment.value = await paymentApi.refresh(id)
    await loadWallet()
  })
}
function openCheckout(attempt: Attempt) {
  selected.value = attempt
  pin.value = ''
  error.value = ''
}
watch(
  () => payment.value?.attempts,
  (attempts) => {
    if (
      selected.value &&
      !attempts?.some(
        (a) => a.id === selected.value?.id && ['PENDING', 'CREATED', 'UNKNOWN'].includes(a.status),
      )
    )
      dismissCheckout()
  },
)
watch(payable, (active) => {
  if (!active) {
    dismissCheckout()
    prompt.value = null
  }
})
function dismissCheckout() {
  selected.value = null
  error.value = ''
  pin.value = ''
}
function authorize() {
  void run(async () => {
    if (!selected.value || !payable.value || !/^[0-9]{6}$/.test(pin.value)) return
    try {
      payment.value = await paymentApi.authorize(selected.value.id, pin.value)
      selected.value = null
    } finally {
      pin.value = ''
      await loadWallet().catch(() => {})
      if (walletTask.value || locked.value) selected.value = null
    }
  }, '授权已提交，正在等待渠道确认；页面会自动更新，也可点击查询支付结果。')
}
function cancel(attempt: Attempt) {
  void run(async () => {
    payment.value = await paymentApi.cancel(attempt.id)
    dismissCheckout()
    key = commandKey()
  }, '当前交易已查询/关闭，预订本身未取消；若已付款，以实际结果为准。')
}
</script>
<template>
  <div class="page-heading">
    <div>
      <div class="eyebrow">HOLIDAY　 /　 CHECKOUT</div>
      <h1>付款订单 #{{ id }}</h1>
      <p>请核对收款方与金额。演示支付仅使用模拟资金，不会从真实账户扣款。</p>
    </div>
    <button :disabled="busy" @click="refreshPayment">查询支付结果</button>
  </div>
  <TaskNotice
    :busy="busy"
    :error="selected ? undefined : error"
    :success="payment?.status === 'SUCCEEDED' ? '' : success"
  />
  <template v-if="payment">
    <section v-if="payment.status === 'SUCCEEDED'" class="panel payment-success" role="status">
      <Icon name="check" />
      <h2>支付成功 · {{ money(payment.amount) }}</h2>
      <RouterLink v-if="bookingId" class="button primary" :to="'/customer/bookings/' + bookingId"
        >查看预订详情</RouterLink
      >
      <RouterLink
        v-else-if="route.query.membership"
        class="button primary"
        to="/customer/membership"
        >查看会员权益</RouterLink
      >
      <RouterLink v-else class="button primary" to="/customer/bookings">返回我的预订</RouterLink>
    </section>
    <div class="checkout-grid" :class="{ complete: !payable }">
      <section class="panel checkout-summary">
        <div class="row spread">
          <span class="pill" :data-status="payment.status">{{
            payment.status === 'PENDING' && !pending ? '待付款' : label(payment.status)
          }}</span
          ><span class="booking-total">{{ money(payment.amount) }}</span>
        </div>
        <p class="row spread">
          <span>收款方</span><strong>Holiday Booking · {{ payment.currency }}</strong>
        </p>
        <p v-if="payment.status === 'PENDING'">
          有效至 {{ time(payment.expiresAt)
          }}<span> · 剩余 {{ Math.floor(secondsLeft / 60) }} 分 {{ secondsLeft % 60 }} 秒</span>
        </p>
        <template v-if="payment.status === 'SUCCEEDED'">
          <div
            v-for="record in payment.attempts.filter((item) => item.status === 'SUCCEEDED')"
            :key="record.id"
            class="receipt"
          >
            <p>{{ channelName(record.method) }} · {{ money(payment.amount) }}</p>
            <p>付款时间　{{ time(record.paidAt) }}</p>
            <small>交易号　{{ record.outTradeNo }}</small>
          </div>
        </template>
        <p v-if="payment.status === 'PENDING' && !secondsLeft">
          已超过付款期限，请查询支付结果以同步状态。
        </p>
        <p v-if="sandbox && wallet" class="row spread">
          <span>假日钱包余额</span><strong>{{ money(wallet.balance) }}</strong>
        </p>
        <p v-if="locked && wallet?.lockedUntil" role="alert" class="notice error">
          支付验证已锁定，请在 {{ time(wallet.lockedUntil) }} 后重试。
        </p>
      </section>
      <section v-if="payable" class="panel">
        <form v-if="!pending" class="payment-methods" @submit.prevent="start()">
          <fieldset :disabled="busy">
            <legend>选择支付方式</legend>
            <label
              v-for="channel in sandbox ? ['Alipay', 'Wechat'] : ['Alipay']"
              :key="channel"
              :class="{ chosen: method === channel }"
            >
              <span :class="['pay-icon', channel]">{{ channel === 'Alipay' ? '支' : '微' }}</span>
              <span
                >{{ channelName(channel)
                }}<small
                  >{{ channel === 'Wechat' ? 'WeChat Pay' : 'Alipay' }} · 模拟支付</small
                ></span
              >
              <input type="radio" v-model="method" :value="channel" name="channel" />
            </label>
          </fieldset>
          <p v-if="walletTask === 'setup'" class="hint">首次付款需设置独立的六位支付密码。</p>
          <p v-else-if="walletTask === 'credit' && wallet" class="notice error">
            余额不足，还差
            {{ money(Number(payment.amount) - Number(wallet.balance)) }}。充值后可返回本单继续付款。
          </p>
          <button class="primary" :disabled="busy || locked">
            {{
              walletTask === 'setup'
                ? '设置支付密码'
                : walletTask === 'credit'
                  ? '去充值'
                  : '确认支付 ' + money(payment.amount)
            }}
          </button>
        </form>
        <div v-if="pending && !selected" class="waiting" role="status">
          <strong>正在核对交易状态</strong>
          <p>
            每 3 秒自动更新。状态未知时请先查询支付结果，请勿重复付款。未授权的交易可在下方继续。
          </p>
        </div>
        <ActionDialog
          v-if="prompt"
          :title="prompt === 'setup' ? '设置支付密码' : '为假日钱包充值'"
          :busy="editingWallet"
          @dismiss="prompt = null"
        >
          <SandboxWalletPanel
            :task="prompt"
            :amount="payment.amount"
            @done="completed"
            @working="editingWallet = $event"
          />
        </ActionDialog>
        <ActionDialog
          v-if="selected && payable"
          :busy="busy"
          :error="error"
          :title="channelName(selected.method) + ' · 确认付款'"
          @dismiss="dismissCheckout"
        >
          <form class="authorize" @submit.prevent="authorize">
            <div class="pay-review">
              <small>Holiday Booking　·　付款订单 #{{ id }}</small>
              <strong>{{ money(payment.amount) }}</strong>
              <p>假日钱包余额 {{ money(wallet?.balance ?? '0') }} · 仅扣模拟资金</p>
            </div>
            <PaymentPin v-model="pin" :busy="busy" />
            <small v-if="locked && wallet?.lockedUntil" role="alert"
              >钱包已锁定，{{ time(wallet.lockedUntil) }} 后刷新余额再试。</small
            >
            <small v-else-if="wallet"
              >请输入支付 PIN，剩余 {{ wallet.attemptsRemaining }} 次机会。</small
            >
            <button
              class="primary"
              :disabled="busy || pin.length !== 6 || !wallet?.configured || locked"
            >
              授权扣款 {{ money(payment.amount) }}
            </button>
            <button type="button" :disabled="busy" @click="dismissCheckout">暂不付款</button>
          </form>
        </ActionDialog>
      </section>
    </div>
    <section v-if="payment.attempts.length" class="panel attempt-list">
      <h2>支付尝试记录</h2>

      <article v-for="attempt in payment.attempts" :key="attempt.id" class="panel">
        <div class="row spread">
          <h3>{{ attempt.method }} · {{ label(attempt.status) }}</h3>
        </div>
        <p>交易号 {{ attempt.outTradeNo }}</p>
        <p v-if="attempt.paidAt">支付时间 {{ time(attempt.paidAt) }}</p>
        <div
          v-if="
            ['MOCK', 'WIREMOCK'].includes(attempt.provider) &&
            ['CREATED', 'PENDING', 'UNKNOWN'].includes(attempt.status) &&
            payable
          "
          class="row"
        >
          <button
            v-if="selected?.id !== attempt.id && attempt.status !== 'UNKNOWN'"
            class="primary"
            :disabled="busy || locked"
            @click="start(attempt)"
          >
            继续付款
          </button>
          <button :disabled="busy" @click="cancel(attempt)">取消当前交易</button>
        </div>
        <p
          v-else-if="attempt.checkoutUrl && !['MOCK', 'WIREMOCK'].includes(attempt.provider)"
          class="hint"
        >
          渠道支付内容：{{ attempt.checkoutUrl }}
        </p>
      </article>
      <div class="row">
        <RouterLink to="/customer/bookings">返回我的预订</RouterLink
        ><RouterLink to="/customer/membership">返回会员权益</RouterLink>
      </div>
    </section>
  </template>
</template>
<style scoped>
.checkout-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.2fr) minmax(0, 1fr);
  gap: 20px;
  align-items: start;
}
.checkout-grid.complete {
  grid-template-columns: 1fr;
}
.checkout-grid > section {
  min-width: 0;
  overflow-wrap: anywhere;
}
.attempt-list {
  margin-top: 20px;
  overflow-wrap: anywhere;
}
.receipt {
  margin-top: 22px;
  padding-top: 20px;
  border-top: 1px dashed var(--border);
}
.checkout-summary > .row {
  border-bottom: 1px solid var(--border);
  padding-bottom: 18px;
  margin-bottom: 20px;
}

.payment-success {
  background: #e2f2e9;
  display: flex;
  gap: 18px;
  align-items: center;
  flex-wrap: wrap;
}
.payment-success h2 {
  margin: 0;
  flex: 1;
}
.payment-success .icon {
  width: 36px;
  height: 36px;
  color: var(--accent);
}
.checkout-grid :deep(.booking-total) {
  font-size: clamp(21px, 2vw, 29px);
}
@media (max-width: 1100px) {
  .checkout-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
