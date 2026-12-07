import type { UserResponse } from "@/features/auth/authApi"

export type ProfessionalRole =
  "ADMIN" | "PSYCHOLOGIST" | "PSYCHOPEDAGOGUE" | "SUPPORT_TEACHER"
export type EduRole = ProfessionalRole | "NO_ROLE"

export const permissionRoles = {
  dashboard: ["ADMIN", "PSYCHOLOGIST", "PSYCHOPEDAGOGUE", "SUPPORT_TEACHER"],
  professionalRecords: ["PSYCHOLOGIST", "PSYCHOPEDAGOGUE", "SUPPORT_TEACHER"],
  userAdministration: ["ADMIN"],
  auditRead: ["ADMIN"],
  classRead: ["ADMIN", "PSYCHOLOGIST", "PSYCHOPEDAGOGUE", "SUPPORT_TEACHER"],
  institutionalContentRead: [
    "ADMIN",
    "PSYCHOLOGIST",
    "PSYCHOPEDAGOGUE",
    "SUPPORT_TEACHER",
    "NO_ROLE",
  ],
  blogWrite: ["ADMIN", "PSYCHOLOGIST", "PSYCHOPEDAGOGUE", "SUPPORT_TEACHER"],
  notifications: [
    "ADMIN",
    "PSYCHOLOGIST",
    "PSYCHOPEDAGOGUE",
    "SUPPORT_TEACHER",
    "NO_ROLE",
  ],
} as const satisfies Record<string, readonly EduRole[]>

export type PermissionName = keyof typeof permissionRoles

export function hasRole(
  user: UserResponse | undefined,
  roles: readonly EduRole[],
): boolean {
  return Boolean(
    user?.status === "ACTIVE" && user.role && roles.includes(user.role),
  )
}

export function hasPermission(
  user: UserResponse | undefined,
  permission: PermissionName,
): boolean {
  return hasRole(user, permissionRoles[permission])
}
