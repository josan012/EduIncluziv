import { useMemo } from "react"

import {
  type EduRole,
  hasPermission,
  hasRole,
  type PermissionName,
} from "@/features/auth/authorization"
import { useAuth } from "@/features/auth/AuthProvider"

export function usePermissions() {
  const { user } = useAuth()
  return useMemo(
    () => ({
      hasRole: (roles: readonly EduRole[]) => hasRole(user, roles),
      can: (permission: PermissionName) => hasPermission(user, permission),
    }),
    [user],
  )
}
