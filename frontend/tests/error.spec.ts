import { describe, expect, it } from 'vitest'
import { normalizeApiError, shouldToastError } from '@/api/errors'

function axiosError(status: number, data?: unknown) {
  return {
    isAxiosError: true,
    message: 'Request failed',
    response: { status, data }
  }
}

describe('normalizeApiError', () => {
  it('keeps the backend code, message and requestId', () => {
    const normalized = normalizeApiError(
      axiosError(409, {
        code: 'EMAIL_DUPLICATED',
        message: '邮箱已存在',
        requestId: 'req-1'
      })
    )

    expect(normalized).toEqual({
      status: 409,
      code: 'EMAIL_DUPLICATED',
      message: '邮箱已存在',
      requestId: 'req-1'
    })
  })

  it('falls back to a status-based code and message when the body is empty', () => {
    const normalized = normalizeApiError(axiosError(500))

    expect(normalized.status).toBe(500)
    expect(normalized.code).toBe('HTTP_500')
    expect(normalized.message).toBe('服务器内部错误，请稍后重试')
  })

  it('maps network failures without a response', () => {
    const normalized = normalizeApiError({ isAxiosError: true, message: 'Network Error' })

    expect(normalized.status).toBe(0)
    expect(normalized.code).toBe('NETWORK_ERROR')
    expect(normalized.message).toContain('网络异常')
  })

  it('does not crash on blob bodies used by CSV export errors', () => {
    const normalized = normalizeApiError(axiosError(403, new Blob(['denied'])))

    expect(normalized.status).toBe(403)
    expect(normalized.code).toBe('HTTP_403')
    expect(normalized.message).toBe('无权限执行此操作')
  })

  it('returns an already normalized error unchanged', () => {
    const normalized = { status: 400, code: 'VALIDATION_FAILED', message: '参数错误' }
    expect(normalizeApiError(normalized)).toBe(normalized)
  })

  it('falls back for non-axios errors', () => {
    expect(normalizeApiError(new Error('boom'))).toMatchObject({
      status: 0,
      code: 'UNKNOWN_ERROR',
      message: 'boom'
    })
  })
})

describe('shouldToastError', () => {
  it('skips 401 and 403 which are handled by the interceptor', () => {
    expect(shouldToastError({ status: 401, code: 'UNAUTHORIZED', message: 'x' })).toBe(false)
    expect(shouldToastError({ status: 403, code: 'FORBIDDEN', message: 'x' })).toBe(false)
    expect(shouldToastError({ status: 409, code: 'CONFLICT', message: 'x' })).toBe(true)
  })
})
