<script setup lang="ts">
import { computed, nextTick, onUnmounted, ref } from 'vue'
import { authApi } from '@/api/services'
import { useTask } from '@/composables/useTask'
import TaskNotice from './TaskNotice.vue'

const email = defineModel<string>('email', { required: true })
const emit = defineEmits<{ back: [changed: boolean] }>()
const { busy, error, run } = useTask()
const sentTo = ref('')
const code = ref('')
const password = ref('')
const repeat = ref('')
const codeInput = ref<HTMLInputElement>()
const seconds = ref(0)
const tooLong = computed(() => new TextEncoder().encode(password.value).length > 72)
let timer: ReturnType<typeof setInterval> | undefined

function requestCode() {
  if (busy.value || seconds.value) return
  void run(async () => {
    email.value = email.value.trim()
    await authApi.requestPasswordReset(email.value)
    sentTo.value = email.value
    code.value = ''
    const until = Date.now() + 60000
    seconds.value = 60
    timer = setInterval(() => {
      seconds.value = Math.max(0, Math.ceil((until - Date.now()) / 1000))
      if (!seconds.value) clearInterval(timer)
    }, 1000)
    await nextTick()
    codeInput.value?.focus()
  })
}

function confirm() {
  if (password.value !== repeat.value || tooLong.value) return
  void run(async () => {
    await authApi.resetPassword(sentTo.value, code.value, password.value)
    emit('back', true)
  })
}

function changeEmail() {
  sentTo.value = ''
  code.value = password.value = repeat.value = error.value = ''
  clearInterval(timer)
  seconds.value = 0
}
onUnmounted(() => clearInterval(timer))
</script>
<template>
  <section class="login-form">
    <div class="kicker">ACCOUNT RECOVERY　{{ sentTo ? '02' : '01' }} / 02</div>
    <h2>{{ sentTo ? '设置新登录密码' : '找回登录密码' }}</h2>
    <p v-if="!sentTo" class="muted">
      请输入注册邮箱。我们将向可收信的账户发送一次性验证码，支付 PIN 保持不变。
    </p>
    <template v-else>
      <p>
        若该账户可收信，请查收 <strong>{{ sentTo }}</strong> 的验证邮件。验证码 10 分钟内有效。
      </p>
      <button class="text-button" :disabled="busy" @click="changeEmail">修改邮箱</button>
    </template>
    <TaskNotice :busy="busy" :error="error" />
    <form v-if="!sentTo" @submit.prevent="requestCode">
      <label
        >注册邮箱<input
          v-model="email"
          type="email"
          autocomplete="username"
          required
          maxlength="254"
          :readonly="busy"
      /></label>
      <button class="primary" :disabled="busy">发送验证码</button>
    </form>
    <form v-else @submit.prevent="confirm">
      <fieldset :disabled="busy">
        <label
          >邮箱验证码<input
            ref="codeInput"
            v-model.trim="code"
            autocomplete="one-time-code"
            required
            maxlength="8"
            inputmode="numeric"
            pattern="[0-9]{8}"
            placeholder="输入 8 位数字"
        /></label>
        <button type="button" :disabled="seconds > 0" @click="requestCode">
          {{ seconds ? seconds + ' 秒后可重发' : '重新发送验证码' }}
        </button>
        <label
          >新登录密码<input
            v-model="password"
            required
            type="password"
            minlength="12"
            maxlength="72"
            autocomplete="new-password"
        /></label>
        <small :class="{ invalid: tooLong }">12–72 个字符，UTF-8 编码不超过 72 字节。</small>
        <label
          >确认新密码<input
            v-model="repeat"
            required
            type="password"
            minlength="12"
            maxlength="72"
            autocomplete="new-password"
        /></label>
        <small v-if="repeat && password !== repeat" class="invalid" role="alert"
          >两次输入的密码不一致。</small
        >
        <button class="primary" :disabled="tooLong || !password.trim() || password !== repeat">
          确认重置密码
        </button>
      </fieldset>
    </form>
    <details v-if="sentTo">
      <summary>没有收到验证码？</summary>
      <p>
        请核对邮箱并检查垃圾邮件。每分钟可发送一次，每小时最多 5
        次。演示环境仅向已获准的邮箱发信，其他账户请联系管理员。
      </p>
    </details>
    <button class="text-button" :disabled="busy" @click="emit('back', false)">← 返回登录</button>
  </section>
</template>
<style scoped>
.login-form {
  overflow-wrap: anywhere;
}
.invalid {
  color: #9f3126;
}
details {
  margin: 8px 0 16px;
}
input[autocomplete='one-time-code'] {
  letter-spacing: 0.16em;
  font-variant-numeric: tabular-nums;
}
</style>
