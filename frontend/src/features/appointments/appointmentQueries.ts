import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query"

import {
  appointmentApi,
  type AppointmentRange,
  type UpdateAppointmentInput,
} from "@/features/appointments/appointmentApi"
import { dashboardKeys } from "@/features/dashboard/dashboardQueries"

export const appointmentKeys = {
  all: ["appointments"] as const,
  ranges: () => [...appointmentKeys.all, "range"] as const,
  range: (params: AppointmentRange) =>
    [...appointmentKeys.ranges(), params] as const,
  detail: (id: string) => [...appointmentKeys.all, "detail", id] as const,
}

export function useAppointments(params: AppointmentRange, enabled = true) {
  return useQuery({
    queryKey: appointmentKeys.range(params),
    queryFn: ({ signal }) => appointmentApi.range(params, signal),
    enabled,
    staleTime: 0,
    refetchOnMount: "always",
  })
}
export function useAppointment(id: string | undefined) {
  return useQuery({
    queryKey: appointmentKeys.detail(id ?? ""),
    queryFn: ({ signal }) => appointmentApi.detail(id!, signal),
    enabled: Boolean(id),
    staleTime: 0,
    refetchOnMount: "always",
  })
}
function invalidateRanges(client: ReturnType<typeof useQueryClient>) {
  return client.invalidateQueries({ queryKey: appointmentKeys.ranges() })
}
export function useCreateAppointment() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: appointmentApi.create,
    onSuccess: async (result) => {
      const appointment = result.firstAppointment
      if (appointment?.id)
        client.setQueryData(appointmentKeys.detail(appointment.id), appointment)
      await invalidateRanges(client)
      await client.invalidateQueries({ queryKey: dashboardKeys.current() })
    },
  })
}
export function useUpdateAppointment() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({
      id,
      input,
    }: {
      id: string
      input: UpdateAppointmentInput
    }) => appointmentApi.update(id, input),
    onSuccess: async (appointment) => {
      if (appointment.id)
        client.setQueryData(appointmentKeys.detail(appointment.id), appointment)
      await invalidateRanges(client)
      await client.invalidateQueries({ queryKey: dashboardKeys.current() })
    },
  })
}
export function useCancelAppointment() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: appointmentApi.cancel,
    onSuccess: async (_result, id) => {
      client.removeQueries({
        queryKey: appointmentKeys.detail(id),
        exact: true,
      })
      await invalidateRanges(client)
      await client.invalidateQueries({ queryKey: dashboardKeys.current() })
    },
  })
}
