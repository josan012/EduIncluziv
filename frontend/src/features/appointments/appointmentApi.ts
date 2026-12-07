import type { components } from "@/shared/api/generated/schema"
import { httpClient } from "@/shared/api/httpClient"

export type Appointment = components["schemas"]["AppointmentResponse"]
export type AppointmentPage = components["schemas"]["PageAppointmentResponse"]
export type AppointmentCreation =
  components["schemas"]["AppointmentCreationResponse"]
export type CreateAppointmentInput =
  components["schemas"]["CreateAppointmentRequest"]
export type UpdateAppointmentInput =
  components["schemas"]["UpdateAppointmentRequest"]
export type AppointmentActivity = NonNullable<Appointment["activityType"]>

export interface AppointmentRange {
  fromDate: string
  toDate: string
  includeCancelled?: boolean
}

export const appointmentApi = {
  async range(
    params: AppointmentRange,
    signal?: AbortSignal,
  ): Promise<{ appointments: Appointment[]; truncated: boolean }> {
    const all: Appointment[] = []
    let page = 0
    let totalPages = 1
    while (page < totalPages && page < 100) {
      const { data } = await httpClient.get<AppointmentPage>("/appointments", {
        params: { ...params, page, size: 100 },
        signal,
      })
      all.push(...(data.content ?? []))
      totalPages = data.totalPages ?? 1
      page += 1
    }
    return { appointments: all, truncated: totalPages > 100 }
  },
  async detail(id: string, signal?: AbortSignal) {
    const { data } = await httpClient.get<Appointment>(
      `/appointments/${encodeURIComponent(id)}`,
      { signal },
    )
    return data
  },
  async create(input: CreateAppointmentInput) {
    const { data } = await httpClient.post<AppointmentCreation>(
      "/appointments",
      input,
    )
    return data
  },
  async update(id: string, input: UpdateAppointmentInput) {
    const { data } = await httpClient.put<Appointment>(
      `/appointments/${encodeURIComponent(id)}`,
      input,
    )
    return data
  },
  async cancel(id: string) {
    await httpClient.post<void>(
      `/appointments/${encodeURIComponent(id)}/cancel`,
    )
  },
}
