import type { Directive, DirectiveBinding } from 'vue'

export const PERMISSIONS = {
  EMPLOYEE_READ: 'employee:read',
  EMPLOYEE_READ_SELF: 'employee:read_self',
  EMPLOYEE_WRITE: 'employee:write',
  EMPLOYEE_DELETE: 'employee:delete',
  EMPLOYEE_EXPORT: 'employee:export',
  EMPLOYEE_RESTORE: 'employee:restore',
  USER_MANAGE: 'user:manage',
  AUDIT_READ: 'audit:read'
} as const

export type PermissionCode = (typeof PERMISSIONS)[keyof typeof PERMISSIONS]
export type PermissionRequirement = string | readonly string[]

/**
 * 判断当前权限集合是否满足要求。数组语义为“任一权限满足即可”。
 * 仅用于界面可见性，真正的鉴权由后端 @PreAuthorize 与数据范围查询负责。
 */
export function hasPermission(
  permissions: readonly string[] | null | undefined,
  required: PermissionRequirement | null | undefined
): boolean {
  if (!required) return true
  const requiredList = Array.isArray(required) ? required : [required]
  if (requiredList.length === 0) return true
  if (!permissions || permissions.length === 0) return false
  return requiredList.some((code) => permissions.includes(code))
}

const DISPLAY_KEY = 'permissionDisplay'

/**
 * 创建 v-permission 指令。不满足权限时隐藏元素，权限变化后恢复原始 display。
 * 注意：前端隐藏不是权限实现，接口仍须由后端拒绝越权请求。
 */
export function createPermissionDirective(
  getPermissions: () => readonly string[]
): Directive<HTMLElement, PermissionRequirement> {
  const apply = (el: HTMLElement, binding: DirectiveBinding<PermissionRequirement>): void => {
    if (!el || !el.dataset || !el.style) return
    const allowed = hasPermission(getPermissions(), binding.value)
    if (allowed) {
      if (DISPLAY_KEY in el.dataset) {
        el.style.display = el.dataset[DISPLAY_KEY] ?? ''
        delete el.dataset[DISPLAY_KEY]
        el.removeAttribute('aria-hidden')
      }
      return
    }
    if (!(DISPLAY_KEY in el.dataset)) {
      el.dataset[DISPLAY_KEY] = el.style.display || ''
    }
    el.style.display = 'none'
    el.setAttribute('aria-hidden', 'true')
  }

  return {
    mounted: apply,
    updated: apply
  }
}
