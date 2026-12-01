<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { normalizeApiError } from '@/api/errors'
import { useAuthStore } from '@/stores/auth'
import { safeRedirect } from '@/utils/redirect'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const formRef = ref<FormInstance>()
const form = reactive({
  username: '',
  password: ''
})
const loading = ref(false)
const errorMessage = ref('')
const passwordChanged = ref(route.query.passwordChanged === '1')

const rules: FormRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { max: 50, message: '用户名过长', trigger: 'blur' }
  ],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

async function handleSubmit(): Promise<void> {
  if (loading.value) return
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return

  loading.value = true
  errorMessage.value = ''
  passwordChanged.value = false
  try {
    await auth.login({
      username: form.username.trim(),
      password: form.password
    })
    await router.replace(safeRedirect(route.query.redirect))
  } catch (error) {
    const normalized = normalizeApiError(error)
    if (normalized.status === 429 || normalized.code === 'RATE_LIMITED') {
      errorMessage.value = '登录失败次数过多，请 15 分钟后再试'
    } else if (normalized.status === 401) {
      errorMessage.value = normalized.message || '用户名或密码错误'
    } else {
      errorMessage.value = normalized.message
    }
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  if (passwordChanged.value) {
    ElMessage.success('密码已修改，请使用新密码重新登录')
  }
})
</script>

<template>
  <div class="login-page">
    <div class="login-card">
      <div class="brand-block">
        <div class="brand-mark">HR</div>
        <h1>人员管理系统</h1>
        <p>内网 HR 工作台</p>
      </div>

      <el-alert
        v-if="passwordChanged"
        title="密码已修改，请使用新密码重新登录"
        type="success"
        :closable="false"
        show-icon
        class="login-alert"
      />
      <el-alert
        v-if="errorMessage"
        :title="errorMessage"
        type="error"
        :closable="false"
        show-icon
        class="login-alert"
      />

      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        class="login-form"
        @submit.prevent="handleSubmit"
      >
        <el-form-item label="用户名" prop="username">
          <el-input
            v-model.trim="form.username"
            size="large"
            maxlength="50"
            placeholder="请输入用户名"
            autocomplete="username"
            clearable
          />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            size="large"
            maxlength="64"
            placeholder="请输入密码"
            autocomplete="current-password"
            show-password
            @keyup.enter="handleSubmit"
          />
        </el-form-item>
        <el-button
          type="primary"
          size="large"
          class="submit-button"
          :loading="loading"
          @click="handleSubmit"
        >
          登录
        </el-button>
      </el-form>

      <p class="login-hint">账号由管理员分配，忘记密码请联系 ADMIN。</p>
    </div>
  </div>
</template>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background: radial-gradient(circle at 20% 15%, rgba(64, 158, 255, 0.22), transparent 42%),
    linear-gradient(145deg, #0f2b46 0%, #173f63 55%, #1f5d8a 100%);
}
.login-card {
  width: 100%;
  max-width: 420px;
  padding: 40px 36px 28px;
  border-radius: 14px;
  background: #ffffff;
  box-shadow: 0 24px 64px rgba(5, 26, 45, 0.34);
}
.brand-block {
  text-align: center;
  margin-bottom: 24px;
}
.brand-mark {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 54px;
  height: 54px;
  margin-bottom: 12px;
  border-radius: 14px;
  background: linear-gradient(135deg, #409eff, #1f5d8a);
  color: #ffffff;
  font-size: 20px;
  font-weight: 700;
  letter-spacing: 1px;
}
.brand-block h1 {
  margin: 0;
  font-size: 24px;
  color: #1f2d3d;
}
.brand-block p {
  margin: 8px 0 0;
  color: #909399;
  font-size: 13px;
}
.login-alert {
  margin-bottom: 16px;
}
.login-form :deep(.el-form-item__label) {
  color: #606266;
}
.submit-button {
  width: 100%;
  margin-top: 8px;
}
.login-hint {
  margin: 22px 0 0;
  text-align: center;
  color: #a8abb2;
  font-size: 12px;
}
</style>
