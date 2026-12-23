<script setup lang="ts">
import ActionDialog from '@/components/ActionDialog.vue'
import { computed, onMounted, ref } from 'vue'
import { managementApi } from '@/api/services'
import type { User, Page, Role } from '@/api/types'
import { useAuth } from '@/stores/auth'
import { useTask } from '@/composables/useTask'
import { label } from '@/shared/format'
import TaskNotice from '@/components/TaskNotice.vue'
import PageNav from '@/components/PageNav.vue'
const search = ref('')
const accounts = computed(() =>
  data.value.items.filter((user) =>
    [user.email, user.displayName, label(user.role), user.id].some((value) =>
      String(value).toLowerCase().includes(search.value.trim().toLowerCase()),
    ),
  ),
)
const data = ref<Page<User>>({ items: [], page: 0, size: 20, total: 0 }),
  selected = ref<User | null>(null),
  nextRole = ref<Role>('CUSTOMER'),
  auth = useAuth()
const { busy, error, success, run } = useTask()
async function load(page = data.value.page) {
  data.value = await managementApi.users(page)
}
onMounted(() => run(() => load()))

function saveRole() {
  void run(async () => {
    await managementApi.role(selected.value!.id, nextRole.value)
    selected.value = null
    await load()
  }, '角色已更新。该用户需使用对应登录入口。')
}

function selectUser(user: User) {
  selected.value = user
  nextRole.value = user.role
}
</script>
<template>
  <div class="page-heading">
    <div>
      <div class="eyebrow">ACCOUNTS & ACCESS</div>
      <h1>账户与角色</h1>
      <p>公开注册始终创建顾客。权限变更会影响该账户后续请求。</p>
    </div>
  </div>
  <TaskNotice v-if="!selected" :busy="busy" :error="error" :success="success" />
  <section class="panel">
    <div class="row spread local-search">
      <h3>账户目录 · {{ data.total }}</h3>
      <input
        type="search"
        aria-label="检索本页账户"
        placeholder="本页搜索姓名、邮箱、角色或编号"
        v-model="search"
      />
    </div>
    <p v-if="!accounts.length && !busy" class="empty">本页暂无匹配账户。</p>
    <div v-else class="table-wrap">
      <table>
        <thead>
          <tr>
            <th>编号</th>
            <th>姓名</th>
            <th>邮箱</th>
            <th>角色</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="user in accounts" :key="user.id">
            <td>{{ user.id }}</td>
            <td>
              <div class="row">
                <span class="avatar">{{ user.displayName.slice(0, 1) }}</span
                >{{ user.displayName }}
              </div>
            </td>
            <td>{{ user.email }}</td>
            <td>
              <span class="pill" :data-status="user.role">{{ label(user.role) }}</span>
            </td>
            <td>
              <button :disabled="busy || user.id === auth.user?.id" @click="selectUser(user)">
                调整权限
              </button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
    <PageNav
      :page="data.page"
      :count="data.items.length"
      :total="data.total"
      :busy="busy"
      @change="(p) => run(() => load(p))"
    />
  </section>
  <ActionDialog
    v-if="selected"
    title="调整账户权限"
    :busy="busy"
    :error="error"
    @dismiss="selected = null"
    ><form @submit.prevent="saveRole">
      <h3>调整 {{ selected.displayName }} 的角色</h3>
      <p>{{ selected.email }} · 当前{{ label(selected.role) }}</p>
      <label
        >新角色<select v-model="nextRole">
          <option v-for="role in ['CUSTOMER', 'STAFF', 'ADMIN']" :key="role" :value="role">
            {{ label(role) }}
          </option>
        </select></label
      >
      <div class="row">
        <button class="primary" :disabled="busy || nextRole === selected.role">确认变更</button
        ><button type="button" :disabled="busy" @click="selected = null">取消</button>
      </div>
    </form></ActionDialog
  >
</template>
