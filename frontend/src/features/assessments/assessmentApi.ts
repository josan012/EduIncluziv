import type { components } from "@/shared/api/generated/schema"
import { httpClient } from "@/shared/api/httpClient"

export type Assessment = components["schemas"]["AssessmentResponse"]
export type AssessmentPage = components["schemas"]["PageAssessmentResponse"]
export type AssessmentType = NonNullable<Assessment["assessmentType"]>
export type CreateAssessmentInput =
  components["schemas"]["CreateAssessmentRequest"]
export type UpdateAssessmentInput =
  components["schemas"]["UpdateAssessmentRequest"]

export interface AssessmentListParams {
  studentId?: string
  type?: AssessmentType
  fromDate?: string
  toDate?: string
  includeArchived: boolean
  page: number
  size: number
}

export const assessmentApi = {
  async list(params: AssessmentListParams, signal?: AbortSignal) {
    const { data } = await httpClient.get<AssessmentPage>("/assessments", {
      params,
      signal,
    })
    return data
  },
  async studentHistory(
    studentId: string,
    params: Omit<AssessmentListParams, "studentId">,
    signal?: AbortSignal,
  ) {
    const { data } = await httpClient.get<AssessmentPage>(
      `/students/${encodeURIComponent(studentId)}/assessments`,
      { params, signal },
    )
    return data
  },
  async detail(id: string, signal?: AbortSignal) {
    const { data } = await httpClient.get<Assessment>(
      `/assessments/${encodeURIComponent(id)}`,
      { signal },
    )
    return data
  },
  async create(input: CreateAssessmentInput) {
    const { data } = await httpClient.post<Assessment>("/assessments", input)
    return data
  },
  async update(id: string, input: UpdateAssessmentInput) {
    const { data } = await httpClient.put<Assessment>(
      `/assessments/${encodeURIComponent(id)}`,
      input,
    )
    return data
  },
  async archive(id: string) {
    await httpClient.post<void>(
      `/assessments/${encodeURIComponent(id)}/archive`,
    )
  },
}
