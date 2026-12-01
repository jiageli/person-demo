export interface ApiErrorBody {
  code: string
  message: string
  requestId?: string
}

export interface NormalizedApiError {
  status: number
  code: string
  message: string
  requestId?: string
}

export interface AuthenticatedUser {
  id: number
  username: string
  displayName: string
  roles: string[]
}

export interface LoginRequest {
  username: string
  password: string
}

export interface LoginResponse {
  accessToken: string
  tokenType: string
  expiresIn: number
  mustChangePassword: boolean
  user: AuthenticatedUser
}

export interface MeResponse extends Partial<AuthenticatedUser> {
  permissions?: string[]
  mustChangePassword?: boolean
  departmentId?: number | null
  employeeId?: number | null
  user?: AuthenticatedUser
}

export interface Department {
  id: number
  name: string
}

export type EmployeeStatus = 'ACTIVE' | 'LEFT'

export interface Employee {
  id: number
  employeeNo: string
  name: string
  departmentId: number
  departmentName?: string | null
  title?: string | null
  email: string
  phone?: string | null
  hiredOn: string
  status: EmployeeStatus
  version: number
  deletedAt?: string | null
  createdAt?: string | null
  updatedAt?: string | null
}

export interface EmployeePayload {
  employeeNo: string
  name: string
  departmentId: number
  title?: string
  email: string
  phone?: string
  hiredOn: string
  version?: number
}

/** 表单草稿允许 departmentId 为空，提交前由表单校验保证已选择。 */
export interface EmployeeDraft {
  employeeNo: string
  name: string
  departmentId: number | undefined
  title: string
  email: string
  phone: string
  hiredOn: string
  version?: number
}

export interface EmployeeListParams {
  keyword?: string
  departmentId?: number
  status?: EmployeeStatus
  page: number
  size: number
}

export interface EmployeeExportParams {
  keyword?: string
  departmentId?: number
}

export interface PageResult<T> {
  items: T[]
  total: number
  page: number
  size: number
}

export interface AuditLog {
  id: number
  actorId?: number | null
  actorUsername?: string | null
  action: string
  targetType?: string | null
  targetId?: string | number | null
  detail?: string | null
  requestId?: string | null
  createdAt?: string | null
}

export interface AuditQuery {
  actor?: string
  action?: string
  targetType?: string
  targetId?: number
  from?: string
  to?: string
  page: number
  size: number
}

export interface PasswordChangeRequest {
  oldPassword: string
  newPassword: string
}
