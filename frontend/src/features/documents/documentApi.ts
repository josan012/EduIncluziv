import type { components } from "@/shared/api/generated/schema"
import { httpClient } from "@/shared/api/httpClient"
import {
  downloadPrivateFile,
  type PrivateFileDownload,
  savePrivateFile,
} from "@/shared/api/privateFiles"

export type DocumentMetadata = components["schemas"]["DocumentMetadataResponse"]
export type DocumentPage = components["schemas"]["PageDocumentMetadataResponse"]
export type DocumentCategory = NonNullable<DocumentMetadata["category"]>
export type DocumentStatus = NonNullable<DocumentMetadata["status"]>
export type DocumentScanStatus = NonNullable<DocumentMetadata["scanStatus"]>

export const documentCategories: DocumentCategory[] = [
  "STUDENT_RECORD",
  "ASSESSMENT",
  "PROFESSIONAL_SESSION",
  "EDUCATION_PLAN",
  "OTHER",
]

export interface DocumentUploadProgress {
  loaded: number
  total?: number
  percent?: number
}

export type DocumentDownload = PrivateFileDownload

export function savePrivateDocument(
  download: DocumentDownload,
  fallbackFilename: string,
) {
  savePrivateFile(download, fallbackFilename)
}

export const documentApi = {
  async listForStudent(
    studentId: string,
    page: number,
    size = 25,
    signal?: AbortSignal,
  ) {
    const { data } = await httpClient.get<DocumentPage>(
      `/documents/students/${encodeURIComponent(studentId)}`,
      { params: { page, size }, signal },
    )
    return data
  },

  async metadata(documentId: string, signal?: AbortSignal) {
    const { data } = await httpClient.get<DocumentMetadata>(
      `/documents/${encodeURIComponent(documentId)}/metadata`,
      { signal },
    )
    return data
  },

  async upload(
    studentId: string,
    category: DocumentCategory,
    file: File,
    options: {
      signal?: AbortSignal
      onProgress?: (progress: DocumentUploadProgress) => void
    } = {},
  ) {
    const form = new FormData()
    form.append("file", file, file.name)
    const { data } = await httpClient.post<DocumentMetadata>(
      "/documents",
      form,
      {
        params: { studentId, category },
        signal: options.signal,
        onUploadProgress: (event) => {
          options.onProgress?.({
            loaded: event.loaded,
            total: event.total,
            percent: event.progress == null ? undefined : event.progress * 100,
          })
        },
      },
    )
    return data
  },

  async archive(documentId: string) {
    await httpClient.post<void>(
      `/documents/${encodeURIComponent(documentId)}/archive`,
    )
  },

  async manuallyRelease(documentId: string) {
    const { data } = await httpClient.post<DocumentMetadata>(
      `/documents/${encodeURIComponent(documentId)}/manual-release`,
    )
    return data
  },

  async download(documentId: string, signal?: AbortSignal) {
    return downloadPrivateFile(
      `/documents/${encodeURIComponent(documentId)}/content`,
      signal,
      "application/pdf, image/jpeg, image/png",
    )
  },
}
