import { describe, expect, it } from 'vitest'
import {
  DEFAULT_PAGE_SIZE,
  MAX_PAGE_SIZE,
  buildEmployeeExportParams,
  buildEmployeeListParams,
  clampPage,
  clampPageSize
} from '@/utils/employeeQuery'
import { buildAuditQuery } from '@/utils/auditQuery'

describe('employee query builders', () => {
  it('trims keyword and omits empty filters', () => {
    const params = buildEmployeeListParams(
      { keyword: '  张  ', departmentId: undefined, status: null },
      1,
      20
    )

    expect(params).toEqual({ keyword: '张', page: 1, size: 20 })
  })

  it('includes department and status when present', () => {
    const params = buildEmployeeListParams({ keyword: '', departmentId: 2, status: 'LEFT' }, 3, 50)

    expect(params).toEqual({ departmentId: 2, status: 'LEFT', page: 3, size: 50 })
  })

  it('clamps page and size to the contract range', () => {
    expect(clampPage(0)).toBe(1)
    expect(clampPage(-5)).toBe(1)
    expect(clampPage(2.8)).toBe(2)
    expect(clampPageSize(0)).toBe(1)
    expect(clampPageSize(101)).toBe(MAX_PAGE_SIZE)
    expect(clampPageSize(Number.NaN)).toBe(DEFAULT_PAGE_SIZE)
    expect(
      buildEmployeeListParams({ keyword: '', departmentId: undefined, status: null }, 0, 1000)
    ).toEqual({
      page: 1,
      size: 100
    })
  })

  it('keeps export scope aligned with the list but always excludes LEFT', () => {
    const params = buildEmployeeExportParams({
      keyword: ' 李 ',
      departmentId: 1,
      status: 'LEFT'
    })

    expect(params).toEqual({ keyword: '李', departmentId: 1 })
    expect(params).not.toHaveProperty('status')
    expect(params).not.toHaveProperty('page')
  })
})

describe('audit query builder', () => {
  it('maps UI filters to backend actor/from/to names', () => {
    const query = buildAuditQuery(
      {
        actor: ' hr01 ',
        targetType: ' EMPLOYEE ',
        targetId: '12',
        action: 'UPDATE',
        startTime: '2026-12-01T00:00:00',
        endTime: '2026-12-02T00:00:00'
      },
      2,
      20
    )

    expect(query).toEqual({
      actor: 'hr01',
      targetType: 'EMPLOYEE',
      targetId: 12,
      action: 'UPDATE',
      from: '2026-12-01T00:00:00',
      to: '2026-12-02T00:00:00',
      page: 2,
      size: 20
    })
  })

  it('omits blank values and non-numeric target ids', () => {
    const query = buildAuditQuery(
      {
        actor: '',
        targetType: '',
        targetId: 'abc',
        action: '',
        startTime: '',
        endTime: ''
      },
      1,
      20
    )

    expect(query).toEqual({ page: 1, size: 20 })
  })
})
