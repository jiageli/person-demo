import axios from 'axios'
import { ElMessage } from 'element-plus'
import { clearSession, readToken } from '@/utils/storage'
import { normalizeApiError } from './errors'

export const http = axios.create({
  baseURL: '/api',
  timeout: 15000,
  headers: {
    Accept: 'application/json'
  }
})

let unauthorizedHandler: (() => void) | null = null

export function setUnauthorizedHandler(handler: (() => void) | null): void {
  unauthorizedHandler = handler
}

http.interceptors.request.use((config) => {
  const token = readToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

http.interceptors.response.use(
  (response) => response,
  (error: unknown) => {
    const normalized = normalizeApiError(error)
    const requestUrl = axios.isAxiosError(error) ? (error.config?.url ?? '') : ''
    const isAuthEndpoint = requestUrl.includes('/auth/login') || requestUrl.includes('/auth/logout')

    if (normalized.status === 401 && !isAuthEndpoint) {
      clearSession()
      ElMessage.warning(normalized.message || '登录已失效，请重新登录')
      unauthorizedHandler?.()
    } else if (normalized.status === 403) {
      ElMessage.error('无权限执行此操作')
    }

    return Promise.reject(normalized)
  }
)
