import {
  keepPreviousData,
  useMutation,
  useQuery,
  useQueryClient,
} from "@tanstack/react-query"

import { adminApi } from "@/features/administration/adminApi"
import { dashboardKeys } from "@/features/dashboard/dashboardQueries"

export const adminKeys = {
  all: ["admin"] as const,
  users: () => [...adminKeys.all, "users"] as const,
  userList: (params: { query?: string; page: number; size: number }) =>
    [...adminKeys.users(), params] as const,
  user: (id: string) => [...adminKeys.users(), "detail", id] as const,
  classes: () => [...adminKeys.all, "classes"] as const,
  classList: (params: { academicYear?: string; page: number; size: number }) =>
    [...adminKeys.classes(), params] as const,
  assignments: (studentId: string) =>
    [...adminKeys.all, "assignments", studentId] as const,
}

export function useAdminUsers(params: {
  query?: string
  page: number
  size: number
}) {
  return useQuery({
    queryKey: adminKeys.userList(params),
    queryFn: ({ signal }) => adminApi.users(params, signal),
    placeholderData: keepPreviousData,
  })
}
export function useAdminUser(id: string | undefined) {
  return useQuery({
    queryKey: adminKeys.user(id ?? ""),
    queryFn: ({ signal }) => adminApi.user(id!, signal),
    enabled: Boolean(id),
  })
}
export function useUserRoleMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({
      id,
      role,
    }: {
      id: string
      role: Parameters<typeof adminApi.changeRole>[1]
    }) => adminApi.changeRole(id, role),
    onSuccess: (user) => {
      client.setQueryData(adminKeys.user(user.id ?? ""), user)
      void client.invalidateQueries({ queryKey: adminKeys.users() })
      void client.invalidateQueries({ queryKey: dashboardKeys.current() })
    },
  })
}
export function useCreateUserMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: adminApi.createUser,
    onSuccess: () =>
      void client.invalidateQueries({ queryKey: adminKeys.users() }),
  })
}
export function useUserStatusMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({
      id,
      action,
    }: {
      id: string
      action: "suspend" | "reactivate"
    }) =>
      action === "suspend" ? adminApi.suspend(id) : adminApi.reactivate(id),
    onSuccess: (user) => {
      client.setQueryData(adminKeys.user(user.id ?? ""), user)
      void client.invalidateQueries({ queryKey: adminKeys.users() })
      void client.invalidateQueries({ queryKey: dashboardKeys.current() })
    },
  })
}
export function useAdminClasses(params: {
  academicYear?: string
  page: number
  size: number
}) {
  return useQuery({
    queryKey: adminKeys.classList(params),
    queryFn: ({ signal }) => adminApi.classes(params, signal),
    placeholderData: keepPreviousData,
  })
}
export function useSaveClassMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({
      id,
      input,
    }: {
      id?: string
      input: Parameters<typeof adminApi.createClass>[0]
    }) => (id ? adminApi.updateClass(id, input) : adminApi.createClass(input)),
    // Class pages are filtered and server ordered; refetch the affected family.
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: adminKeys.classes() })
    },
  })
}
export function useArchiveClassMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: adminApi.archiveClass,
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: adminKeys.classes() })
    },
  })
}
export function useStudentAssignments(studentId: string | undefined) {
  return useQuery({
    queryKey: adminKeys.assignments(studentId ?? ""),
    queryFn: ({ signal }) => adminApi.assignments(studentId!, signal),
    enabled: Boolean(studentId),
  })
}
export function useAssignSpecialistMutation(studentId: string) {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (specialistUserId: string) =>
      adminApi.assignSpecialist(studentId, specialistUserId),
    onSuccess: (assignment) => {
      client.setQueryData<Awaited<ReturnType<typeof adminApi.assignments>>>(
        adminKeys.assignments(studentId),
        (current) => (current ? [assignment, ...current] : [assignment]),
      )
    },
  })
}
export function useRevokeAssignmentMutation(studentId: string) {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (assignmentId: string) =>
      adminApi.revokeAssignment(studentId, assignmentId),
    onSuccess: () => {
      void client.invalidateQueries({
        queryKey: adminKeys.assignments(studentId),
      })
    },
  })
}
