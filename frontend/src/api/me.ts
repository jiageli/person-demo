import { http } from './http'
import type { MeResponse, PasswordChangeRequest } from './types'

export async function getMe(): Promise<MeResponse> {
  const { data } = await http.get<MeResponse>('/me')
  return data
}

export async function changePassword(payload: PasswordChangeRequest): Promise<void> {
  await http.put('/me/password', payload)
}
