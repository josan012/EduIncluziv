import {
  useInfiniteQuery,
  useMutation,
  useQuery,
  useQueryClient,
} from "@tanstack/react-query"

import type {
  EducationPlanListParams,
  ProgressListParams,
} from "@/features/education-plans/educationPlanApi"
import { educationPlanApi } from "@/features/education-plans/educationPlanApi"

export const educationPlanKeys = {
  all: ["education-plans"] as const,
  lists: () => [...educationPlanKeys.all, "list"] as const,
  list: (params: EducationPlanListParams) =>
    [...educationPlanKeys.lists(), params] as const,
  details: () => [...educationPlanKeys.all, "detail"] as const,
  detail: (id: string) => [...educationPlanKeys.details(), id] as const,
  objectives: (planId: string) =>
    [...educationPlanKeys.all, "objectives", planId] as const,
  progress: (objectiveId: string, params: ProgressListParams) =>
    [...educationPlanKeys.all, "progress", objectiveId, params] as const,
  progressHistory: (objectiveId: string) =>
    [...educationPlanKeys.all, "progress", objectiveId] as const,
}

export function useEducationPlans(
  params: EducationPlanListParams,
  enabled = true,
) {
  return useQuery({
    queryKey: educationPlanKeys.list(params),
    queryFn: ({ signal }) => educationPlanApi.list(params, signal),
    enabled,
    staleTime: 0,
    refetchOnMount: "always",
  })
}

export function useEducationPlan(id: string | undefined) {
  return useQuery({
    queryKey: educationPlanKeys.detail(id ?? ""),
    queryFn: ({ signal }) => educationPlanApi.detail(id!, signal),
    enabled: Boolean(id),
    staleTime: 0,
    refetchOnMount: "always",
  })
}

export function useEducationPlanObjectives(
  planId: string | undefined,
  enabled = true,
) {
  return useQuery({
    queryKey: educationPlanKeys.objectives(planId ?? ""),
    queryFn: ({ signal }) => educationPlanApi.objectives(planId!, signal),
    enabled: Boolean(planId) && enabled,
    staleTime: 0,
    refetchOnMount: "always",
  })
}

export function useObjectiveProgress(objectiveId: string | undefined) {
  return useInfiniteQuery({
    queryKey: educationPlanKeys.progressHistory(objectiveId ?? ""),
    queryFn: ({ pageParam, signal }) =>
      educationPlanApi.progress(
        objectiveId!,
        { page: pageParam, size: 10 },
        signal,
      ),
    enabled: Boolean(objectiveId),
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

export function useCreateEducationPlanMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: educationPlanApi.create,
    onSuccess: (plan) => {
      if (plan.id) client.setQueryData(educationPlanKeys.detail(plan.id), plan)
      void client.invalidateQueries({ queryKey: educationPlanKeys.lists() })
    },
  })
}

export function useUpdateEducationPlanMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({
      id,
      input,
    }: {
      id: string
      input: Parameters<typeof educationPlanApi.update>[1]
    }) => educationPlanApi.update(id, input),
    onSuccess: (plan) => {
      if (plan.id) client.setQueryData(educationPlanKeys.detail(plan.id), plan)
      void client.invalidateQueries({ queryKey: educationPlanKeys.lists() })
    },
  })
}

export function usePlanTransitionMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({
      id,
      input,
    }: {
      id: string
      input: Parameters<typeof educationPlanApi.transition>[1]
    }) => educationPlanApi.transition(id, input),
    onSuccess: (plan) => {
      if (plan.id) client.setQueryData(educationPlanKeys.detail(plan.id), plan)
      void client.invalidateQueries({ queryKey: educationPlanKeys.lists() })
      if (plan.id)
        void client.invalidateQueries({
          queryKey: educationPlanKeys.objectives(plan.id),
        })
    },
  })
}

export function useCreateObjectiveMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({
      planId,
      input,
    }: {
      planId: string
      input: Parameters<typeof educationPlanApi.createObjective>[1]
    }) => educationPlanApi.createObjective(planId, input),
    onSuccess: (_objective, { planId }) =>
      client.invalidateQueries({
        queryKey: educationPlanKeys.objectives(planId),
      }),
  })
}

export function useUpdateObjectiveMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({
      id,
      input,
    }: {
      planId: string
      id: string
      input: Parameters<typeof educationPlanApi.updateObjective>[1]
    }) => educationPlanApi.updateObjective(id, input),
    onSuccess: (_objective, { planId }) =>
      client.invalidateQueries({
        queryKey: educationPlanKeys.objectives(planId),
      }),
  })
}

export function useAddProgressMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({
      id,
      input,
    }: {
      id: string
      input: Parameters<typeof educationPlanApi.addProgress>[1]
    }) => educationPlanApi.addProgress(id, input),
    onSuccess: (_entry, { id }) =>
      client.invalidateQueries({
        queryKey: educationPlanKeys.progressHistory(id),
      }),
  })
}
