<script setup lang="ts">
import { ref, onMounted } from 'vue'
const pin = defineModel<string>({ required: true })
defineProps<{ busy?: boolean }>()
const input = ref<HTMLInputElement>()
onMounted(() => input.value?.focus())
function digit(n: number) {
  if (pin.value.length < 6) pin.value += n
}
function filter(event: Event) {
  const field = event.target as HTMLInputElement
  field.value = field.value.replace(/[^0-9]/g, '').slice(0, 6)
  pin.value = field.value
}
</script>
<template>
  <div class="pin-control">
    <label class="pin-label"
      >6位支付密码
      <span class="pin-box">
        <input
          ref="input"
          type="password"
          inputmode="numeric"
          :value="pin"
          @input="filter"
          pattern="[0-9]{6}"
          required
          maxlength="6"
          :disabled="busy"
          autocomplete="off"
        />
        <span v-for="i in 6" :key="i" aria-hidden="true" :class="{ next: i === pin.length + 1 }">{{
          i <= pin.length ? '●' : ''
        }}</span>
      </span></label
    >
    <div class="number-pad" role="group" aria-label="支付数字键盘">
      <button v-for="n in 9" type="button" :key="n" :disabled="busy" @click="digit(n)">
        {{ n }}
      </button>
      <button type="button" :disabled="busy || !pin" @click="pin = ''">清空</button>
      <button type="button" :disabled="busy" @click="digit(0)">0</button>
      <button type="button" :disabled="busy || !pin" @click="pin = pin.slice(0, -1)">退格</button>
    </div>
  </div>
</template>
<style scoped>
.pin-box,
.number-pad {
  display: grid;
  gap: 7px;
}
.pin-box {
  position: relative;
  grid-template-columns: repeat(6, 1fr);
  margin: 3px 0 8px;
}
.pin-box input {
  position: absolute;
  inset: 0;
  height: 100%;
  opacity: 0;
  cursor: text;
}
.pin-box:focus-within {
  outline: 2px solid var(--accent);
  outline-offset: 3px;
  border-radius: 8px;
}
.pin-box span {
  height: 43px;
  border: 1px solid var(--border);
  border-radius: 7px;
  display: grid;
  place-items: center;
}
.pin-box .next {
  background: #eef6f3;
}
.number-pad {
  grid-template-columns: repeat(3, 1fr);
  margin-top: 10px;
}
.number-pad button {
  padding: 6px;
  font-size: 19px;
  font-variant-numeric: tabular-nums;
  background: #f4f7f6;
  border: 1px solid transparent;
}
.number-pad button:hover {
  border-color: var(--accent);
}
.number-pad button:nth-child(10),
.number-pad button:last-child {
  font-size: 14px;
}
</style>
