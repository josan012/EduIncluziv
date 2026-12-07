import type { components } from "@/shared/api/generated/schema"
import { httpClient } from "@/shared/api/httpClient"

export type EducationPlan = components["schemas"]["EducationPlanResponse"]
export type EducationPlanPage =
  components["schemas"]["PageEducationPlanResponse"]
export type EducationPlanStatus = NonNullable<EducationPlan["status"]>
export type EducationPlanType = NonNullable<EducationPlan["planType"]>
export type EducationPlanInput =
  components["schemas"]["CreateEducationPlanRequest"]
export type EducationPlanUpdate =
  components["schemas"]["UpdateEducationPlanRequest"]
export type PlanTransitionInput = components["schemas"]["PlanTransitionRequest"]
export type Objective = components["schemas"]["ObjectiveComponentResponse"]
export type ObjectiveKind = NonNullable<Objective["kind"]>
export type CreateObjectiveInput =
  components["schemas"]["CreateObjectiveRequest"]
export type UpdateObjectiveInput =
  components["schemas"]["UpdateObjectiveRequest"]
export type ProgressEntry = components["schemas"]["ProgressEntryResponse"]
export type ProgressPage = components["schemas"]["PageProgressEntryResponse"]
export type CreateProgressInput =
  components["schemas"]["CreateProgressEntryRequest"]

export interface EducationPlanListParams {
  studentId?: string
  academicYear?: string
  status?: EducationPlanStatus
  page: number
  size: number
}

export interface ProgressListParams {
  page: number
  size: number
}

export const educationPlanApi = {
  async list(params: EducationPlanListParams, signal?: AbortSignal) {
    const { data } = await httpClient.get<EducationPlanPage>(
      "/education-plans",
      {
        params,
        signal,
      },
    )
    return data
  },
  async detail(id: string, signal?: AbortSignal) {
    const { data } = await httpClient.get<EducationPlan>(
      `/education-plans/${encodeURIComponent(id)}`,
      { signal },
    )
    return data
  },
  async create(input: EducationPlanInput) {
    const { data } = await httpClient.post<EducationPlan>(
      "/education-plans",
      input,
    )
    return data
  },
  async update(id: string, input: EducationPlanUpdate) {
    const { data } = await httpClient.put<EducationPlan>(
      `/education-plans/${encodeURIComponent(id)}`,
      input,
    )
    return data
  },
  async transition(id: string, input: PlanTransitionInput) {
    const { data } = await httpClient.post<EducationPlan>(
      `/education-plans/${encodeURIComponent(id)}/transitions`,
      input,
    )
    return data
  },
  async objectives(planId: string, signal?: AbortSignal) {
    const { data } = await httpClient.get<Objective[]>(
      `/education-plans/${encodeURIComponent(planId)}/objectives`,
      { signal },
    )
    return data
  },
  async createObjective(planId: string, input: CreateObjectiveInput) {
    const { data } = await httpClient.post<Objective>(
      `/education-plans/${encodeURIComponent(planId)}/objectives`,
      input,
    )
    return data
  },
  async updateObjective(id: string, input: UpdateObjectiveInput) {
    const { data } = await httpClient.put<Objective>(
      `/education-plans/objectives/${encodeURIComponent(id)}`,
      input,
    )
    return data
  },
  async progress(id: string, params: ProgressListParams, signal?: AbortSignal) {
    const { data } = await httpClient.get<ProgressPage>(
      `/education-plans/objectives/${encodeURIComponent(id)}/progress`,
      { params, signal },
    )
    return data
  },
  async addProgress(id: string, input: CreateProgressInput) {
    const { data } = await httpClient.post<ProgressEntry>(
      `/education-plans/objectives/${encodeURIComponent(id)}/progress`,
      input,
    )
    return data
  },
}
