import type { components } from "@/shared/api/generated/schema"
import { httpClient } from "@/shared/api/httpClient"

export type StudentDossier = components["schemas"]["StudentDossierResponse"]

export const dossierApi = {
  async get(studentId: string, page: number, signal?: AbortSignal) {
    const { data } = await httpClient.get<StudentDossier>(
      `/students/${encodeURIComponent(studentId)}/dossier`,
      { params: { page }, signal },
    )
    return data
  },
}
