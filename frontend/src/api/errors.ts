import axios from 'axios'
import type { ApiErrorBody, NormalizedApiError } from '@/api/types'

const STATUS_MESSAGES: Record<number, string> = {
  400: '请求参数有误',
  401: '登录已失效，请重新登录',
  403: '无权限执行此操作',
  404: '资源不存在',
  409: '数据冲突，请刷新后重试',
  429: '操作过于频繁，请稍后再试',
  500: '服务器内部错误，请稍后重试'
}

export function isNormalizedApiError(value: unknown): value is NormalizedApiError {
  if (!value || typeof value !== 'object') return false
  // axios 1.7 的 AxiosError 自带 status/code/message，必须先排除，否则会跳过后端错误体解析。
  if (axios.isAxiosError(value)) return false
  const candidate = value as Partial<NormalizedApiError>
  return (
    typeof candidate.status === 'number' &&
    typeof candidate.code === 'string' &&
    typeof candidate.message === 'string'
  )
}

export function normalizeApiError(error: unknown): NormalizedApiError {
  if (isNormalizedApiError(error)) return error

  if (axios.isAxiosError(error)) {
    const status = error.response?.status ?? 0
    const body = error.response?.data
    const apiBody =
      body && typeof body === 'object' && !(body instanceof Blob)
        ? (body as Partial<ApiErrorBody>)
        : null
    const code =
      typeof apiBody?.code === 'string' && apiBody.code
        ? apiBody.code
        : status
          ? `HTTP_${status}`
          : 'NETWORK_ERROR'
    const message =
      typeof apiBody?.message === 'string' && apiBody.message
        ? apiBody.message
        : status
          ? (STATUS_MESSAGES[status] ?? '请求失败')
          : '网络异常，请检查网络连接'
    return {
      status,
      code,
      message,
      requestId: typeof apiBody?.requestId === 'string' ? apiBody.requestId : undefined
    }
  }

  const message = error instanceof Error && error.message ? error.message : '请求失败，请稍后重试'
  return { status: 0, code: 'UNKNOWN_ERROR', message }
}

/** 将非 401/403 的业务错误转成可展示文案；401/403 已由拦截器统一处理。 */
export function shouldToastError(error: NormalizedApiError): boolean {
  return error.status !== 401 && error.status !== 403
}
