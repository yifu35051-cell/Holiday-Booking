<script setup lang="ts">
import Icon from './Icon.vue'
import { onMounted, ref, watch } from 'vue'
import { paymentApi } from '@/api/services'
import type { SandboxWallet, WalletEntry } from '@/api/types'
import { commandKey } from '@/api/client'
import { useTask } from '@/composables/useTask'
import { money, time } from '@/shared/format'
import TaskNotice from './TaskNotice.vue'

const props = defineProps<{ task?: 'setup' | 'credit'; amount?: string }>()
const emit = defineEmits<{ done: [wallet: SandboxWallet]; working: [busy: boolean] }>()
const wallet = ref<SandboxWallet | null>(null)
const entries = ref<WalletEntry[]>([])
const page = ref(0)
const loginPassword = ref(''),
  pin = ref(''),
  confirmation = ref(''),
  oldPin = ref('')
const creditPin = ref(''),
  creditAmount = ref('1000.00')
let creditKey = commandKey()
const { busy, error, success, run } = useTask()

watch(busy, (value) => emit('working', value), { flush: 'sync' })
async function reload() {
  wallet.value = await paymentApi.wallet()
  if (!props.task) entries.value = await paymentApi.entries(page.value)
}
onMounted(
  () =>
    void run(async () => {
      await reload()
      if (props.task && wallet.value) {
        const due = Number(props.amount) - Number(wallet.value.balance)
        creditAmount.value = due <= 100 ? '100.00' : due <= 1000 ? '1000.00' : '10000.00'
        if (wallet.value.configured && (props.task === 'setup' || due <= 0))
          emit('done', wallet.value)
      }
    }),
)

function savePin() {
  void run(async () => {
    try {
      if (wallet.value?.configured) {
        wallet.value = await paymentApi.changePin(oldPin.value, pin.value, confirmation.value)
      } else {
        wallet.value = await paymentApi.setupWallet(
          loginPassword.value,
          pin.value,
          confirmation.value,
        )
      }
      if (props.task) emit('done', wallet.value)
    } catch (failure) {
      await reload().catch(() => {})
      throw failure
    } finally {
      loginPassword.value = pin.value = confirmation.value = oldPin.value = ''
    }
  }, '支付密码已保存。')
}

function credit() {
  void run(async () => {
    try {
      wallet.value = await paymentApi.credit(
        creditAmount.value,
        creditPin.value,
        creditKey({ amount: creditAmount.value }),
      )
      creditKey = commandKey()
      page.value = 0
      if (!props.task) entries.value = await paymentApi.entries(0)
      if (props.task) emit('done', wallet.value)
    } catch (failure) {
      await reload().catch(() => {})
      throw failure
    } finally {
      creditPin.value = ''
    }
  }, '模拟充值完成；未产生真实资金交易。')
}

function turnPage(delta: number) {
  void run(async () => {
    const next = page.value + delta
    const rows = await paymentApi.entries(next)
    page.value = next
    entries.value = rows
  })
}
const entryLabels = { CREDIT: '模拟充值', PAYMENT: '付款扣款', REFUND: '退款到账' }
</script>

<template>
  <section :class="['wallet-panel', { panel: !task, guided: task }]">
    <div v-if="!task" class="row spread">
      <h2>假日钱包</h2>
      <button :disabled="busy" @click="run(reload)">刷新余额与流水</button>
    </div>
    <p class="hint">
      {{
        task === 'credit'
          ? '仅增加演示余额，不连接银行。充值后仍需确认付款。'
          : '仅用于模拟支付。请设置独立的六位数字密码，切勿使用真实支付密码。'
      }}
    </p>
    <TaskNotice :busy="busy" :error="error" :success="success" />
    <template v-if="wallet">
      <div v-if="!task" class="wallet-face">
        <div class="row spread">
          <span>可用模拟余额 · {{ wallet.currency }}</span
          ><Icon name="wallet" />
        </div>
        <strong>{{ money(wallet.balance) }}</strong
        ><small>HOLIDAY　 /　 DEMO</small>
      </div>
      <p v-if="wallet.lockedUntil" role="alert">
        支付验证已锁定，解锁时间：{{ time(wallet.lockedUntil) }}。解锁后请刷新。
      </p>
      <p v-else-if="wallet.configured && !task" class="hint" role="status">
        密码验证剩余 {{ wallet.attemptsRemaining }} 次，连续错误 5 次锁定 15 分钟。
      </p>
      <details v-if="task !== 'credit'" :open="!wallet.configured">
        <summary :hidden="!!task">
          {{ wallet.configured ? '修改支付密码' : '第一步：设置支付密码' }}
        </summary>
        <form class="toolbar" @submit.prevent="savePin">
          <label v-if="!wallet.configured"
            >当前账号登录密码
            <input
              v-model="loginPassword"
              type="password"
              autocomplete="current-password"
              maxlength="72"
              required
            />
          </label>
          <label v-else
            >原支付密码
            <input
              v-model="oldPin"
              type="password"
              inputmode="numeric"
              pattern="[0-9]{6}"
              maxlength="6"
              autocomplete="off"
              required
            />
          </label>
          <label
            >新的6位数字支付密码
            <input
              v-model="pin"
              type="password"
              inputmode="numeric"
              pattern="[0-9]{6}"
              maxlength="6"
              autocomplete="new-password"
              required
            />
          </label>
          <label
            >再次输入支付密码
            <input
              v-model="confirmation"
              type="password"
              inputmode="numeric"
              pattern="[0-9]{6}"
              maxlength="6"
              autocomplete="new-password"
              required
            />
          </label>
          <button class="primary" :disabled="busy || !!wallet.lockedUntil">保存支付密码</button>
        </form>
      </details>
      <details v-if="wallet.configured && task !== 'setup'" :open="task === 'credit'">
        <summary :hidden="!!task">模拟充值（不连接银行）</summary>
        <p v-if="task">
          当前余额 {{ money(wallet.balance) }} · 本单应付 {{ money(amount ?? '0') }}
        </p>
        <form class="toolbar" @submit.prevent="credit">
          <label
            >充值额度<select v-model="creditAmount">
              <option value="100.00">100元</option>
              <option value="1000.00">1000元</option>
              <option value="10000.00">10000元</option>
            </select></label
          >
          <label
            >支付密码
            <input
              v-model="creditPin"
              type="password"
              inputmode="numeric"
              pattern="[0-9]{6}"
              maxlength="6"
              autocomplete="off"
              required
            />
          </label>
          <button :disabled="busy || !!wallet.lockedUntil">确认模拟充值</button>
        </form>
      </details>
      <details v-if="!task">
        <summary>资金流水（第{{ page + 1 }}页）</summary>
        <p v-if="!entries.length" class="empty">本页没有资金流水。</p>
        <article v-for="entry in entries" :key="entry.id" class="ledger-entry">
          <div class="row spread">
            <strong>{{ entryLabels[entry.kind] }}</strong
            ><strong :class="{ incoming: entry.kind !== 'PAYMENT' }"
              >{{ entry.kind === 'PAYMENT' ? '−' : '+'
              }}{{ money(Math.abs(Number(entry.amount))) }}</strong
            >
          </div>
          <p>交易后余额 {{ money(entry.balanceAfter) }} · {{ time(entry.createdAt) }}</p>
          <small>{{ entry.reference }}</small>
        </article>
        <div class="row">
          <button :disabled="busy || page === 0" @click="turnPage(-1)">上一页</button>
          <button :disabled="busy || entries.length < 20" @click="turnPage(1)">下一页</button>
        </div>
      </details>
    </template>
  </section>
</template>

<style scoped>
.guided details {
  border: none;
  margin: 0;
  padding: 0;
}
.guided .toolbar {
  display: grid;
  grid-template-columns: 1fr;
  gap: 14px;
}
.guided .toolbar label {
  width: 100%;
  min-width: 0;
}
.guided summary {
  display: none;
}
</style>
