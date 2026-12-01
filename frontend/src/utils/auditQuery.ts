import type { AuditQuery } from '@/api/types'
import { clampPage, clampPageSize } from './employeeQuery'

export interface AuditFilterInput {
  actor: string
  targetType: string
  targetId: string
  action: string
  startTime: string
  endTime: string
}

export function buildAuditQuery(filters: AuditFilterInput, page: number, size: number): AuditQuery {
  const query: AuditQuery = {
    page: clampPage(page),
    size: clampPageSize(size)
  }
  const actor = filters.actor.trim()
  const targetType = filters.targetType.trim()
  const targetId = filters.targetId.trim()
  const action = filters.action.trim()
  if (actor) query.actor = actor
  if (targetType) query.targetType = targetType
  if (targetId && /^\d+$/.test(targetId)) query.targetId = Number(targetId)
  if (action) query.action = action
  if (filters.startTime) query.from = filters.startTime
  if (filters.endTime) query.to = filters.endTime
  return query
}
