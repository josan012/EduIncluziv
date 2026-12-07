import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query"

import {
  documentApi,
  type DocumentCategory,
  type DocumentUploadProgress,
} from "@/features/documents/documentApi"
import { dossierKeys } from "@/features/dossier/dossierQueries"

export const documentKeys = {
  all: ["documents"] as const,
  lists: () => [...documentKeys.all, "student-list"] as const,
  list: (studentId: string, page: number, size: number) =>
    [...documentKeys.lists(), studentId, page, size] as const,
  details: () => [...documentKeys.all, "metadata"] as const,
  detail: (documentId: string) =>
    [...documentKeys.details(), documentId] as const,
}

export function useStudentDocuments(
  studentId: string | undefined,
  page: number,
  size = 25,
) {
  return useQuery({
    queryKey: documentKeys.list(studentId ?? "", page, size),
    queryFn: ({ signal }) =>
      documentApi.listForStudent(studentId!, page, size, signal),
    enabled: Boolean(studentId),
    staleTime: 0,
    gcTime: 0,
    refetchOnMount: "always",
  })
}

export function useDocumentMetadata(documentId: string | undefined) {
  return useQuery({
    queryKey: documentKeys.detail(documentId ?? ""),
    queryFn: ({ signal }) => documentApi.metadata(documentId!, signal),
    enabled: Boolean(documentId),
    staleTime: 0,
    gcTime: 0,
    refetchOnMount: "always",
  })
}

export function useUploadDocumentMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (input: {
      studentId: string
      category: DocumentCategory
      file: File
      signal: AbortSignal
      onProgress: (progress: DocumentUploadProgress) => void
    }) =>
      documentApi.upload(input.studentId, input.category, input.file, {
        signal: input.signal,
        onProgress: input.onProgress,
      }),
    gcTime: 0,
    onSuccess: (document, input) => {
      if (document.id)
        client.setQueryData(documentKeys.detail(document.id), document)
      void client.invalidateQueries({
        queryKey: [...documentKeys.lists(), input.studentId],
      })
      void client.invalidateQueries({
        queryKey: dossierKeys.student(input.studentId),
      })
    },
    onSettled: (_data, _error, input) => {
      void client.invalidateQueries({
        queryKey: [...documentKeys.lists(), input.studentId],
      })
    },
  })
}

export function useArchiveDocumentMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (input: { documentId: string; studentId: string }) =>
      documentApi.archive(input.documentId),
    gcTime: 0,
    onSuccess: (_data, input) => {
      client.removeQueries({
        queryKey: documentKeys.detail(input.documentId),
        exact: true,
      })
      void client.invalidateQueries({
        queryKey: [...documentKeys.lists(), input.studentId],
      })
      void client.invalidateQueries({
        queryKey: dossierKeys.student(input.studentId),
      })
    },
  })
}

export function useManualReleaseDocumentMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (input: { documentId: string; studentId: string }) =>
      documentApi.manuallyRelease(input.documentId),
    gcTime: 0,
    onSuccess: (document, input) => {
      if (document.id)
        client.setQueryData(documentKeys.detail(document.id), document)
      void client.invalidateQueries({
        queryKey: [...documentKeys.lists(), input.studentId],
      })
      void client.invalidateQueries({
        queryKey: dossierKeys.student(input.studentId),
      })
    },
  })
}
