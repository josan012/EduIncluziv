import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query"

import {
  type Regulation,
  regulationApi,
  type RegulationListParams,
} from "@/features/regulations/regulationApi"

export const regulationKeys = {
  all: ["regulations"] as const,
  lists: () => [...regulationKeys.all, "list"] as const,
  list: (params: RegulationListParams) =>
    [...regulationKeys.lists(), params] as const,
  details: () => [...regulationKeys.all, "detail"] as const,
  detail: (regulationId: string) =>
    [...regulationKeys.details(), regulationId] as const,
}

export function useRegulations(params: RegulationListParams, enabled = true) {
  return useQuery({
    queryKey: regulationKeys.list(params),
    queryFn: ({ signal }) => regulationApi.list(params, signal),
    enabled,
    staleTime: 30_000,
  })
}

export function useRegulation(regulationId: string, enabled = true) {
  return useQuery({
    queryKey: regulationKeys.detail(regulationId),
    queryFn: ({ signal }) => regulationApi.get(regulationId, signal),
    enabled: Boolean(regulationId) && enabled,
    staleTime: 30_000,
  })
}

function updateRegulationCache(
  client: ReturnType<typeof useQueryClient>,
  regulation: Regulation,
) {
  if (regulation.id)
    client.setQueryData(regulationKeys.detail(regulation.id), regulation)
  void client.invalidateQueries({ queryKey: regulationKeys.lists() })
}

export function useCreateRegulation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({
      request,
      file,
    }: {
      request: Parameters<typeof regulationApi.create>[0]
      file: File
    }) => regulationApi.create(request, file),
    onSuccess: (regulation) => updateRegulationCache(client, regulation),
  })
}

export function useUpdateRegulation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({
      regulationId,
      request,
    }: {
      regulationId: string
      request: Parameters<typeof regulationApi.update>[1]
    }) => regulationApi.update(regulationId, request),
    onSuccess: (regulation) => updateRegulationCache(client, regulation),
  })
}

export function useArchiveRegulation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: regulationApi.archive,
    onSuccess: (_result, regulationId) => {
      client.removeQueries({
        queryKey: regulationKeys.detail(regulationId),
        exact: true,
      })
      // Archive returns no representation; discard list snapshots so an
      // archived document cannot remain visible while a stale page refetches.
      client.removeQueries({ queryKey: regulationKeys.lists() })
    },
  })
}
