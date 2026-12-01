<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { RouterView, useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { PERMISSIONS, hasPermission } from '@/utils/permission'
import ChangePasswordDialog from '@/components/ChangePasswordDialog.vue'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const showShell = computed(() => auth.isAuthenticated && route.name !== 'login')
const canAudit = computed(() => hasPermission(auth.permissions, PERMISSIONS.AUDIT_READ))
const passwordDialogVisible = ref(false)

watch(
  () => auth.mustChangePassword,
  (mustChange) => {
    if (mustChange) passwordDialogVisible.value = true
  },
  { immediate: true }
)

function handleCommand(command: string): void {
  if (command === 'password') {
    passwordDialogVisible.value = true
    return
  }
  if (command === 'logout') {
    void handleLogout()
  }
}

async function handleLogout(): Promise<void> {
  await auth.logout()
  await router.replace({ name: 'login' })
}

async function handlePasswordChanged(): Promise<void> {
  passwordDialogVisible.value = false
  await auth.logout()
  await router.replace({ name: 'login', query: { passwordChanged: '1' } })
}
</script>

<template>
  <div v-if="!showShell" class="app-plain">
    <RouterView />
  </div>
  <el-container v-else class="app-shell">
    <el-header class="app-header">
      <div class="brand">人员管理系统</div>
      <nav class="app-nav">
        <RouterLink to="/employees" class="nav-link" active-class="is-active">
          员工管理
        </RouterLink>
        <RouterLink v-if="canAudit" to="/audit" class="nav-link" active-class="is-active">
          审计日志
        </RouterLink>
      </nav>
      <div class="user-area">
        <span class="user-name">{{ auth.user?.displayName || auth.user?.username || '' }}</span>
        <el-tag v-if="auth.roles.length" size="small" type="info">{{
          auth.roles.join(' / ')
        }}</el-tag>
        <el-dropdown trigger="click" @command="handleCommand">
          <el-button text class="account-button">账号 ▾</el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="password">修改密码</el-dropdown-item>
              <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </el-header>
    <el-main class="app-main">
      <RouterView />
    </el-main>
  </el-container>

  <ChangePasswordDialog
    v-model="passwordDialogVisible"
    :forced="auth.mustChangePassword"
    @changed="handlePasswordChanged"
  />
</template>

<style scoped>
.app-plain {
  min-height: 100vh;
}
.app-shell {
  min-height: 100vh;
}
.app-header {
  display: flex;
  align-items: center;
  gap: 24px;
  height: 60px;
  padding: 0 24px;
  background: #ffffff;
  border-bottom: 1px solid #e4e7ed;
  box-shadow: 0 2px 8px rgba(31, 45, 61, 0.06);
}
.brand {
  font-size: 17px;
  font-weight: 700;
  color: #1f2d3d;
  white-space: nowrap;
}
.app-nav {
  display: flex;
  align-items: center;
  gap: 4px;
  flex: 1;
  min-width: 0;
}
.nav-link {
  padding: 8px 14px;
  border-radius: 6px;
  color: #606266;
  font-size: 14px;
  text-decoration: none;
  white-space: nowrap;
}
.nav-link:hover {
  background: #f5f7fa;
  color: #409eff;
}
.nav-link.is-active {
  background: #ecf5ff;
  color: #409eff;
  font-weight: 600;
}
.user-area {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}
.user-name {
  max-width: 160px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: #303133;
  font-size: 14px;
}
.account-button {
  color: #606266;
}
.app-main {
  padding: 20px 24px 32px;
  background: #f5f7fa;
}
@media (max-width: 768px) {
  .app-header {
    flex-wrap: wrap;
    height: auto;
    padding: 10px 16px;
    gap: 10px;
  }
  .app-main {
    padding: 16px;
  }
  .user-name {
    max-width: 100px;
  }
}
</style>
