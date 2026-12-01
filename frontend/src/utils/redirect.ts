/** 仅允许站内绝对路径，防止 ?redirect= 被用于开放重定向。 */
export function safeRedirect(value: unknown, fallback = '/employees'): string {
  if (typeof value !== 'string') return fallback
  const target = value.trim()
  if (!target.startsWith('/') || target.startsWith('//')) return fallback
  if (target.includes('\\') || target.includes('\n') || target.includes('\r')) return fallback
  return target
}
