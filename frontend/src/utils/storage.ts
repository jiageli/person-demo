import type { AuthenticatedUser } from '@/api/types'

const TOKEN_KEY = 'personnel.accessToken'
const PROFILE_KEY = 'personnel.profile'
const PERMISSIONS_KEY = 'personnel.permissions'
const MUST_CHANGE_KEY = 'personnel.mustChangePassword'
const DEPARTMENT_KEY = 'personnel.departmentId'

function storage(): Storage | null {
  try {
    if (typeof window === 'undefined') return null
    return window.localStorage
  } catch {
    return null
  }
}

function readString(key: string): string | null {
  try {
    return storage()?.getItem(key) ?? null
  } catch {
    return null
  }
}

function writeString(key: string, value: string): void {
  try {
    storage()?.setItem(key, value)
  } catch {
    // Storage 不可用时退化为内存态，页面仍可工作。
  }
}

function remove(key: string): void {
  try {
    storage()?.removeItem(key)
  } catch {
    // ignore
  }
}

function readJson<T>(key: string, fallback: T): T {
  const raw = readString(key)
  if (!raw) return fallback
  try {
    return JSON.parse(raw) as T
  } catch {
    remove(key)
    return fallback
  }
}

export function readToken(): string | null {
  const token = readString(TOKEN_KEY)
  return token && token.trim() ? token : null
}

export function readProfile(): AuthenticatedUser | null {
  const profile = readJson<AuthenticatedUser | null>(PROFILE_KEY, null)
  if (!profile || typeof profile.id !== 'number' || typeof profile.username !== 'string')
    return null
  return {
    ...profile,
    roles: Array.isArray(profile.roles) ? profile.roles : []
  }
}

export function readPermissions(): string[] {
  const permissions = readJson<unknown>(PERMISSIONS_KEY, [])
  return Array.isArray(permissions)
    ? permissions.filter((item): item is string => typeof item === 'string')
    : []
}

export function readMustChangePassword(): boolean {
  return readString(MUST_CHANGE_KEY) === 'true'
}

export function readDepartmentId(): number | null {
  const raw = readString(DEPARTMENT_KEY)
  if (!raw) return null
  const value = Number(raw)
  return Number.isFinite(value) ? value : null
}

export interface PersistedSession {
  token: string
  user: AuthenticatedUser | null
  permissions: string[]
  mustChangePassword: boolean
  departmentId?: number | null
}

export function persistSession(session: PersistedSession): void {
  writeString(TOKEN_KEY, session.token)
  if (session.user) {
    writeString(PROFILE_KEY, JSON.stringify(session.user))
  } else {
    remove(PROFILE_KEY)
  }
  writeString(PERMISSIONS_KEY, JSON.stringify(session.permissions))
  writeString(MUST_CHANGE_KEY, String(session.mustChangePassword))
  if (typeof session.departmentId === 'number') {
    writeString(DEPARTMENT_KEY, String(session.departmentId))
  } else {
    remove(DEPARTMENT_KEY)
  }
}

export function clearSession(): void {
  remove(TOKEN_KEY)
  remove(PROFILE_KEY)
  remove(PERMISSIONS_KEY)
  remove(MUST_CHANGE_KEY)
  remove(DEPARTMENT_KEY)
}

export const STORAGE_KEYS = {
  TOKEN_KEY,
  PROFILE_KEY,
  PERMISSIONS_KEY,
  MUST_CHANGE_KEY,
  DEPARTMENT_KEY
} as const
