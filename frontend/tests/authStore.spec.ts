import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { login as loginApi, logout as logoutApi } from '@/api/auth'
import { getMe } from '@/api/me'
import { useAuthStore } from '@/stores/auth'

vi.mock('@/api/auth', () => ({
  login: vi.fn(),
  logout: vi.fn()
}))

vi.mock('@/api/me', () => ({
  getMe: vi.fn(),
  changePassword: vi.fn()
}))

const loginResponse = {
  accessToken: 'access-token',
  tokenType: 'Bearer',
  expiresIn: 28800,
  mustChangePassword: true,
  user: {
    id: 1,
    username: 'admin',
    displayName: '管理员',
    roles: ['ADMIN']
  }
}

const meResponse = {
  id: 1,
  username: 'admin',
  displayName: '管理员',
  roles: ['ADMIN'],
  permissions: ['employee:read', 'audit:read'],
  departmentId: 1,
  employeeId: null,
  mustChangePassword: false
}

beforeEach(() => {
  setActivePinia(createPinia())
  vi.mocked(loginApi).mockReset()
  vi.mocked(logoutApi).mockReset()
  vi.mocked(getMe).mockReset()
})

describe('auth store', () => {
  it('stores the token and hydrates user/permissions from /api/me', async () => {
    vi.mocked(loginApi).mockResolvedValue(loginResponse)
    vi.mocked(getMe).mockResolvedValue(meResponse)
    const store = useAuthStore()

    await store.login({ username: 'admin', password: 'Admin@12345' })

    expect(loginApi).toHaveBeenCalledWith({ username: 'admin', password: 'Admin@12345' })
    expect(getMe).toHaveBeenCalledTimes(1)
    expect(store.token).toBe('access-token')
    expect(store.isAuthenticated).toBe(true)
    expect(store.user).toMatchObject({ id: 1, username: 'admin', displayName: '管理员' })
    expect(store.roles).toEqual(['ADMIN'])
    expect(store.permissions).toEqual(['employee:read', 'audit:read'])
    expect(store.departmentId).toBe(1)
    expect(store.mustChangePassword).toBe(false)
  })

  it('clears the session when /api/me fails after login', async () => {
    vi.mocked(loginApi).mockResolvedValue(loginResponse)
    vi.mocked(getMe).mockRejectedValue(new Error('profile unavailable'))
    const store = useAuthStore()

    await expect(store.login({ username: 'admin', password: 'bad' })).rejects.toThrow(
      'profile unavailable'
    )

    expect(store.token).toBe('')
    expect(store.user).toBeNull()
    expect(store.permissions).toEqual([])
    expect(store.isAuthenticated).toBe(false)
  })

  it('clears local state even when the logout API fails', async () => {
    vi.mocked(loginApi).mockResolvedValue(loginResponse)
    vi.mocked(getMe).mockResolvedValue(meResponse)
    vi.mocked(logoutApi).mockRejectedValue(new Error('backend down'))
    const store = useAuthStore()
    await store.login({ username: 'admin', password: 'Admin@12345' })

    await store.logout()

    expect(logoutApi).toHaveBeenCalledTimes(1)
    expect(store.token).toBe('')
    expect(store.user).toBeNull()
    expect(store.permissions).toEqual([])
    expect(store.mustChangePassword).toBe(false)
  })

  it('clears the must-change-password flag after a password change', async () => {
    vi.mocked(loginApi).mockResolvedValue({ ...loginResponse, mustChangePassword: true })
    vi.mocked(getMe).mockResolvedValue({ ...meResponse, mustChangePassword: true })
    const store = useAuthStore()
    await store.login({ username: 'admin', password: 'Admin@12345' })
    expect(store.mustChangePassword).toBe(true)

    store.markPasswordChanged()

    expect(store.mustChangePassword).toBe(false)
  })

  it('accepts a nested user envelope from /api/me defensively', async () => {
    vi.mocked(loginApi).mockResolvedValue(loginResponse)
    vi.mocked(getMe).mockResolvedValue({
      user: { id: 1, username: 'admin', displayName: '管理员', roles: ['ADMIN'] },
      permissions: ['employee:read'],
      mustChangePassword: false
    })
    const store = useAuthStore()

    await store.login({ username: 'admin', password: 'Admin@12345' })

    expect(store.user?.displayName).toBe('管理员')
    expect(store.permissions).toEqual(['employee:read'])
  })
})
