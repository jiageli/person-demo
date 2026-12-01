import { describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'
import type { RouteRecordRaw } from 'vue-router'
import type { AuthenticatedUser } from '@/api/types'
import { createAuthGuard } from '@/router/guard'
import type { AuthGuardDeps } from '@/router/guard'

const DummyView = { render: () => null }

const routes: RouteRecordRaw[] = [
  { path: '/login', name: 'login', component: DummyView, meta: { public: true } },
  {
    path: '/employees',
    name: 'employees',
    component: DummyView,
    meta: { requiresAuth: true, permissions: ['employee:read', 'employee:read_self'] }
  },
  {
    path: '/audit',
    name: 'audit',
    component: DummyView,
    meta: { requiresAuth: true, permissions: ['audit:read'] }
  },
  {
    path: '/forbidden',
    name: 'forbidden',
    component: DummyView,
    meta: { requiresAuth: true }
  }
]

const admin: AuthenticatedUser = {
  id: 1,
  username: 'admin',
  displayName: '管理员',
  roles: ['ADMIN']
}

function setup(overrides: Partial<AuthGuardDeps> = {}) {
  const deps: AuthGuardDeps = {
    getToken: () => 'token',
    getUser: () => admin,
    fetchMe: vi.fn(async () => undefined),
    clearAuth: vi.fn(),
    hasPermission: () => true,
    notify: vi.fn(),
    ...overrides
  }
  const router = createRouter({ history: createMemoryHistory(), routes })
  router.beforeEach(createAuthGuard(deps))
  return { router, deps }
}

describe('router auth guard', () => {
  it('redirects anonymous users to login with the original path', async () => {
    const { router } = setup({ getToken: () => '', getUser: () => null })

    await router.push('/audit')

    expect(router.currentRoute.value.name).toBe('login')
    expect(router.currentRoute.value.query.redirect).toBe('/audit')
  })

  it('loads the profile once when a token exists but the user is not hydrated', async () => {
    const fetchMe = vi.fn(async () => undefined)
    const { router } = setup({ getUser: () => null, fetchMe })

    await router.push('/employees')

    expect(fetchMe).toHaveBeenCalledTimes(1)
    expect(router.currentRoute.value.name).toBe('employees')
  })

  it('clears the session and returns to login when profile loading fails', async () => {
    let token = 'expired-token'
    const clearAuth = vi.fn(() => {
      token = ''
    })
    const fetchMe = vi.fn(async () => {
      throw new Error('expired')
    })
    const { router } = setup({ getToken: () => token, getUser: () => null, fetchMe, clearAuth })

    await router.push('/employees')

    expect(clearAuth).toHaveBeenCalledTimes(1)
    expect(router.currentRoute.value.name).toBe('login')
    expect(router.currentRoute.value.query.redirect).toBe('/employees')
  })

  it('redirects to the 403 page when the route permission is missing', async () => {
    const notify = vi.fn()
    const { router } = setup({
      hasPermission: (required) => !required.includes('audit:read'),
      notify
    })

    await router.push('/audit')

    expect(notify).toHaveBeenCalledWith('无权限访问该页面')
    expect(router.currentRoute.value.name).toBe('forbidden')
    expect(router.currentRoute.value.query.from).toBe('/audit')
  })

  it('sends a logged-in user away from the login page', async () => {
    const { router } = setup()

    await router.push('/login')

    expect(router.currentRoute.value.name).toBe('employees')
  })

  it('honours a safe redirect when a logged-in user opens login again', async () => {
    const { router } = setup()

    await router.push('/login?redirect=/audit')

    expect(router.currentRoute.value.name).toBe('audit')
  })

  it('keeps the 403 page reachable for authenticated users', async () => {
    const { router } = setup({ hasPermission: () => false })

    await router.push('/forbidden')

    expect(router.currentRoute.value.name).toBe('forbidden')
  })
})
