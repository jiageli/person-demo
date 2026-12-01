import { http } from './http'
import type {
  Employee,
  EmployeeExportParams,
  EmployeeListParams,
  EmployeePayload,
  PageResult
} from './types'

export async function getEmployees(params: EmployeeListParams): Promise<PageResult<Employee>> {
  const { data } = await http.get<PageResult<Employee>>('/employees', { params })
  return {
    items: Array.isArray(data?.items) ? data.items : [],
    total: Number.isFinite(Number(data?.total)) ? Number(data.total) : 0,
    page: Number.isFinite(Number(data?.page)) ? Number(data.page) : params.page,
    size: Number.isFinite(Number(data?.size)) ? Number(data.size) : params.size
  }
}

export async function getEmployee(id: number): Promise<Employee> {
  const { data } = await http.get<Employee>(`/employees/${id}`)
  return data
}

export async function createEmployee(payload: EmployeePayload): Promise<Employee> {
  const { data } = await http.post<Employee>('/employees', payload)
  return data
}

export async function updateEmployee(id: number, payload: EmployeePayload): Promise<Employee> {
  const { data } = await http.put<Employee>(`/employees/${id}`, payload)
  return data
}

export async function deleteEmployee(id: number): Promise<void> {
  await http.delete(`/employees/${id}`)
}

export async function restoreEmployee(id: number): Promise<Employee> {
  const { data } = await http.post<Employee>(`/employees/${id}/restore`)
  return data
}

export async function exportEmployeesCsv(params: EmployeeExportParams): Promise<Blob> {
  const { data } = await http.get<Blob>('/employees/export', {
    params,
    responseType: 'blob',
    timeout: 60000
  })
  return data
}
