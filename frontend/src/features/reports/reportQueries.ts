import {
  useInfiniteQuery,
  useMutation,
  useQuery,
  useQueryClient,
} from "@tanstack/react-query"

import { reportApi, type ReportListParams } from "@/features/reports/reportApi"

export const reportKeys = {
  all: ["reports"] as const,
  lists: () => [...reportKeys.all, "list"] as const,
  studentOptions: (query: string) =>
    [...reportKeys.all, "student-options", query] as const,
  studentLists: (studentId?: string) =>
    [...reportKeys.lists(), studentId ?? "all"] as const,
  list: (params: ReportListParams) =>
    [
      ...reportKeys.studentLists(params.studentId),
      params.type ?? null,
      params.period ?? null,
      params.page,
      params.size,
    ] as const,
}

export function useReportStudentOptions(query: string) {
  return useInfiniteQuery({
    queryKey: reportKeys.studentOptions(query),
    queryFn: ({ pageParam, signal }) =>
      reportApi.students(query, pageParam, signal),
    enabled: query.length > 0,
    initialPageParam: 0,
    getNextPageParam: (last) =>
      last.number != null &&
      last.totalPages != null &&
      last.number + 1 < last.totalPages
        ? last.number + 1
        : undefined,
    staleTime: 0,
    refetchOnMount: "always",
  })
}

export function useReports(params: ReportListParams, enabled = true) {
  return useQuery({
    queryKey: reportKeys.list(params),
    queryFn: ({ signal }) => reportApi.list(params, signal),
    enabled,
    staleTime: 0,
    gcTime: 0,
    refetchOnMount: "always",
  })
}

export function useCreateReportMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: reportApi.create,
    gcTime: 0,
    onSuccess: () =>
      void client.invalidateQueries({ queryKey: reportKeys.lists() }),
  })
}

export function useArchiveReportMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: reportApi.archive,
    gcTime: 0,
    onSuccess: () =>
      void client.invalidateQueries({ queryKey: reportKeys.lists() }),
  })
}
