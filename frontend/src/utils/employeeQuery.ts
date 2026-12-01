import type { EmployeeExportParams, EmployeeListParams, EmployeeStatus } from '@/api/types'

export const DEFAULT_PAGE_SIZE = 20
export const MAX_PAGE_SIZE = 100

export function clampPage(page: number): number {
  const value = Number.isFinite(page) ? Math.trunc(page) : 1
  return Math.max(1, value)
}

export function clampPageSize(size: number): number {
  const value = Number.isFinite(size) ? Math.trunc(size) : DEFAULT_PAGE_SIZE
  return Math.min(MAX_PAGE_SIZE, Math.max(1, value))
}

export interface EmployeeFilterInput {
  keyword: string
  departmentId: number | undefined
  status: EmployeeStatus | null
}

export function buildEmployeeListParams(
  filters: EmployeeFilterInput,
  page: number,
  size: number
): EmployeeListParams {
  const params: EmployeeListParams = {
    page: clampPage(page),
    size: clampPageSize(size)
  }
  const keyword = filters.keyword.trim()
  if (keyword) params.keyword = keyword
  if (typeof filters.departmentId === 'number' && filters.departmentId > 0) {
    params.departmentId = filters.departmentId
  }
  if (filters.status) params.status = filters.status
  return params
}

/**
 * 导出接口按契约固定排除 LEFT，因此不传 status 条件；其余筛选与列表一致。
 */
export function buildEmployeeExportParams(filters: EmployeeFilterInput): EmployeeExportParams {
  const params: EmployeeExportParams = {}
  const keyword = filters.keyword.trim()
  if (keyword) params.keyword = keyword
  if (typeof filters.departmentId === 'number' && filters.departmentId > 0) {
    params.departmentId = filters.departmentId
  }
  return params
}
