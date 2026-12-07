import type { components } from "@/shared/api/generated/schema"
import { httpClient } from "@/shared/api/httpClient"
import { ApiError } from "@/shared/api/normalizeApiError"
import {
  downloadPrivateFile,
  type PrivateFileDownload,
} from "@/shared/api/privateFiles"

export type Regulation = components["schemas"]["RegulationResponse"]
export type RegulationPage = components["schemas"]["PageRegulationResponse"]
export type RegulationMetadataRequest =
  components["schemas"]["RegulationMetadataRequest"]
export type RegulationCategory = NonNullable<Regulation["category"]>
export type EduRole = NonNullable<Regulation["visibleRoles"]>[number]
export type RegulationVisibleRole = Exclude<EduRole, "ADMIN">

export const regulationCategories: readonly RegulationCategory[] = [
  "REGULATION",
  "LEGISLATION",
  "JOB_DESCRIPTION",
  "METHODOLOGY",
  "PROFESSIONAL_GUIDE",
]

export const regulationVisibleRoles: readonly RegulationVisibleRole[] = [
  "PSYCHOLOGIST",
  "PSYCHOPEDAGOGUE",
  "SUPPORT_TEACHER",
  "NO_ROLE",
]

export interface RegulationListParams {
  category?: RegulationCategory
  title?: string
  page: number
  size: number
}

export const regulationApi = {
  async list(params: RegulationListParams, signal?: AbortSignal) {
    const { data } = await httpClient.get<RegulationPage>("/regulations", {
      params,
      signal,
    })
    return data
  },

  async get(regulationId: string, signal?: AbortSignal) {
    const { data } = await httpClient.get<Regulation>(
      `/regulations/${encodeURIComponent(regulationId)}`,
      { signal },
    )
    return data
  },

  async create(request: RegulationMetadataRequest, file: File) {
    const form = new FormData()
    form.append("title", request.title ?? "")
    form.append("description", request.description ?? "")
    if (request.category) form.append("category", request.category)
    if (request.effectiveFrom)
      form.append("effectiveFrom", request.effectiveFrom)
    if (request.effectiveTo) form.append("effectiveTo", request.effectiveTo)
    request.visibleRoles?.forEach((role) => form.append("visibleRoles", role))
    form.append("file", file, file.name)
    const { data } = await httpClient.post<Regulation>("/regulations", form)
    return data
  },

  async update(regulationId: string, request: RegulationMetadataRequest) {
    const { data } = await httpClient.put<Regulation>(
      `/regulations/${encodeURIComponent(regulationId)}`,
      request,
    )
    return data
  },

  async archive(regulationId: string) {
    await httpClient.post<void>(
      `/regulations/${encodeURIComponent(regulationId)}/archive`,
    )
  },

  async download(
    regulation: Regulation,
    signal?: AbortSignal,
  ): Promise<PrivateFileDownload> {
    if (!regulation.id || regulation.mediaType !== "application/pdf") {
      throw new ApiError(
        undefined,
        "UNSUPPORTED_REGULATION_MEDIA_TYPE",
        "unknown",
      )
    }
    const download = await downloadPrivateFile(
      `/regulations/${encodeURIComponent(regulation.id)}/content`,
      signal,
      "application/pdf",
      "application/pdf",
    )
    if (!(await hasPdfSignature(download.blob))) {
      throw new ApiError(undefined, "INVALID_REGULATION_PDF", "unknown")
    }
    return download
  },
}

function hasPdfSignature(blob: Blob): Promise<boolean> {
  return new Promise((resolve) => {
    const reader = new FileReader()
    reader.onload = () => resolve(reader.result === "%PDF-")
    reader.onerror = () => resolve(false)
    reader.readAsText(blob.slice(0, 5))
  })
}
