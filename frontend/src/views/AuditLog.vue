<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import type { AuditLog } from '@/api/types'
import { getAuditLogs } from '@/api/audit'
import { normalizeApiError } from '@/api/errors'
import { DEFAULT_PAGE_SIZE, MAX_PAGE_SIZE } from '@/utils/employeeQuery'
import { buildAuditQuery } from '@/utils/auditQuery'
import { displayTarget, formatDateTime } from '@/utils/format'

interface AuditFilterState {
  actor: string
  targetType: string
  targetId: string
  action: string
}

const filters = reactive<AuditFilterState>({
  actor: '',
  targetType: '',
  targetId: '',
  action: ''
})
const timeRange = ref<[string, string] | undefined>(undefined)

const rows = ref<AuditLog[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(DEFAULT_PAGE_SIZE)
const loading = ref(false)
const listError = ref('')

const actionOptions = ['CREATE', 'UPDATE', 'DELETE', 'RESTORE', 'EXPORT', 'UPDATE_ROLE']
const targetTypeOptions = ['EMPLOYEE', 'USER']

type TagType = 'success' | 'warning' | 'info' | 'danger'

function actionTagType(action: string): TagType {
  switch (action) {
    case 'CREATE':
      return 'success'
    case 'DELETE':
      return 'danger'
    case 'RESTORE':
      return 'success'
    case 'EXPORT':
      return 'warning'
    case 'UPDATE_ROLE':
      return 'warning'
    default:
      return 'info'
  }
}

async function loadLogs(): Promise<void> {
  if (filters.targetId.trim() && !/^\d+$/.test(filters.targetId.trim())) {
    ElMessage.warning('对象 ID 必须为数字')
    return
  }
  loading.value = true
  listError.value = ''
  try {
    const query = buildAuditQuery(
      {
        ...filters,
        startTime: timeRange.value?.[0] ?? '',
        endTime: timeRange.value?.[1] ?? ''
      },
      page.value,
      size.value
    )
    const result = await getAuditLogs(query)
    rows.value = result.items
    total.value = result.total
    if (rows.value.length === 0 && result.total > 0 && page.value > 1) {
      const lastPage = Math.max(1, Math.ceil(result.total / size.value))
      if (lastPage !== page.value) {
        page.value = lastPage
        await loadLogs()
      }
    }
  } catch (error) {
    const normalized = normalizeApiError(error)
    listError.value = normalized.message
    rows.value = []
    total.value = 0
    if (normalized.status !== 401 && normalized.status !== 403) {
      ElMessage.error(normalized.message)
    }
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  page.value = 1
  void loadLogs()
}

function handleReset(): void {
  filters.actor = ''
  filters.targetType = ''
  filters.targetId = ''
  filters.action = ''
  timeRange.value = undefined
  page.value = 1
  void loadLogs()
}

function handlePageChange(value: number): void {
  page.value = value
  void loadLogs()
}

function handleSizeChange(value: number): void {
  size.value = Math.min(MAX_PAGE_SIZE, Math.max(1, value))
  page.value = 1
  void loadLogs()
}

onMounted(() => {
  void loadLogs()
})
</script>

<template>
  <section class="audit-page">
    <div class="page-header">
      <div>
        <h2>审计日志</h2>
        <p class="subtitle">仅 ADMIN 可见；审计记录只追加，不提供修改或删除入口</p>
      </div>
      <el-button :loading="loading" @click="loadLogs">刷新</el-button>
    </div>

    <el-alert
      title="审计日志用于追溯关键操作，页面仅提供查询能力。"
      type="info"
      :closable="false"
      show-icon
      class="audit-notice"
    />

    <el-card shadow="never" class="content-card">
      <el-form :inline="true" class="filters" @submit.prevent="handleSearch">
        <el-form-item label="操作人">
          <el-input
            v-model="filters.actor"
            clearable
            maxlength="50"
            placeholder="用户名"
            class="filter-input"
            @keyup.enter="handleSearch"
          />
        </el-form-item>
        <el-form-item label="对象类型">
          <el-select
            v-model="filters.targetType"
            clearable
            filterable
            allow-create
            placeholder="全部"
            class="filter-select"
          >
            <el-option
              v-for="targetType in targetTypeOptions"
              :key="targetType"
              :label="targetType"
              :value="targetType"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="对象 ID">
          <el-input
            v-model="filters.targetId"
            clearable
            maxlength="20"
            placeholder="如 1"
            class="filter-id"
            @keyup.enter="handleSearch"
          />
        </el-form-item>
        <el-form-item label="动作">
          <el-select v-model="filters.action" clearable placeholder="全部" class="filter-select">
            <el-option
              v-for="action in actionOptions"
              :key="action"
              :label="action"
              :value="action"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="时间">
          <el-date-picker
            v-model="timeRange"
            type="datetimerange"
            value-format="YYYY-MM-DDTHH:mm:ss"
            range-separator="至"
            start-placeholder="开始时间"
            end-placeholder="结束时间"
            class="time-range"
          />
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
          <el-button link type="primary" @click="loadLogs">重试</el-button>
        </template>
      </el-alert>

      <el-table
        v-loading="loading"
        :data="rows"
        row-key="id"
        border
        stripe
        empty-text="暂无审计记录"
        class="audit-table"
      >
        <el-table-column label="时间" width="180">
          <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column prop="actorUsername" label="操作人" width="130">
          <template #default="{ row }">{{ row.actorUsername || '-' }}</template>
        </el-table-column>
        <el-table-column label="动作" width="130">
          <template #default="{ row }">
            <el-tag :type="actionTagType(row.action)">{{ row.action }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="对象" width="160">
          <template #default="{ row }">{{ displayTarget(row.targetType, row.targetId) }}</template>
        </el-table-column>
        <el-table-column prop="detail" label="详情" min-width="240" show-overflow-tooltip>
          <template #default="{ row }">{{ row.detail || '-' }}</template>
        </el-table-column>
        <el-table-column prop="requestId" label="请求 ID" width="200" show-overflow-tooltip>
          <template #default="{ row }">{{ row.requestId || '-' }}</template>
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
  </section>
</template>

<style scoped>
.audit-page {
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
.audit-notice {
  border-radius: 8px;
}
.content-card {
  border-radius: 8px;
}
.filters {
  margin-bottom: 4px;
}
.filter-input {
  width: 160px;
}
.filter-select {
  width: 130px;
}
.filter-id {
  width: 100px;
}
.time-range {
  max-width: 380px;
}
.list-error {
  margin-bottom: 12px;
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
  .filter-input,
  .filter-select,
  .filter-id,
  .time-range {
    width: 100%;
  }
  .filters :deep(.el-form-item) {
    width: 100%;
    margin-right: 0;
  }
}
</style>
