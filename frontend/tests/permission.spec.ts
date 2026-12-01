import { describe, expect, it, vi } from 'vitest'
import { PERMISSIONS, createPermissionDirective, hasPermission } from '@/utils/permission'

interface FakeElement {
  style: { display: string }
  dataset: Record<string, string>
  setAttribute: ReturnType<typeof vi.fn>
  removeAttribute: ReturnType<typeof vi.fn>
}

function fakeElement(display = ''): FakeElement {
  return {
    style: { display },
    dataset: {},
    setAttribute: vi.fn(),
    removeAttribute: vi.fn()
  }
}

type DirectiveHooks = {
  mounted: (element: unknown, binding: { value: string | string[] }) => void
  updated: (element: unknown, binding: { value: string | string[] }) => void
}

function hooksOf(directive: ReturnType<typeof createPermissionDirective>): DirectiveHooks {
  return directive as unknown as DirectiveHooks
}

function runMounted(
  directive: ReturnType<typeof createPermissionDirective>,
  el: FakeElement,
  value: string | string[]
): void {
  hooksOf(directive).mounted(el, { value })
}

function runUpdated(
  directive: ReturnType<typeof createPermissionDirective>,
  el: FakeElement,
  value: string | string[]
): void {
  hooksOf(directive).updated(el, { value })
}

describe('hasPermission', () => {
  it('accepts a single code and any-of array', () => {
    const permissions = [PERMISSIONS.EMPLOYEE_READ, PERMISSIONS.EMPLOYEE_WRITE]
    expect(hasPermission(permissions, PERMISSIONS.EMPLOYEE_READ)).toBe(true)
    expect(hasPermission(permissions, [PERMISSIONS.AUDIT_READ, PERMISSIONS.EMPLOYEE_WRITE])).toBe(
      true
    )
    expect(hasPermission(permissions, [PERMISSIONS.AUDIT_READ, PERMISSIONS.USER_MANAGE])).toBe(
      false
    )
  })

  it('fails closed for empty permissions and treats no requirement as allowed', () => {
    expect(hasPermission([], PERMISSIONS.EMPLOYEE_READ)).toBe(false)
    expect(hasPermission(null, PERMISSIONS.EMPLOYEE_READ)).toBe(false)
    expect(hasPermission([], undefined)).toBe(true)
    expect(hasPermission([], [])).toBe(true)
  })
})

describe('v-permission directive', () => {
  it('keeps an element visible when the permission is present', () => {
    const element = fakeElement('inline-block')
    const directive = createPermissionDirective(() => [PERMISSIONS.EMPLOYEE_WRITE])

    runMounted(directive, element, PERMISSIONS.EMPLOYEE_WRITE)

    expect(element.style.display).toBe('inline-block')
    expect(element.setAttribute).not.toHaveBeenCalled()
  })

  it('hides an element when the permission is missing', () => {
    const element = fakeElement('inline-block')
    const directive = createPermissionDirective(() => [PERMISSIONS.EMPLOYEE_READ])

    runMounted(directive, element, PERMISSIONS.EMPLOYEE_DELETE)

    expect(element.style.display).toBe('none')
    expect(element.setAttribute).toHaveBeenCalledWith('aria-hidden', 'true')
  })

  it('restores the original display after permissions change', () => {
    let permissions: string[] = []
    const element = fakeElement('inline-block')
    const directive = createPermissionDirective(() => permissions)

    runMounted(directive, element, PERMISSIONS.EMPLOYEE_DELETE)
    expect(element.style.display).toBe('none')

    permissions = [PERMISSIONS.EMPLOYEE_DELETE]
    runUpdated(directive, element, PERMISSIONS.EMPLOYEE_DELETE)

    expect(element.style.display).toBe('inline-block')
    expect(element.removeAttribute).toHaveBeenCalledWith('aria-hidden')
  })

  it('does not overwrite the saved display when applied repeatedly while hidden', () => {
    const element = fakeElement('flex')
    const directive = createPermissionDirective(() => [])

    runMounted(directive, element, PERMISSIONS.AUDIT_READ)
    runUpdated(directive, element, PERMISSIONS.AUDIT_READ)

    expect(element.dataset.permissionDisplay).toBe('flex')
    expect(element.style.display).toBe('none')
  })
})
