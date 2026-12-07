import type { components } from "@/shared/api/generated/schema"
import { httpClient } from "@/shared/api/httpClient"

export type AuditPage = components["schemas"]["PageAuditEventResponse"]

export interface AuditQuery {
  actorId?: string
  action?: string
  resourceType?: string
  from?: string
  to?: string
  page: number
  size: number
}

export const auditApi = {
  async list(query: AuditQuery, signal?: AbortSignal): Promise<AuditPage> {
    const { data } = await httpClient.get<AuditPage>("/audit-events", {
      params: query,
      signal,
    })
    return data
  },
}
