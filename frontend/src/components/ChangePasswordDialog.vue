<script setup lang="ts">
import { computed, nextTick, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { changePassword } from '@/api/me'
import { normalizeApiError } from '@/api/errors'
import { PASSWORD_MESSAGE, PASSWORD_PATTERN } from '@/utils/password'

interface Props {
  modelValue: boolean
  forced?: boolean
}

const props = withDefaults(defineProps<Props>(), {
  forced: false
})

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  changed: []
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value)
})

const formRef = ref<FormInstance>()
const form = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})
const submitting = ref(false)
const errorMessage = ref('')

const rules: FormRules = {
  oldPassword: [{ required: true, message: '请输入旧密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { pattern: PASSWORD_PATTERN, message: PASSWORD_MESSAGE, trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value !== form.newPassword) {
          callback(new Error('两次输入的密码不一致'))
          return
        }
        callback()
      },
      trigger: 'blur'
    }
  ]
}

watch(
  () => props.modelValue,
  async (open) => {
    if (!open) return
    form.oldPassword = ''
    form.newPassword = ''
    form.confirmPassword = ''
    errorMessage.value = ''
    await nextTick()
    formRef.value?.clearValidate()
  }
)

function handleBeforeClose(done: () => void): void {
  if (props.forced || submitting.value) return
  done()
}

async function handleSubmit(): Promise<void> {
  if (submitting.value || !formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  errorMessage.value = ''
  try {
    await changePassword({
      oldPassword: form.oldPassword,
      newPassword: form.newPassword
    })
    ElMessage.success('密码修改成功，请重新登录')
    emit('changed')
  } catch (error) {
    const normalized = normalizeApiError(error)
    errorMessage.value =
      normalized.code === 'OLD_PASSWORD_MISMATCH' ? '旧密码不正确' : normalized.message
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <el-dialog
    v-model="visible"
    :title="forced ? '首次登录请修改密码' : '修改密码'"
    width="420px"
    :show-close="!forced"
    :close-on-click-modal="false"
    :close-on-press-escape="!forced"
    :before-close="handleBeforeClose"
    destroy-on-close
  >
    <el-alert
      v-if="forced"
      title="当前为初始密码，修改后才能继续使用系统。"
      type="warning"
      :closable="false"
      show-icon
      class="forced-notice"
    />
    <el-alert
      v-if="errorMessage"
      :title="errorMessage"
      type="error"
      :closable="false"
      show-icon
      class="form-error"
    />

    <el-form
      ref="formRef"
      :model="form"
      :rules="rules"
      label-width="88px"
      @submit.prevent="handleSubmit"
    >
      <el-form-item label="旧密码" prop="oldPassword">
        <el-input
          v-model="form.oldPassword"
          type="password"
          show-password
          autocomplete="current-password"
          placeholder="请输入旧密码"
        />
      </el-form-item>
      <el-form-item label="新密码" prop="newPassword">
        <el-input
          v-model="form.newPassword"
          type="password"
          show-password
          autocomplete="new-password"
          placeholder="8-64 位，含字母和数字"
        />
      </el-form-item>
      <el-form-item label="确认密码" prop="confirmPassword">
        <el-input
          v-model="form.confirmPassword"
          type="password"
          show-password
          autocomplete="new-password"
          placeholder="请再次输入新密码"
        />
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button v-if="!forced" :disabled="submitting" @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="handleSubmit"> 确认修改 </el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.forced-notice,
.form-error {
  margin-bottom: 16px;
}
</style>
