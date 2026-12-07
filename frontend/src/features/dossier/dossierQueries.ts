import { useQuery } from "@tanstack/react-query"

import { dossierApi } from "@/features/dossier/dossierApi"

export const dossierKeys = {
  all: ["student-dossier"] as const,
  student: (studentId: string) => [...dossierKeys.all, studentId] as const,
  page: (studentId: string, page: number) =>
    [...dossierKeys.student(studentId), page] as const,
}

export function useStudentDossier(studentId: string | undefined, page: number) {
  return useQuery({
    queryKey: dossierKeys.page(studentId ?? "", page),
    queryFn: ({ signal }) => dossierApi.get(studentId!, page, signal),
    enabled: Boolean(studentId),
    staleTime: 0,
    gcTime: 0,
    refetchOnMount: "always",
  })
}
