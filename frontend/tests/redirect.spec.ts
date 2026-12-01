import { describe, expect, it } from 'vitest'
import { safeRedirect } from '@/utils/redirect'
import { PASSWORD_PATTERN } from '@/utils/password'

describe('safeRedirect', () => {
  it('accepts internal absolute paths', () => {
    expect(safeRedirect('/audit')).toBe('/audit')
    expect(safeRedirect('/employees?page=2')).toBe('/employees?page=2')
  })

  it('rejects open-redirect and malformed values', () => {
    expect(safeRedirect('https://evil.example')).toBe('/employees')
    expect(safeRedirect('//evil.example')).toBe('/employees')
    expect(safeRedirect('javascript:alert(1)')).toBe('/employees')
    expect(safeRedirect('/\\evil')).toBe('/employees')
    expect(safeRedirect(undefined)).toBe('/employees')
    expect(safeRedirect(['/audit'])).toBe('/employees')
  })

  it('supports a custom fallback', () => {
    expect(safeRedirect(undefined, '/login')).toBe('/login')
  })
})

describe('password policy', () => {
  it('requires 8-64 chars with at least one letter and one digit', () => {
    expect(PASSWORD_PATTERN.test('Admin@12345')).toBe(true)
    expect(PASSWORD_PATTERN.test('abc12345')).toBe(true)
    expect(PASSWORD_PATTERN.test('abcdefgh')).toBe(false)
    expect(PASSWORD_PATTERN.test('12345678')).toBe(false)
    expect(PASSWORD_PATTERN.test('a1')).toBe(false)
    expect(PASSWORD_PATTERN.test('a1'.repeat(33))).toBe(false)
  })
})
