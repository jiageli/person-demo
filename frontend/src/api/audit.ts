import { http } from './http'
import type { AuditLog, AuditQuery, PageResult } from './types'

export async function getAuditLogs(params: AuditQuery): Promise<PageResult<AuditLog>> {
  const { data } = await http.get<PageResult<AuditLog>>('/audit-logs', { params })
  return {
    items: Array.isArray(data?.items) ? data.items : [],
    total: Number.isFinite(Number(data?.total)) ? Number(data.total) : 0,
    page: Number.isFinite(Number(data?.page)) ? Number(data.page) : params.page,
    size: Number.isFinite(Number(data?.size)) ? Number(data.size) : params.size
  }
}
