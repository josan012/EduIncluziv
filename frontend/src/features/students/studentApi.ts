import type { components } from "@/shared/api/generated/schema"
import { httpClient } from "@/shared/api/httpClient"

export type Student = components["schemas"]["StudentResponse"]
export type StudentPage = components["schemas"]["PageStudentResponse"]
export type StudentStatus = NonNullable<Student["status"]>
export type StudentCreateInput = components["schemas"]["CreateStudentRequest"]
export type StudentUpdateInput = components["schemas"]["UpdateStudentRequest"]
export type StudentClass = components["schemas"]["SchoolClassResponse"]
export type StudentClassPage = components["schemas"]["PageSchoolClassResponse"]

export interface StudentListParams {
  query?: string
  status?: StudentStatus
  classId?: string
  assignedOnly?: boolean
  includeArchived: boolean
  page: number
  size: number
}

export const studentApi = {
  async list(params: StudentListParams, signal?: AbortSignal) {
    const { data } = await httpClient.get<StudentPage>("/students", {
      params,
      signal,
    })
    return data
  },
  async detail(id: string, signal?: AbortSignal) {
    const { data } = await httpClient.get<Student>(
      `/students/${encodeURIComponent(id)}`,
      { signal },
    )
    return data
  },
  async create(input: StudentCreateInput) {
    const { data } = await httpClient.post<Student>("/students", input)
    return data
  },
  async update(id: string, input: StudentUpdateInput) {
    const { data } = await httpClient.put<Student>(
      `/students/${encodeURIComponent(id)}`,
      input,
    )
    return data
  },
  async archive(id: string) {
    const { data } = await httpClient.post<Student>(
      `/students/${encodeURIComponent(id)}/archive`,
    )
    return data
  },
  async classes(page = 0, signal?: AbortSignal) {
    const { data } = await httpClient.get<StudentClassPage>("/classes", {
      params: { page, size: 100 },
      signal,
    })
    return data
  },
}
