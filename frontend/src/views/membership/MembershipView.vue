<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { membershipApi } from '@/api/services'
import type { Plan, Membership, Purchase, Page } from '@/api/types'
import { commandKey } from '@/api/client'
import { useTask } from '@/composables/useTask'
import { money, time, label, discount } from '@/shared/format'
import TaskNotice from '@/components/TaskNotice.vue'
import PageNav from '@/components/PageNav.vue'
const plans = ref<Plan[]>([]),
  member = ref<Membership | null>(null),
  purchases = ref<Page<Purchase>>({ items: [], page: 0, size: 20, total: 0 })
const currentPlan = computed(() => plans.value.find((plan) => plan.id === member.value?.planId))
const router = useRouter(),
  { busy, error, run } = useTask(),
  key = commandKey()
async function load(page = 0) {
  ;[plans.value, member.value, purchases.value] = await Promise.all([
    membershipApi.plans(),
    membershipApi.me(),
    membershipApi.purchases(page),
  ])
}
onMounted(() => run(() => load()))
function buy(id: string) {
  void run(async () => {
    const result = await membershipApi.buy(id, key(id))
    await router.push('/customer/payments/' + result.paymentOrderId + '?membership=1')
  })
}

function refreshPurchase(purchase: Purchase) {
  void run(async () => {
    await membershipApi.purchase(purchase.id)
    await load(purchases.value.page)
  })
}
</script>
<template>
  <div class="page-heading">
    <div>
      <div class="eyebrow">MEMBERSHIP</div>
      <h1>会员权益</h1>
      <p>付款成功后激活；有效会员续期沿用原方案。</p>
    </div>
    <button :disabled="busy" @click="run(() => load(purchases.page))">刷新权益</button>
  </div>
  <TaskNotice :busy="busy" :error="error" />
  <section v-if="member" class="hero member-hero">
    <div class="club-id">
      <small>HOLIDAY　 /　 CLUB</small
      ><strong>{{ member.active ? discount(member.discountRatio) : '假日旅居' }}</strong
      ><span>{{ currentPlan?.name ?? 'Holiday Club' }}</span>
    </div>
    <div>
      <h2>{{ member.active ? '你的会员权益已生效' : '为每次入住，多一份礼遇' }}</h2>
      <p v-if="member.active">
        客房享 {{ discount(member.discountRatio) }} · 有效至 {{ time(member.validUntil) }}
      </p>
      <p v-else>选择下方方案，支付会费后即可享受会员房价。</p>
      <RouterLink v-if="member.active" class="button cream" to="/customer/explore"
        >预订会员房价 →</RouterLink
      >
      <button
        v-if="member.active && member.planId"
        class="renew"
        :disabled="busy"
        @click="buy(member.planId)"
      >
        按原方案续期
      </button>
    </div>
  </section>
  <div v-if="!member?.active" class="cards">
    <article v-for="plan in plans" :key="plan.id" class="panel member-plan row spread">
      <div>
        <h3>{{ plan.name }}</h3>
        <p>{{ plan.durationDays }} 天 · 客房 {{ discount(plan.discountRatio) }}</p>
      </div>
      <h2>{{ money(plan.fee) }}</h2>
      <button v-if="!member?.active" class="primary" :disabled="busy" @click="buy(plan.id)">
        购买会员
      </button>
    </article>
  </div>
  <section class="panel">
    <h3>购买与续期记录</h3>
    <div class="table-wrap">
      <table>
        <thead>
          <tr>
            <th>购买单</th>
            <th>金额</th>
            <th>状态</th>
            <th>权益</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="purchase in purchases.items" :key="purchase.id">
            <td>#{{ purchase.id }}</td>
            <td>{{ money(purchase.fee) }}</td>
            <td>
              <span class="pill" :data-status="purchase.status">{{ label(purchase.status) }}</span>
            </td>
            <td>{{ purchase.durationDays }}天 / {{ discount(purchase.discountRatio) }}</td>
            <td>
              <RouterLink :to="'/customer/payments/' + purchase.paymentOrderId + '?membership=1'">{{
                purchase.status === 'PENDING_PAYMENT' ? '继续付款' : '查看订单'
              }}</RouterLink
              ><button :disabled="busy" @click="refreshPurchase(purchase)">刷新</button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
    <p v-if="!purchases.items.length" class="empty">暂无购买记录。</p>
    <PageNav
      :page="purchases.page"
      :total="purchases.total"
      :count="purchases.items.length"
      :busy="busy"
      @change="(page) => run(() => load(page))"
    />
  </section>
</template>
<style scoped>
.member-hero {
  background-image: linear-gradient(90deg, #102e2af0, #14423f44), url('@/assets/garden.avif');
  min-height: 210px;
}
.member-plan h2,
.member-plan p {
  margin: 0;
}
.member-plan h2 {
  margin-left: auto;
  color: var(--accent);
}
.member-plan h3 {
  margin-bottom: 4px;
}
.member-plan {
  border-left: 5px solid #b3925b;
  margin-bottom: 0;
  gap: 24px;
}
</style>
