<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { useAuth, portal } from '@/stores/auth'
import { useTask } from '@/composables/useTask'
import TaskNotice from '@/components/TaskNotice.vue'
import { label } from '@/shared/format'
import Icon from '@/components/Icon.vue'
import Brand from '@/components/Brand.vue'
const icons = {
  '': 'home',
  explore: 'search',
  bookings: 'calendar',
  membership: 'star',
  wallet: 'wallet',
  mail: 'mail',
  rooms: 'bed',
  notifications: 'mail',
  catalog: 'bed',
  plans: 'star',
  users: 'people',
  'all-mail': 'mail',
  exceptions: 'wallet',
  audit: 'list',
} as const
const auth = useAuth(),
  router = useRouter()
const { busy, error, run } = useTask()
const base = computed(() => portal(auth.user?.role ?? 'CUSTOMER'))
const links = computed(() => {
  const role = auth.user?.role
  const business =
    role === 'CUSTOMER'
      ? [
          ['explore', '探索客房'],
          ['bookings', '我的预订'],
          ['membership', '会员权益'],
          ['wallet', '假日钱包'],
        ]
      : [
          ['bookings', '预订管理'],
          ['rooms', '客房与封房'],
          ['notifications', '通知任务'],
        ]
  const admin =
    role === 'ADMIN'
      ? [
          ['catalog', '房型与价格'],
          ['plans', '会员方案'],
          ['users', '账户与角色'],
          ['all-mail', '全站邮件'],
          ['exceptions', '支付异常'],
          ['audit', '审计记录'],
        ]
      : []
  return [
    ['', role === 'CUSTOMER' ? '我的假日' : '工作台'],
    ...business,
    ['mail', '我的邮箱'],
    ...admin,
  ].map(([path, title]) => ({
    path: path!,
    title: title!,
  }))
})
function logout() {
  void run(async () => {
    const path = `/login${base.value}`
    await auth.logout()
    await router.replace(path)
  })
}
</script>
<template>
  <div v-if="auth.user" class="portal" :data-role="auth.user.role">
    <a class="skip-link" href="#main">跳到主要内容</a>
    <aside class="sidebar">
      <RouterLink class="brand" :to="base"><Brand /></RouterLink>
      <p class="portal-label">{{ auth.user.role === 'ADMIN' ? '酒店管理中心' : '前台服务中心' }}</p>
      <nav aria-label="工作空间导航">
        <RouterLink
          v-for="item in links"
          :key="item.path"
          :to="base + (item.path ? '/' + item.path : '')"
          :class="{ home: !item.path }"
          ><Icon :name="icons[item.path as keyof typeof icons]" />{{ item.title }}</RouterLink
        >
      </nav>
      <div class="account row" v-if="auth.user.role === 'CUSTOMER'">
        <span class="avatar">{{ auth.user.displayName.slice(0, 1) }}</span
        ><strong>{{ auth.user.displayName }}</strong>
        <button class="text-button" :disabled="busy" @click="logout">退出登录</button>
      </div>
    </aside>
    <div class="workspace">
      <header class="topbar" v-if="auth.user.role !== 'CUSTOMER'">
        <span
          >{{ label(auth.user.role) }}空间　/　{{
            links.find((item) => item.path === $route.path.split('/')[2])?.title ??
            ($route.path.includes('/payments/') ? '付款订单' : '工作台')
          }}</span
        >
        <div class="row">
          <span class="avatar">{{ auth.user.displayName.slice(0, 1) }}</span
          ><span>{{ auth.user.displayName }}</span
          ><button :disabled="busy" @click="logout">退出登录</button>
        </div>
      </header>
      <main id="main" tabindex="-1">
        <TaskNotice :error="error" /><RouterView v-slot="{ Component, route }"
          ><component :is="Component" :key="route.path"
        /></RouterView>
      </main>
    </div>
  </div>
</template>
