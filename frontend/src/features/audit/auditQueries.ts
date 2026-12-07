import { useQuery } from "@tanstack/react-query"

import { auditApi, type AuditQuery } from "@/features/audit/auditApi"
import { ApiError } from "@/shared/api/normalizeApiError"

export const auditKeys = {
  all: ["audit-events"] as const,
  list: (query: AuditQuery) => [...auditKeys.all, query] as const,
}

export function useAuditEvents(
  query: AuditQuery,
  options: { enabled?: boolean; onForbidden?: () => void } = {},
) {
  return useQuery({
    queryKey: auditKeys.list(query),
    queryFn: async ({ signal }) => {
      try {
        return await auditApi.list(query, signal)
      } catch (error) {
        if (error instanceof ApiError && error.status === 403) {
          options.onForbidden?.()
        }
        throw error
      }
    },
    enabled: options.enabled,
    staleTime: 0,
    gcTime: 0,
    retry: false,
  })
}
