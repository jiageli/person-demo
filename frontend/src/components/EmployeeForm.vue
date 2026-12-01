<script setup lang="ts">
import { nextTick, reactive, ref, watch } from 'vue'
import type { FormInstance, FormRules } from 'element-plus'
import type { Department, EmployeeDraft, EmployeePayload, EmployeeStatus } from '@/api/types'
import { employeeStatusLabel } from '@/utils/format'

interface Props {
  modelValue: EmployeeDraft
  departments: Department[]
  submitting?: boolean
  serverError?: string
  editing?: boolean
  status?: EmployeeStatus
}

const props = withDefaults(defineProps<Props>(), {
  submitting: false,
  serverError: '',
  editing: false,
  status: 'ACTIVE'
})

const emit = defineEmits<{
  submit: [payload: EmployeePayload]
  cancel: []
}>()

interface FormState {
  employeeNo: string
  name: string
  departmentId: number | undefined
  title: string
  email: string
  phone: string
  hiredOn: string
}

const formRef = ref<FormInstance>()
const form = reactive<FormState>({
  employeeNo: '',
  name: '',
  departmentId: undefined,
  title: '',
  email: '',
  phone: '',
  hiredOn: ''
})

function assignFromModel(model: EmployeeDraft): void {
  form.employeeNo = model.employeeNo
  form.name = model.name
  form.departmentId = model.departmentId
  form.title = model.title
  form.email = model.email
  form.phone = model.phone
  form.hiredOn = model.hiredOn
}

watch(
  () => props.modelValue,
  (value) => {
    assignFromModel(value)
    void nextTick(() => formRef.value?.clearValidate())
  },
  { immediate: true }
)

const rules: FormRules = {
  employeeNo: [
    { required: true, message: '请输入工号', trigger: 'blur' },
    {
      pattern: /^[A-Za-z0-9_-]{2,20}$/,
      message: '工号需为 2-20 位字母、数字、下划线或短横线',
      trigger: 'blur'
    }
  ],
  name: [
    { required: true, message: '请输入姓名', trigger: 'blur' },
    { max: 50, message: '姓名不能超过 50 个字符', trigger: 'blur' }
  ],
  departmentId: [{ required: true, message: '请选择部门', trigger: 'change' }],
  title: [{ max: 50, message: '职位不能超过 50 个字符', trigger: 'blur' }],
  email: [
    { required: true, message: '请输入邮箱', trigger: 'blur' },
    { type: 'email', message: '邮箱格式不正确', trigger: ['blur', 'change'] }
  ],
  phone: [
    {
      validator: (_rule, value, callback) => {
        if (!value) {
          callback()
          return
        }
        if (!/^[0-9+\- ]{6,20}$/.test(value)) {
          callback(new Error('电话需为 6-20 位数字、加号、短横线或空格'))
          return
        }
        callback()
      },
      trigger: 'blur'
    }
  ],
  hiredOn: [{ required: true, message: '请选择入职日期', trigger: 'change' }]
}

async function handleSubmit(): Promise<void> {
  if (props.submitting || !formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid || form.departmentId === undefined) return

  const payload: EmployeePayload = {
    employeeNo: form.employeeNo.trim(),
    name: form.name.trim(),
    departmentId: form.departmentId,
    title: form.title.trim() || undefined,
    email: form.email.trim().toLowerCase(),
    phone: form.phone.trim() || undefined,
    hiredOn: form.hiredOn,
    ...(props.editing && typeof props.modelValue.version === 'number'
      ? { version: props.modelValue.version }
      : {})
  }
  emit('submit', payload)
}
</script>

<template>
  <el-form
    ref="formRef"
    :model="form"
    :rules="rules"
    label-width="96px"
    class="employee-form"
    @submit.prevent="handleSubmit"
  >
    <el-alert
      v-if="serverError"
      :title="serverError"
      type="error"
      :closable="false"
      show-icon
      class="server-error"
    />

    <el-form-item label="工号" prop="employeeNo">
      <el-input
        v-model.trim="form.employeeNo"
        maxlength="20"
        show-word-limit
        placeholder="2-20 位字母、数字、_ 或 -"
        autocomplete="off"
      />
    </el-form-item>

    <el-form-item label="姓名" prop="name">
      <el-input v-model.trim="form.name" maxlength="50" placeholder="请输入姓名" />
    </el-form-item>

    <el-form-item label="部门" prop="departmentId">
      <el-select v-model="form.departmentId" placeholder="请选择部门" class="full-width">
        <el-option
          v-for="department in departments"
          :key="department.id"
          :label="department.name"
          :value="department.id"
        />
      </el-select>
    </el-form-item>

    <el-form-item label="职位" prop="title">
      <el-input v-model.trim="form.title" maxlength="50" placeholder="选填" />
    </el-form-item>

    <el-form-item label="邮箱" prop="email">
      <el-input
        v-model.trim="form.email"
        maxlength="100"
        placeholder="name@example.com"
        autocomplete="off"
      />
    </el-form-item>

    <el-form-item label="电话" prop="phone">
      <el-input v-model.trim="form.phone" maxlength="20" placeholder="选填" />
    </el-form-item>

    <el-form-item label="入职日期" prop="hiredOn">
      <el-date-picker
        v-model="form.hiredOn"
        type="date"
        value-format="YYYY-MM-DD"
        format="YYYY-MM-DD"
        placeholder="请选择入职日期"
        :clearable="false"
        class="full-width"
      />
    </el-form-item>

    <el-form-item label="状态">
      <el-tag :type="status === 'LEFT' ? 'info' : 'success'">
        {{ employeeStatusLabel(status) }}
      </el-tag>
      <span class="field-hint">状态由系统维护，不能在此修改</span>
    </el-form-item>

    <el-form-item v-if="editing && typeof modelValue.version === 'number'" label="版本">
      <span class="field-hint">v{{ modelValue.version }}（保存时携带，冲突将提示）</span>
    </el-form-item>

    <div class="form-actions">
      <el-button :disabled="submitting" @click="emit('cancel')">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="handleSubmit">保存</el-button>
    </div>
  </el-form>
</template>

<style scoped>
.employee-form {
  padding: 4px 8px 24px;
}
.server-error {
  margin-bottom: 16px;
}
.full-width {
  width: 100%;
}
.field-hint {
  margin-left: 8px;
  color: #909399;
  font-size: 12px;
}
.form-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 24px;
  padding-top: 16px;
  border-top: 1px solid #ebeef5;
}
</style>
