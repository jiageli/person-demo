import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { login as loginApi, logout as logoutApi } from '@/api/auth'
import { getMe } from '@/api/me'
import type { AuthenticatedUser, LoginRequest, MeResponse } from '@/api/types'
import {
  clearSession,
  persistSession,
  readDepartmentId,
  readMustChangePassword,
  readPermissions,
  readProfile,
  readToken
} from '@/utils/storage'

export const useAuthStore = defineStore('auth', () => {
  const token = ref<string>(readToken() ?? '')
  const user = ref<AuthenticatedUser | null>(readProfile())
  const permissions = ref<string[]>(readPermissions())
  const mustChangePassword = ref<boolean>(readMustChangePassword())
  const departmentId = ref<number | null>(readDepartmentId())

  const isAuthenticated = computed(() => Boolean(token.value))
  const roles = computed<string[]>(() => user.value?.roles ?? [])

  function persist(): void {
    if (!token.value) {
      clearSession()
      return
    }
    persistSession({
      token: token.value,
      user: user.value,
      permissions: permissions.value,
      mustChangePassword: mustChangePassword.value,
      departmentId: departmentId.value
    })
  }

  function applyMe(me: MeResponse): void {
    const profile = me.user ?? me
    if (profile && typeof profile.id === 'number' && typeof profile.username === 'string') {
      user.value = {
        id: profile.id,
        username: profile.username,
        displayName: profile.displayName ?? profile.username,
        roles: Array.isArray(profile.roles) ? profile.roles : (user.value?.roles ?? [])
      }
    }
    permissions.value = Array.isArray(me.permissions)
      ? me.permissions.filter((item): item is string => typeof item === 'string')
      : []
    if (typeof me.mustChangePassword === 'boolean') {
      mustChangePassword.value = me.mustChangePassword
    }
    if (typeof me.departmentId === 'number') {
      departmentId.value = me.departmentId
    } else if (me.departmentId === null) {
      departmentId.value = null
    }
  }

  async function fetchMe(): Promise<void> {
    const me = await getMe()
    applyMe(me)
    persist()
  }

  async function login(payload: LoginRequest): Promise<void> {
    const response = await loginApi(payload)
    token.value = response.accessToken
    user.value = response.user
    permissions.value = []
    mustChangePassword.value = Boolean(response.mustChangePassword)
    persist()
    try {
      await fetchMe()
    } catch (error) {
      clear()
      throw error
    }
  }

  async function logout(): Promise<void> {
    try {
      if (token.value) {
        await logoutApi()
      }
    } catch {
      // 后端不可达或 token 已失效时，本地必须清理，避免停留在半登录态。
    } finally {
      clear()
    }
  }

  function clear(): void {
    token.value = ''
    user.value = null
    permissions.value = []
    mustChangePassword.value = false
    departmentId.value = null
    clearSession()
  }

  function markPasswordChanged(): void {
    mustChangePassword.value = false
    persist()
  }

  return {
    token,
    user,
    permissions,
    mustChangePassword,
    departmentId,
    isAuthenticated,
    roles,
    login,
    logout,
    fetchMe,
    clear,
    markPasswordChanged
  }
})
