<script setup lang="ts">
import { nextTick, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import Brand from '@/components/Brand.vue'
import PasswordReset from '@/components/PasswordReset.vue'
import type { Role } from '@/api/types'
import { ApiError } from '@/api/client'
import { authApi } from '@/api/services'
import { useAuth, portal } from '@/stores/auth'
import { useTask } from '@/composables/useTask'
import TaskNotice from '@/components/TaskNotice.vue'
import { label } from '@/shared/format'
const props = defineProps<{ role: Role }>()
const route = useRoute()
const showPassword = ref(false)
const recovering = ref(false)
const passwordInput = ref<HTMLInputElement>()
const auth = useAuth(),
  router = useRouter(),
  email = ref(''),
  password = ref(''),
  displayName = ref(''),
  register = ref(false)
const { busy, error, success, run } = useTask()

function clearPassword() {
  password.value = ''
  showPassword.value = false
}

function switchForm(createAccount: boolean) {
  register.value = createAccount
  clearPassword()
  clearFeedback()
}

async function createCustomer() {
  try {
    await authApi.register(email.value, password.value, displayName.value)
    switchForm(false)
    success.value = '注册成功，请使用刚设置的登录密码登录。'
  } catch (cause) {
    // A conflict never updates credentials. Only this specific conflict belongs on the login form.
    if (!(cause instanceof ApiError) || cause.code !== 'EMAIL_EXISTS') throw cause
    switchForm(false)
    error.value = authMessage('该邮箱已注册，本次填写的密码未生效。请使用原账户的登录密码。', cause)
  }
  await nextTick()
  passwordInput.value?.focus()
}

function submit() {
  void run(async () => {
    email.value = email.value.trim()
    if (register.value) return createCustomer()
    try {
      await auth.login(props.role, email.value, password.value)
    } catch (cause) {
      if (!(cause instanceof ApiError) || cause.code !== 'AUTHENTICATION_FAILED') throw cause
      clearPassword()
      error.value = authMessage(
        '登录未成功。请核对邮箱和原登录密码。支付 PIN 不能用于登录。',
        cause,
      )
      await nextTick()
      passwordInput.value?.focus()
      return
    }
    clearPassword()
    const next = route.query.next
    const returnToStay =
      props.role === 'CUSTOMER' &&
      typeof next === 'string' &&
      (['/customer/explore', '/customer/bookings', '/customer/membership'].includes(next) ||
        /^[/]customer[/]mail[/]reply[/][NM][1-9][0-9]{0,18}$/.test(next))
    await router.replace(returnToStay ? next : portal(props.role))
  })
}

function authMessage(message: string, cause: ApiError) {
  return cause.traceId ? message + '（追踪号：' + cause.traceId + '）' : message
}

function clearFeedback() {
  error.value = ''
  success.value = ''
}

function beginRecovery() {
  switchForm(false)
  recovering.value = true
}

async function returnToLogin(changed: boolean) {
  recovering.value = false
  if (changed) success.value = '登录密码已更新，旧会话已退出。请使用新密码登录。'
  await nextTick()
  passwordInput.value?.focus()
}
</script>
<template>
  <main class="login-page">
    <section class="login-story">
      <RouterLink to="/" class="light">← 返回入口</RouterLink>
      <div>
        <div class="eyebrow">HOLIDAY / {{ role }}</div>
        <h1>
          {{
            role === 'CUSTOMER'
              ? '欢迎回到假日。'
              : role === 'STAFF'
                ? '用心服务，每一次抵达。'
                : '从容管理，每一个细节。'
          }}
        </h1>
        <p>
          {{
            role === 'CUSTOMER' ? '登录后继续安排旅程，随时查看预订。' : label(role) + '工作空间'
          }}
        </p>
      </div>
      <Brand />
    </section>
    <PasswordReset v-if="recovering" v-model:email="email" @back="returnToLogin" />
    <section v-else class="login-form">
      <div class="kicker">{{ register ? 'CREATE ACCOUNT' : 'WELCOME BACK' }}</div>
      <h2>{{ register ? '创建顾客账户' : label(role) + '登录' }}</h2>
      <p class="muted">
        {{ register ? '注册仅创建顾客账户。' : '请使用与你的入口身份一致的账户。' }}
      </p>
      <TaskNotice :busy="busy" :error="error" :success="success" />
      <form :key="register ? 'register' : 'login'" @submit.prevent="submit">
        <label v-if="register"
          >称呼<input
            v-model="displayName"
            :readonly="busy"
            required
            maxlength="80"
            autocomplete="name" /></label
        ><label
          >邮箱<input
            v-model="email"
            :readonly="busy"
            @input="clearFeedback"
            type="email"
            required
            maxlength="254"
            autocomplete="username" /></label
        ><label
          >密码<input
            ref="passwordInput"
            v-model="password"
            :readonly="busy"
            :type="showPassword ? 'text' : 'password'"
            required
            :minlength="register ? 12 : 1"
            maxlength="72"
            :autocomplete="register ? 'new-password' : 'current-password'"
        /></label>
        <div class="row spread">
          <label class="check"
            ><input v-model="showPassword" :disabled="busy" type="checkbox" />显示密码</label
          >
          <button
            v-if="!register"
            type="button"
            class="text-button"
            :disabled="busy"
            @click="beginRecovery"
          >
            忘记密码？
          </button>
        </div>
        <p v-if="register" class="hint">密码12–72字符，UTF-8编码不超过72字节。</p>
        <button class="primary" :disabled="busy">
          {{ register ? '注册账户' : '登录' + label(role) + '空间' }} →
        </button>
      </form>
      <button
        v-if="role === 'CUSTOMER'"
        class="text-button"
        :disabled="busy"
        @click="switchForm(!register)"
      >
        {{ register ? '已有账户？返回登录' : '还没有账户？立即注册' }}
      </button>
      <p v-else class="hint">员工和管理员账户由项目管理员分配权限。</p>
    </section>
  </main>
</template>
