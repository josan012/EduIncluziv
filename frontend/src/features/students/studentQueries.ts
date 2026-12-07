import {
  useInfiniteQuery,
  useMutation,
  useQuery,
  useQueryClient,
} from "@tanstack/react-query"

import { dashboardKeys } from "@/features/dashboard/dashboardQueries"
import type {
  StudentListParams,
  StudentUpdateInput,
} from "@/features/students/studentApi"
import { studentApi } from "@/features/students/studentApi"

export const studentKeys = {
  all: ["students"] as const,
  lists: () => [...studentKeys.all, "list"] as const,
  list: (params: StudentListParams) =>
    [...studentKeys.lists(), params] as const,
  details: () => [...studentKeys.all, "detail"] as const,
  detail: (id: string) => [...studentKeys.details(), id] as const,
  classes: () => [...studentKeys.all, "classes"] as const,
  options: (query: string, assignedOnly: boolean) =>
    [...studentKeys.all, "options", query, assignedOnly] as const,
}

export function useStudents(params: StudentListParams) {
  return useQuery({
    queryKey: studentKeys.list(params),
    queryFn: ({ signal }) => studentApi.list(params, signal),
    staleTime: 0,
    refetchOnMount: "always",
  })
}

export function useStudent(id: string | undefined) {
  return useQuery({
    queryKey: studentKeys.detail(id ?? ""),
    queryFn: ({ signal }) => studentApi.detail(id!, signal),
    enabled: Boolean(id),
    staleTime: 0,
    refetchOnMount: "always",
  })
}

export function useStudentClasses() {
  return useInfiniteQuery({
    queryKey: studentKeys.classes(),
    queryFn: ({ pageParam, signal }) => studentApi.classes(pageParam, signal),
    initialPageParam: 0,
    getNextPageParam: (lastPage) =>
      lastPage.number != null &&
      lastPage.totalPages != null &&
      lastPage.number + 1 < lastPage.totalPages
        ? lastPage.number + 1
        : undefined,
  })
}

export function useAuthorizedStudentOptions(
  query: string,
  assignedOnly = true,
) {
  return useInfiniteQuery({
    queryKey: studentKeys.options(query, assignedOnly),
    queryFn: ({ pageParam, signal }) =>
      studentApi.list(
        {
          query,
          assignedOnly,
          includeArchived: false,
          page: pageParam,
          size: 10,
        },
        signal,
      ),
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

export function useCreateStudentMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: studentApi.create,
    onSuccess: (student) => {
      if (student.id)
        client.setQueryData(studentKeys.detail(student.id), student)
      // Filtered/page-counted lists are server-owned; do not synthesize totals.
      void client.invalidateQueries({ queryKey: studentKeys.lists() })
      void client.invalidateQueries({ queryKey: dashboardKeys.current() })
    },
  })
}

export function useUpdateStudentMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({ id, input }: { id: string; input: StudentUpdateInput }) =>
      studentApi.update(id, input),
    onSuccess: (student) => {
      if (student.id)
        client.setQueryData(studentKeys.detail(student.id), student)
      // Status/class changes can move a record between filtered server pages.
      void client.invalidateQueries({ queryKey: studentKeys.lists() })
      void client.invalidateQueries({ queryKey: dashboardKeys.current() })
    },
  })
}

export function useArchiveStudentMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: studentApi.archive,
    onSuccess: (student) => {
      if (student.id)
        client.setQueryData(studentKeys.detail(student.id), student)
      // Archiving changes list membership and all server-derived page counts.
      void client.invalidateQueries({ queryKey: studentKeys.lists() })
      void client.invalidateQueries({ queryKey: dashboardKeys.current() })
    },
  })
}
