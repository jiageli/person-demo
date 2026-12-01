<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type {
  Department,
  Employee,
  EmployeeDraft,
  EmployeePayload,
  EmployeeStatus
} from '@/api/types'
import {
  createEmployee,
  deleteEmployee,
  exportEmployeesCsv,
  getEmployees,
  restoreEmployee,
  updateEmployee
} from '@/api/employees'
import { getDepartments } from '@/api/departments'
import { normalizeApiError, shouldToastError } from '@/api/errors'
import { useAuthStore } from '@/stores/auth'
import { PERMISSIONS, hasPermission } from '@/utils/permission'
import {
  DEFAULT_PAGE_SIZE,
  MAX_PAGE_SIZE,
  buildEmployeeExportParams,
  buildEmployeeListParams
} from '@/utils/employeeQuery'
import { employeeStatusLabel, fileDateStamp } from '@/utils/format'

interface FilterState {
  keyword: string
  departmentId: number | undefined
  status: EmployeeStatus
}

const auth = useAuthStore()

const filters = reactive<FilterState>({
  keyword: '',
  departmentId: undefined,
  status: 'ACTIVE'
})

const departments = ref<Department[]>([])
const rows = ref<Employee[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(DEFAULT_PAGE_SIZE)
const loading = ref(false)
const exporting = ref(false)
const listError = ref('')

const drawerVisible = ref(false)
const editingId = ref<number | null>(null)
const editingStatus = ref<EmployeeStatus>('ACTIVE')
const draft = ref<EmployeeDraft>(emptyDraft())
const submitting = ref(false)
const formError = ref('')

const canWrite = computed(() => hasPermission(auth.permissions, PERMISSIONS.EMPLOYEE_WRITE))
const canDelete = computed(() => hasPermission(auth.permissions, PERMISSIONS.EMPLOYEE_DELETE))
const canRestore = computed(() => hasPermission(auth.permissions, PERMISSIONS.EMPLOYEE_RESTORE))
const showStatusFilter = computed(() => canDelete.value)
const showActions = computed(() => canWrite.value || canDelete.value || canRestore.value)
const drawerTitle = computed(() => (editingId.value === null ? '新增员工' : '编辑员工'))

function emptyDraft(): EmployeeDraft {
  return {
    employeeNo: '',
    name: '',
    departmentId: defaultDepartmentId(),
    title: '',
    email: '',
    phone: '',
    hiredOn: ''
  }
}

function defaultDepartmentId(): number | undefined {
  if (typeof auth.departmentId === 'number') return auth.departmentId
  if (auth.roles.includes('MANAGER') && rows.value.length > 0) {
    return rows.value[0].departmentId
  }
  return undefined
}

function notifyError(error: unknown): void {
  const normalized = normalizeApiError(error)
  if (shouldToastError(normalized)) {
    ElMessage.error(normalized.message)
  }
}

function departmentNameOf(row: Employee): string {
  if (row.departmentName) return row.departmentName
  const match = departments.value.find((department) => department.id === row.departmentId)
  return match ? match.name : String(row.departmentId)
}

async function loadDepartments(): Promise<void> {
  try {
    departments.value = await getDepartments()
  } catch (error) {
    notifyError(error)
  }
}

async function loadEmployees(): Promise<void> {
  loading.value = true
  listError.value = ''
  try {
    const result = await getEmployees(buildEmployeeListParams(filters, page.value, size.value))
    rows.value = result.items
    total.value = result.total
    if (rows.value.length === 0 && result.total > 0 && page.value > 1) {
      const lastPage = Math.max(1, Math.ceil(result.total / size.value))
      if (lastPage !== page.value) {
        page.value = lastPage
        await loadEmployees()
      }
      return
    }
  } catch (error) {
    const normalized = normalizeApiError(error)
    listError.value = normalized.message
    rows.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  page.value = 1
  void loadEmployees()
}

function handleReset(): void {
  filters.keyword = ''
  filters.departmentId = undefined
  filters.status = 'ACTIVE'
  page.value = 1
  void loadEmployees()
}

function handlePageChange(value: number): void {
  page.value = value
  void loadEmployees()
}

function handleSizeChange(value: number): void {
  size.value = Math.min(MAX_PAGE_SIZE, Math.max(1, value))
  page.value = 1
  void loadEmployees()
}

function openCreate(): void {
  editingId.value = null
  editingStatus.value = 'ACTIVE'
  formError.value = ''
  draft.value = emptyDraft()
  drawerVisible.value = true
}

function openEdit(row: Employee): void {
  editingId.value = row.id
  editingStatus.value = row.status
  formError.value = ''
  draft.value = {
    employeeNo: row.employeeNo,
    name: row.name,
    departmentId: row.departmentId,
    title: row.title ?? '',
    email: row.email,
    phone: row.phone ?? '',
    hiredOn: row.hiredOn,
    version: row.version
  }
  drawerVisible.value = true
}

function handleDrawerClose(done: () => void): void {
  if (submitting.value) return
  done()
}

async function handleSubmit(payload: EmployeePayload): Promise<void> {
  submitting.value = true
  formError.value = ''
  try {
    if (editingId.value === null) {
      await createEmployee(payload)
      ElMessage.success('员工已创建')
    } else {
      await updateEmployee(editingId.value, payload)
      ElMessage.success('员工信息已更新')
    }
    drawerVisible.value = false
    await loadEmployees()
  } catch (error) {
    const normalized = normalizeApiError(error)
    formError.value =
      normalized.code === 'OPTIMISTIC_LOCK_CONFLICT'
        ? '该员工已被他人修改，请关闭抽屉后重新打开再保存'
        : normalized.message
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row: Employee): Promise<void> {
  const confirmed = await ElMessageBox.confirm(
    `确认删除员工「${row.name}」？删除后状态变为离职，仅 ADMIN 可恢复。`,
    '删除确认',
    {
      type: 'warning',
      confirmButtonText: '确认删除',
      cancelButtonText: '取消'
    }
  )
    .then(() => true)
    .catch(() => false)
  if (!confirmed) return

  try {
    await deleteEmployee(row.id)
    ElMessage.success('员工已标记为离职')
    if (rows.value.length === 1 && page.value > 1) {
      page.value -= 1
    }
    await loadEmployees()
  } catch (error) {
    notifyError(error)
  }
}

async function handleRestore(row: Employee): Promise<void> {
  const confirmed = await ElMessageBox.confirm(
    `确认恢复员工「${row.name}」？恢复后状态变为在职。`,
    '恢复确认',
    {
      type: 'warning',
      confirmButtonText: '确认恢复',
      cancelButtonText: '取消'
    }
  )
    .then(() => true)
    .catch(() => false)
  if (!confirmed) return

  try {
    await restoreEmployee(row.id)
    ElMessage.success('员工已恢复')
    if (rows.value.length === 1 && page.value > 1) {
      page.value -= 1
    }
    await loadEmployees()
  } catch (error) {
    notifyError(error)
  }
}

async function handleExport(): Promise<void> {
  if (exporting.value) return
  exporting.value = true
  try {
    const blob = await exportEmployeesCsv(buildEmployeeExportParams(filters))
    if (!blob || blob.size === 0) {
      ElMessage.warning('没有可导出的数据')
      return
    }
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = `employees-${fileDateStamp()}.csv`
    document.body.appendChild(link)
    link.click()
    link.remove()
    URL.revokeObjectURL(url)
    ElMessage.success('导出已开始')
  } catch (error) {
    notifyError(error)
  } finally {
    exporting.value = false
  }
}

onMounted(() => {
  void Promise.all([loadDepartments(), loadEmployees()])
})
</script>

<template>
  <section class="employee-page">
    <div class="page-header">
      <div>
        <h2>员工管理</h2>
        <p class="subtitle">数据范围与操作权限由后端鉴权，界面按权限点隐藏入口</p>
      </div>
      <div class="header-actions">
        <el-button
          v-permission="PERMISSIONS.EMPLOYEE_EXPORT"
          :loading="exporting"
          title="导出当前筛选范围内的在职员工（CSV）"
          @click="handleExport"
        >
          导出 CSV
        </el-button>
        <el-button v-permission="PERMISSIONS.EMPLOYEE_WRITE" type="primary" @click="openCreate">
          新增员工
        </el-button>
      </div>
    </div>

    <el-card shadow="never" class="content-card">
      <el-form :inline="true" class="filters" @submit.prevent="handleSearch">
        <el-form-item label="关键字">
          <el-input
            v-model="filters.keyword"
            clearable
            maxlength="50"
            placeholder="工号 / 姓名 / 邮箱 / 电话"
            class="keyword-input"
            @keyup.enter="handleSearch"
          />
        </el-form-item>
        <el-form-item label="部门">
          <el-select
            v-model="filters.departmentId"
            clearable
            placeholder="全部部门"
            class="department-select"
          >
            <el-option
              v-for="department in departments"
              :key="department.id"
              :label="department.name"
              :value="department.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item v-if="showStatusFilter" label="状态">
          <el-select v-model="filters.status" class="status-select">
            <el-option label="在职" value="ACTIVE" />
            <el-option label="离职" value="LEFT" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="handleSearch">查询</el-button>
          <el-button @click="handleReset">重置</el-button>
        </el-form-item>
      </el-form>

      <el-alert
        v-if="listError"
        :title="listError"
        type="error"
        :closable="false"
        show-icon
        class="list-error"
      >
        <template #default>
          <el-button link type="primary" @click="loadEmployees">重试</el-button>
        </template>
      </el-alert>

      <el-table
        v-loading="loading"
        :data="rows"
        row-key="id"
        border
        stripe
        empty-text="暂无员工数据"
        class="employee-table"
      >
        <el-table-column prop="employeeNo" label="工号" width="120" fixed />
        <el-table-column prop="name" label="姓名" width="110" />
        <el-table-column label="部门" width="120">
          <template #default="{ row }">{{ departmentNameOf(row) }}</template>
        </el-table-column>
        <el-table-column prop="title" label="职位" width="140">
          <template #default="{ row }">{{ row.title || '-' }}</template>
        </el-table-column>
        <el-table-column prop="email" label="邮箱" min-width="200" show-overflow-tooltip />
        <el-table-column prop="phone" label="电话" width="140">
          <template #default="{ row }">{{ row.phone || '-' }}</template>
        </el-table-column>
        <el-table-column prop="hiredOn" label="入职日期" width="120" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'">
              {{ employeeStatusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="showActions" label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="row.status === 'ACTIVE'"
              v-permission="PERMISSIONS.EMPLOYEE_WRITE"
              link
              type="primary"
              @click="openEdit(row)"
            >
              编辑
            </el-button>
            <el-button
              v-if="row.status === 'ACTIVE'"
              v-permission="PERMISSIONS.EMPLOYEE_DELETE"
              link
              type="danger"
              @click="handleDelete(row)"
            >
              删除
            </el-button>
            <el-button
              v-if="row.status === 'LEFT'"
              v-permission="PERMISSIONS.EMPLOYEE_RESTORE"
              link
              type="success"
              @click="handleRestore(row)"
            >
              恢复
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination-row">
        <el-pagination
          :current-page="page"
          :page-size="size"
          :page-sizes="[10, 20, 50, 100]"
          :total="total"
          background
          layout="total, sizes, prev, pager, next, jumper"
          @current-change="handlePageChange"
          @size-change="handleSizeChange"
        />
      </div>
    </el-card>

    <el-drawer
      v-model="drawerVisible"
      :title="drawerTitle"
      size="520px"
      :close-on-click-modal="false"
      :before-close="handleDrawerClose"
      destroy-on-close
    >
      <EmployeeForm
        :model-value="draft"
        :departments="departments"
        :submitting="submitting"
        :server-error="formError"
        :editing="editingId !== null"
        :status="editingStatus"
        @submit="handleSubmit"
        @cancel="drawerVisible = false"
      />
    </el-drawer>
  </section>
</template>

<style scoped>
.employee-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.page-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}
.page-header h2 {
  margin: 0;
  font-size: 22px;
  color: #303133;
}
.subtitle {
  margin: 6px 0 0;
  color: #909399;
  font-size: 13px;
}
.header-actions {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.content-card {
  border-radius: 8px;
}
.filters {
  margin-bottom: 4px;
}
.keyword-input {
  width: 240px;
}
.department-select {
  width: 160px;
}
.status-select {
  width: 100px;
}
.list-error {
  margin-bottom: 12px;
}
.employee-table {
  width: 100%;
}
.pagination-row {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
  overflow-x: auto;
}
@media (max-width: 768px) {
  .page-header {
    flex-direction: column;
  }
  .keyword-input,
  .department-select {
    width: 100%;
  }
  .filters :deep(.el-form-item) {
    width: 100%;
    margin-right: 0;
  }
}
</style>
