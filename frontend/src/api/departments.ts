import { http } from './http'
import type { Department, PageResult } from './types'

export async function getDepartments(): Promise<Department[]> {
  const { data } = await http.get<Department[] | PageResult<Department>>('/departments')
  if (Array.isArray(data)) return data
  return Array.isArray(data?.items) ? data.items : []
}
