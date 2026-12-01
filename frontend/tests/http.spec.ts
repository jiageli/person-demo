import { afterEach, describe, expect, it, vi } from 'vitest'
import { AxiosError } from 'axios'
import type { AxiosAdapter, InternalAxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'
import { http, setUnauthorizedHandler } from '@/api/http'

vi.mock('element-plus', () => ({
  ElMessage: {
    warning: vi.fn(),
    error: vi.fn()
  }
}))

const originalAdapter = http.defaults.adapter

function failWith(status: number, data: unknown): AxiosAdapter {
  return (async (config: InternalAxiosRequestConfig) => {
    throw new AxiosError('Request failed', 'ERR_BAD_RESPONSE', config, undefined, {
      status,
      statusText: '',
      headers: {},
      config,
      data
    })
  }) as AxiosAdapter
}

afterEach(() => {
  http.defaults.adapter = originalAdapter
  setUnauthorizedHandler(null)
})

describe('http interceptors', () => {
  it('notifies the unauthorized handler on a 401 from a business endpoint', async () => {
    const handler = vi.fn()
    setUnauthorizedHandler(handler)
    http.defaults.adapter = failWith(401, {
      code: 'UNAUTHORIZED',
      message: '登录已过期',
      requestId: 'req-401'
    })

    await expect(http.get('/employees')).rejects.toMatchObject({
      status: 401,
      code: 'UNAUTHORIZED',
      message: '登录已过期',
      requestId: 'req-401'
    })

    expect(handler).toHaveBeenCalledTimes(1)
    expect(ElMessage.warning).toHaveBeenCalledWith('登录已过期')
  })

  it('does not run the global 401 redirect for a failed login', async () => {
    const handler = vi.fn()
    setUnauthorizedHandler(handler)
    http.defaults.adapter = failWith(401, {
      code: 'UNAUTHORIZED',
      message: '用户名或密码错误'
    })

    await expect(http.post('/auth/login', {})).rejects.toMatchObject({
      status: 401,
      message: '用户名或密码错误'
    })

    expect(handler).not.toHaveBeenCalled()
    expect(ElMessage.warning).not.toHaveBeenCalled()
  })

  it('shows a permission message on 403 without redirecting', async () => {
    const handler = vi.fn()
    setUnauthorizedHandler(handler)
    http.defaults.adapter = failWith(403, {
      code: 'FORBIDDEN',
      message: '无权限执行该操作'
    })

    await expect(http.get('/audit-logs')).rejects.toMatchObject({ status: 403 })

    expect(handler).not.toHaveBeenCalled()
    expect(ElMessage.error).toHaveBeenCalledWith('无权限执行此操作')
  })
})
