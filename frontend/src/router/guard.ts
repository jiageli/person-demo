import type { NavigationGuard, RouteLocationRaw } from 'vue-router'
import type { AuthenticatedUser } from '@/api/types'
import type { PermissionRequirement } from '@/utils/permission'
import { safeRedirect } from '@/utils/redirect'

export interface AuthGuardDeps {
  getToken: () => string
  getUser: () => AuthenticatedUser | null
  fetchMe: () => Promise<unknown>
  clearAuth: () => void
  hasPermission: (required: PermissionRequirement) => boolean
  notify: (message: string) => void
}

/**
 * 可注入依赖的路由守卫，便于在 Vitest 中直接覆盖匿名跳转、会话恢复与权限拦截。
 */
export function createAuthGuard(deps: AuthGuardDeps): NavigationGuard {
  return async (to): Promise<boolean | RouteLocationRaw> => {
    const token = deps.getToken()

    if (to.meta.public) {
      if (!token) return true
      if (to.name === 'login') {
        return safeRedirect(to.query.redirect)
      }
      return true
    }

    if (!token) {
      const query = to.fullPath && to.fullPath !== '/' ? { redirect: to.fullPath } : undefined
      return { name: 'login', query }
    }

    if (!deps.getUser()) {
      try {
        await deps.fetchMe()
      } catch {
        deps.clearAuth()
        return { name: 'login', query: { redirect: to.fullPath } }
      }
    }

    const required = to.meta.permissions
    if (Array.isArray(required) && required.length > 0 && !deps.hasPermission(required)) {
      deps.notify('无权限访问该页面')
      if (to.name === 'forbidden') return true
      return { name: 'forbidden', query: { from: to.fullPath } }
    }

    return true
  }
}
