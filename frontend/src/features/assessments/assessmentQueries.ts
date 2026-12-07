import {
  useInfiniteQuery,
  useMutation,
  useQuery,
  useQueryClient,
} from "@tanstack/react-query"

import type {
  AssessmentListParams,
  UpdateAssessmentInput,
} from "@/features/assessments/assessmentApi"
import { assessmentApi } from "@/features/assessments/assessmentApi"

export const assessmentKeys = {
  all: ["assessments"] as const,
  lists: () => [...assessmentKeys.all, "list"] as const,
  list: (params: AssessmentListParams) =>
    [...assessmentKeys.lists(), params] as const,
  studentHistory: (
    studentId: string,
    params: Omit<AssessmentListParams, "studentId">,
  ) => [...assessmentKeys.all, "student", studentId, params] as const,
  previous: (studentId: string) =>
    [...assessmentKeys.all, "previous", studentId] as const,
  details: () => [...assessmentKeys.all, "detail"] as const,
  detail: (id: string) => [...assessmentKeys.details(), id] as const,
}

export function useAssessments(params: AssessmentListParams, enabled = true) {
  return useQuery({
    queryKey: assessmentKeys.list(params),
    queryFn: ({ signal }) => assessmentApi.list(params, signal),
    enabled,
    staleTime: 0,
    refetchOnMount: "always",
  })
}

export function useStudentAssessmentHistory(
  studentId: string | undefined,
  page: number,
  size = 10,
) {
  const params: Omit<AssessmentListParams, "studentId"> = {
    includeArchived: false,
    page,
    size,
  }
  return useQuery({
    queryKey: assessmentKeys.studentHistory(studentId ?? "", params),
    queryFn: ({ signal }) =>
      assessmentApi.studentHistory(studentId!, params, signal),
    enabled: Boolean(studentId),
    staleTime: 0,
    refetchOnMount: "always",
  })
}

export function usePreviousAssessments(
  studentId: string | undefined,
  enabled = true,
) {
  return useInfiniteQuery({
    queryKey: assessmentKeys.previous(studentId ?? ""),
    queryFn: ({ pageParam, signal }) =>
      assessmentApi.studentHistory(
        studentId!,
        { includeArchived: true, page: pageParam, size: 25 },
        signal,
      ),
    enabled: Boolean(studentId) && enabled,
    initialPageParam: 0,
    getNextPageParam: (last) =>
      last.number != null &&
      last.totalPages != null &&
      last.number + 1 < last.totalPages
        ? last.number + 1
        : undefined,
  })
}

export function useAssessment(id: string | undefined) {
  return useQuery({
    queryKey: assessmentKeys.detail(id ?? ""),
    queryFn: ({ signal }) => assessmentApi.detail(id!, signal),
    enabled: Boolean(id),
    staleTime: 0,
    refetchOnMount: "always",
  })
}

function invalidateStudentHistory(
  client: ReturnType<typeof useQueryClient>,
  studentId?: string,
) {
  if (studentId) {
    void client.invalidateQueries({
      queryKey: [...assessmentKeys.all, "student", studentId],
    })
    void client.invalidateQueries({
      queryKey: assessmentKeys.previous(studentId),
    })
  }
}

export function useCreateAssessmentMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: assessmentApi.create,
    onSuccess: (assessment) => {
      if (assessment.id)
        client.setQueryData(assessmentKeys.detail(assessment.id), assessment)
      void client.invalidateQueries({ queryKey: assessmentKeys.lists() })
      invalidateStudentHistory(client, assessment.studentId)
    },
  })
}

export function useUpdateAssessmentMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({ id, input }: { id: string; input: UpdateAssessmentInput }) =>
      assessmentApi.update(id, input),
    onSuccess: (assessment) => {
      if (assessment.id)
        client.setQueryData(assessmentKeys.detail(assessment.id), assessment)
      void client.invalidateQueries({ queryKey: assessmentKeys.lists() })
      invalidateStudentHistory(client, assessment.studentId)
    },
  })
}

export function useArchiveAssessmentMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: assessmentApi.archive,
    onSuccess: async (_result, id) => {
      client.removeQueries({ queryKey: assessmentKeys.detail(id), exact: true })
      await client.invalidateQueries({ queryKey: assessmentKeys.lists() })
      void client.invalidateQueries({
        queryKey: [...assessmentKeys.all, "student"],
      })
      void client.invalidateQueries({
        queryKey: [...assessmentKeys.all, "previous"],
      })
    },
  })
}
