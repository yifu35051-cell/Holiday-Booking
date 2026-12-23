<script setup lang="ts">
import Brand from './Brand.vue'
import Icon from './Icon.vue'
import { portal, useAuth } from '@/stores/auth'
import { label } from '@/shared/format'
import { onMounted, onUnmounted, ref } from 'vue'
const auth = useAuth()
const menu = ref<HTMLDetailsElement>()
function closeMenu() {
  if (menu.value) menu.value.open = false
}
function leaveMenu(event: FocusEvent) {
  // On iOS/iPadOS WebKit, tapping a link inside <details> blurs <summary> with relatedTarget === null
  // before click fires. Only close on focusout when keyboard focus moves to a known outside node.
  const next = event.relatedTarget as Node | null
  if (next && !menu.value?.contains(next)) closeMenu()
}
function outsidePointer(event: Event) {
  if (menu.value?.open && !menu.value.contains(event.target as Node | null)) closeMenu()
}
onMounted(() => document.addEventListener('pointerdown', outsidePointer))
onUnmounted(() => document.removeEventListener('pointerdown', outsidePointer))
</script>
<template>
  <header class="public-head">
    <div class="page-width">
      <RouterLink to="/" aria-label="假日旅居首页"><Brand /></RouterLink>
      <nav aria-label="旅居导航">
        <RouterLink to="/">首页</RouterLink>
        <RouterLink to="/explore">探索客房</RouterLink>
        <template v-if="!auth.user || auth.user.role === 'CUSTOMER'">
          <RouterLink to="/customer/bookings">我的预订</RouterLink>
          <RouterLink to="/customer/membership">会员权益</RouterLink>
        </template>
      </nav>
      <div v-if="auth.user" class="access">
        <RouterLink :to="portal(auth.user.role)" class="login-link">
          <Icon name="user" />{{
            auth.user.role === 'CUSTOMER' ? '我的假日' : label(auth.user.role) + '空间'
          }}
        </RouterLink>
      </div>
      <div v-else class="access">
        <details ref="menu" @keydown.esc="closeMenu" @focusout="leaveMenu">
          <summary>酒店团队 <Icon name="down" /></summary>
          <div>
            <RouterLink to="/login/staff" @click="closeMenu">员工入口</RouterLink
            ><RouterLink to="/login/admin" @click="closeMenu">管理员入口</RouterLink>
          </div>
        </details>
        <RouterLink to="/login/customer" class="login-link"
          ><Icon name="user" />登录 / 注册</RouterLink
        >
      </div>
    </div>
  </header>
</template>
