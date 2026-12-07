import type { components } from "@/shared/api/generated/schema"
import { httpClient } from "@/shared/api/httpClient"

export type ProfessionalSession =
  components["schemas"]["ProfessionalSessionResponse"]
export type ProfessionalSessionPage =
  components["schemas"]["PageProfessionalSessionResponse"]
export type SessionStatistics =
  components["schemas"]["SessionStatisticsResponse"]
export type SessionType = NonNullable<ProfessionalSession["sessionType"]>
export type ActivityType = NonNullable<ProfessionalSession["activityType"]>
export type CreateSessionInput =
  components["schemas"]["ProfessionalSessionRequest"]
export type UpdateSessionInput =
  components["schemas"]["UpdateProfessionalSessionRequest"]

export interface SessionListParams {
  fromDate?: string
  toDate?: string
  activityType?: ActivityType
  page: number
  size: number
}

export interface SessionStatisticsParams {
  fromDate?: string
  toDate?: string
  activityType?: ActivityType
}

export const sessionApi = {
  async list(params: SessionListParams, signal?: AbortSignal) {
    const { data } = await httpClient.get<ProfessionalSessionPage>(
      "/sessions",
      {
        params,
        signal,
      },
    )
    return data
  },
  async studentHistory(
    studentId: string,
    page: number,
    size: number,
    signal?: AbortSignal,
  ) {
    const { data } = await httpClient.get<ProfessionalSessionPage>(
      `/students/${encodeURIComponent(studentId)}/sessions`,
      { params: { page, size }, signal },
    )
    return data
  },
  async statistics(params: SessionStatisticsParams, signal?: AbortSignal) {
    const { data } = await httpClient.get<SessionStatistics>(
      "/sessions/statistics",
      { params, signal },
    )
    return data
  },
  async detail(id: string, signal?: AbortSignal) {
    const { data } = await httpClient.get<ProfessionalSession>(
      `/sessions/${encodeURIComponent(id)}`,
      { signal },
    )
    return data
  },
  async create(input: CreateSessionInput) {
    const { data } = await httpClient.post<ProfessionalSession>(
      "/sessions",
      input,
    )
    return data
  },
  async update(id: string, input: UpdateSessionInput) {
    const { data } = await httpClient.put<ProfessionalSession>(
      `/sessions/${encodeURIComponent(id)}`,
      input,
    )
    return data
  },
  async archive(id: string) {
    await httpClient.post<void>(`/sessions/${encodeURIComponent(id)}/archive`)
  },
}
