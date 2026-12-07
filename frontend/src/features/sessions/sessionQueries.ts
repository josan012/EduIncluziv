import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query"

import type {
  SessionListParams,
  SessionStatisticsParams,
  UpdateSessionInput,
} from "@/features/sessions/sessionApi"
import { sessionApi } from "@/features/sessions/sessionApi"

export const sessionKeys = {
  all: ["professional-sessions"] as const,
  lists: () => [...sessionKeys.all, "list"] as const,
  list: (params: SessionListParams) =>
    [...sessionKeys.lists(), params] as const,
  studentHistories: () => [...sessionKeys.all, "student-history"] as const,
  studentHistory: (studentId: string, page: number, size: number) =>
    [...sessionKeys.studentHistories(), studentId, page, size] as const,
  statistics: () => [...sessionKeys.all, "statistics"] as const,
  statisticsFor: (params: SessionStatisticsParams) =>
    [...sessionKeys.statistics(), params] as const,
  details: () => [...sessionKeys.all, "detail"] as const,
  detail: (id: string) => [...sessionKeys.details(), id] as const,
}

export function useSessions(params: SessionListParams, enabled = true) {
  return useQuery({
    queryKey: sessionKeys.list(params),
    queryFn: ({ signal }) => sessionApi.list(params, signal),
    enabled,
    staleTime: 0,
    refetchOnMount: "always",
  })
}

export function useStudentSessionHistory(
  studentId: string | undefined,
  page: number,
  size = 10,
) {
  return useQuery({
    queryKey: sessionKeys.studentHistory(studentId ?? "", page, size),
    queryFn: ({ signal }) =>
      sessionApi.studentHistory(studentId!, page, size, signal),
    enabled: Boolean(studentId),
    staleTime: 0,
    refetchOnMount: "always",
  })
}

export function useSessionStatistics(
  params: SessionStatisticsParams,
  enabled = true,
) {
  return useQuery({
    queryKey: sessionKeys.statisticsFor(params),
    queryFn: ({ signal }) => sessionApi.statistics(params, signal),
    enabled,
    staleTime: 0,
    refetchOnMount: "always",
  })
}

export function useProfessionalSession(id: string | undefined) {
  return useQuery({
    queryKey: sessionKeys.detail(id ?? ""),
    queryFn: ({ signal }) => sessionApi.detail(id!, signal),
    enabled: Boolean(id),
    staleTime: 0,
    refetchOnMount: "always",
  })
}

function invalidateDerived(client: ReturnType<typeof useQueryClient>) {
  void client.invalidateQueries({ queryKey: sessionKeys.lists() })
  void client.invalidateQueries({ queryKey: sessionKeys.studentHistories() })
  void client.invalidateQueries({ queryKey: sessionKeys.statistics() })
}

export function useCreateSessionMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: sessionApi.create,
    onSuccess: (session) => {
      if (session.id)
        client.setQueryData(sessionKeys.detail(session.id), session)
      invalidateDerived(client)
    },
  })
}

export function useUpdateSessionMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({ id, input }: { id: string; input: UpdateSessionInput }) =>
      sessionApi.update(id, input),
    onSuccess: (session) => {
      if (session.id)
        client.setQueryData(sessionKeys.detail(session.id), session)
      invalidateDerived(client)
    },
  })
}

export function useArchiveSessionMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: sessionApi.archive,
    onSuccess: async (_result, id) => {
      client.removeQueries({ queryKey: sessionKeys.detail(id), exact: true })
      await client.invalidateQueries({ queryKey: sessionKeys.lists() })
      void client.invalidateQueries({
        queryKey: sessionKeys.studentHistories(),
      })
      void client.invalidateQueries({ queryKey: sessionKeys.statistics() })
    },
  })
}
