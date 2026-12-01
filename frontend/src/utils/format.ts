export function formatDateTime(value?: string | null): string {
  if (!value) return '-'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  const formatted = new Intl.DateTimeFormat('zh-CN', {
    timeZone: 'Asia/Shanghai',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hour12: false
  }).format(date)
  return formatted.replace(/\//g, '-')
}

export function employeeStatusLabel(status: string): string {
  return status === 'LEFT' ? '离职' : status === 'ACTIVE' ? '在职' : status
}

export function fileDateStamp(date = new Date()): string {
  const parts = new Intl.DateTimeFormat('zh-CN', {
    timeZone: 'Asia/Shanghai',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hourCycle: 'h23'
  }).formatToParts(date)
  const value = (type: Intl.DateTimeFormatPartTypes): string =>
    parts.find((part) => part.type === type)?.value ?? ''
  return `${value('year')}${value('month')}${value('day')}-${value('hour')}${value('minute')}`
}

export function displayTarget(
  targetType?: string | null,
  targetId?: string | number | null
): string {
  if (!targetType && (targetId === null || targetId === undefined || targetId === '')) return '-'
  const type = targetType || 'OBJECT'
  return targetId === null || targetId === undefined || targetId === ''
    ? type
    : `${type}#${targetId}`
}
