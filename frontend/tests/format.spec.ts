import { describe, expect, it } from 'vitest'
import { displayTarget, employeeStatusLabel, fileDateStamp, formatDateTime } from '@/utils/format'

describe('format helpers', () => {
  it('renders timestamps in Asia/Shanghai', () => {
    expect(formatDateTime('2026-12-01T08:29:14Z')).toBe('2026-12-01 16:29:14')
    expect(formatDateTime('2026-12-01T00:05:00+08:00')).toBe('2026-12-01 00:05:00')
  })

  it('passes through invalid values and handles empty input', () => {
    expect(formatDateTime(null)).toBe('-')
    expect(formatDateTime('not-a-date')).toBe('not-a-date')
  })

  it('labels employee status and audit targets', () => {
    expect(employeeStatusLabel('ACTIVE')).toBe('在职')
    expect(employeeStatusLabel('LEFT')).toBe('离职')
    expect(employeeStatusLabel('UNKNOWN')).toBe('UNKNOWN')
    expect(displayTarget('EMPLOYEE', 12)).toBe('EMPLOYEE#12')
    expect(displayTarget('EMPLOYEE', null)).toBe('EMPLOYEE')
    expect(displayTarget(null, null)).toBe('-')
  })

  it('builds an Asia/Shanghai filename stamp', () => {
    expect(fileDateStamp(new Date('2026-12-01T16:30:00+08:00'))).toBe('20261201-1630')
    expect(fileDateStamp(new Date('2026-11-30T16:30:00Z'))).toBe('20261201-0030')
  })
})
