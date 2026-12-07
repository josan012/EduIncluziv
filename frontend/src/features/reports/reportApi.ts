import type { components } from "@/shared/api/generated/schema"
import { httpClient } from "@/shared/api/httpClient"
import { ApiError } from "@/shared/api/normalizeApiError"
import {
  downloadPrivateFile,
  type PrivateFileDownload,
} from "@/shared/api/privateFiles"

export type ReportType = NonNullable<
  components["schemas"]["ReportMetadataResponse"]["type"]
>
export type ReportPeriod = NonNullable<
  components["schemas"]["ReportMetadataResponse"]["period"]
>
export type ReportStatus = NonNullable<
  components["schemas"]["ReportMetadataResponse"]["status"]
>
export type ReportMetadata = components["schemas"]["ReportMetadataResponse"]
export type ReportPage = components["schemas"]["PageReportMetadataResponse"]
export type CreateReportRequest = components["schemas"]["CreateReportRequest"]
export type ReportStudentOption =
  components["schemas"]["ReportStudentOptionResponse"]
export type ReportStudentPage =
  components["schemas"]["PageReportStudentOptionResponse"]

export interface ReportListParams {
  studentId?: string
  type?: ReportType
  period?: ReportPeriod
  page: number
  size: number
}

export const reportTypes: readonly ReportType[] = [
  "PSYCHOLOGICAL",
  "PSYCHOPEDAGOGICAL",
  "SUPPORT_TEACHER",
  "INSTITUTIONAL",
]

export const reportPeriods: readonly ReportPeriod[] = [
  "WEEKLY",
  "MONTHLY",
  "SEMESTER",
  "ANNUAL",
]

export function reportTypeForRole(
  role?: string | null,
): ReportType | undefined {
  switch (role) {
    case "PSYCHOLOGIST":
      return "PSYCHOLOGICAL"
    case "PSYCHOPEDAGOGUE":
      return "PSYCHOPEDAGOGICAL"
    case "SUPPORT_TEACHER":
      return "SUPPORT_TEACHER"
    default:
      return undefined
  }
}

export const reportApi = {
  async list(params: ReportListParams, signal?: AbortSignal) {
    const { data } = await httpClient.get<ReportPage>("/reports", {
      params: {
        studentId: params.studentId,
        type: params.type,
        period: params.period,
        page: params.page,
        size: params.size,
      },
      signal,
    })
    return data
  },

  async create(request: CreateReportRequest) {
    const { data } = await httpClient.post<ReportMetadata>("/reports", request)
    return data
  },

  async students(query: string, page: number, signal?: AbortSignal) {
    const { data } = await httpClient.get<ReportStudentPage>(
      "/reports/students",
      {
        params: { query, page, size: 10 },
        signal,
      },
    )
    return data
  },

  async download(
    reportId: string,
    signal?: AbortSignal,
  ): Promise<PrivateFileDownload> {
    const download = await downloadPrivateFile(
      `/reports/${encodeURIComponent(reportId)}/file`,
      signal,
      "application/pdf",
      "application/pdf",
    )
    if (!(await hasPdfSignature(download.blob))) {
      throw new ApiError(undefined, "INVALID_REPORT_PDF", "unknown")
    }
    return download
  },

  async archive(reportId: string) {
    await httpClient.post<void>(
      `/reports/${encodeURIComponent(reportId)}/archive`,
    )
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
