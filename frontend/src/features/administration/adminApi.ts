import type { components } from "@/shared/api/generated/schema"
import { httpClient } from "@/shared/api/httpClient"

export type AdminUser = components["schemas"]["UserResponse"]
export type UserPage = components["schemas"]["PageUserResponse"]
export type SchoolClass = components["schemas"]["SchoolClassResponse"]
export type SchoolClassPage = components["schemas"]["PageSchoolClassResponse"]
export type Assignment = components["schemas"]["StudentAssignmentResponse"]
export type UserRole = NonNullable<AdminUser["role"]>
export type SchoolClassInput = components["schemas"]["SchoolClassRequest"]
export type CreateUserInput = {
  email: string
  displayName: string
  role: UserRole
}

export const adminApi = {
  async createUser(input: CreateUserInput) {
    await httpClient.post("/auth/administrator-registrations", input)
  },
  async users(
    params: { query?: string; page: number; size: number },
    signal?: AbortSignal,
  ) {
    const { data } = await httpClient.get<UserPage>("/users", {
      params,
      signal,
    })
    return data
  },
  async user(id: string, signal?: AbortSignal) {
    const { data } = await httpClient.get<AdminUser>(
      `/users/${encodeURIComponent(id)}`,
      { signal },
    )
    return data
  },
  async changeRole(id: string, role: UserRole) {
    const { data } = await httpClient.patch<AdminUser>(
      `/users/${encodeURIComponent(id)}/role`,
      { role },
    )
    return data
  },
  async suspend(id: string) {
    const { data } = await httpClient.post<AdminUser>(
      `/users/${encodeURIComponent(id)}/suspensions`,
    )
    return data
  },
  async reactivate(id: string) {
    const { data } = await httpClient.delete<AdminUser>(
      `/users/${encodeURIComponent(id)}/suspensions`,
    )
    return data
  },
  async classes(
    params: { academicYear?: string; page: number; size: number },
    signal?: AbortSignal,
  ) {
    const { data } = await httpClient.get<SchoolClassPage>("/classes", {
      params,
      signal,
    })
    return data
  },
  async createClass(input: SchoolClassInput) {
    const { data } = await httpClient.post<SchoolClass>("/classes", input)
    return data
  },
  async updateClass(id: string, input: SchoolClassInput) {
    const { data } = await httpClient.patch<SchoolClass>(
      `/classes/${encodeURIComponent(id)}`,
      input,
    )
    return data
  },
  async archiveClass(id: string) {
    await httpClient.post<void>(`/classes/${encodeURIComponent(id)}/archive`)
  },
  async assignments(studentId: string, signal?: AbortSignal) {
    const { data } = await httpClient.get<Assignment[]>(
      `/students/${encodeURIComponent(studentId)}/assignments`,
      { signal },
    )
    return data
  },
  async assignSpecialist(studentId: string, specialistUserId: string) {
    const { data } = await httpClient.post<Assignment>(
      `/students/${encodeURIComponent(studentId)}/assignments`,
      { specialistUserId },
    )
    return data
  },
  async revokeAssignment(studentId: string, assignmentId: string) {
    await httpClient.delete<void>(
      `/students/${encodeURIComponent(studentId)}/assignments/${encodeURIComponent(assignmentId)}`,
    )
  },
}
