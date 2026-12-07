import type { ReactNode } from "react"
import { useTranslation } from "react-i18next"
import { Navigate, Outlet, useLocation } from "react-router"

import type { EduRole, PermissionName } from "@/features/auth/authorization"
import { useAuth } from "@/features/auth/AuthProvider"
import { usePermissions } from "@/features/auth/usePermissions"
import { ErrorState, LoadingState } from "@/shared/components/States"

export function ProtectedRoute() {
  const { t } = useTranslation("common")
  const auth = useAuth()
  const location = useLocation()

  if (auth.state === "bootstrapping") return <LoadingState />
  if (auth.state === "unavailable") {
    return (
      <ErrorState
        description={t("auth.errors.unavailable")}
        onRetry={() => void auth.refresh()}
      />
    )
  }
  if (auth.state === "unauthenticated") {
    return <Navigate to="/login" replace state={{ from: location.pathname }} />
  }
  const accountRoute = location.pathname.startsWith("/account/")
  const noRoleAccessibleRoute =
    location.pathname === "/notifications" ||
    location.pathname === "/content/blog" ||
    location.pathname.startsWith("/content/blog/") ||
    location.pathname === "/content/regulations" ||
    location.pathname.startsWith("/content/regulations/")
  if (
    (!auth.user?.role || auth.user.role === "NO_ROLE") &&
    location.pathname !== "/waiting-for-role" &&
    !accountRoute &&
    !noRoleAccessibleRoute
  ) {
    return <Navigate to="/waiting-for-role" replace />
  }
  if (
    auth.user?.role &&
    auth.user.role !== "NO_ROLE" &&
    location.pathname === "/waiting-for-role"
  ) {
    return <Navigate to="/" replace />
  }
  return <Outlet />
}

export function PublicOnlyRoute({ children }: { children: ReactNode }) {
  const auth = useAuth()
  if (auth.state === "bootstrapping") return <LoadingState />
  if (auth.state === "authenticated") {
    return (
      <Navigate
        to={auth.user?.role === "NO_ROLE" ? "/waiting-for-role" : "/"}
        replace
      />
    )
  }
  return children
}

export function PermissionGuard({
  permission,
  roles,
  children,
}: {
  permission?: PermissionName
  roles?: readonly EduRole[]
  children: ReactNode
}) {
  const permissions = usePermissions()
  const allowed = permission
    ? permissions.can(permission)
    : roles
      ? permissions.hasRole(roles)
      : false
  return allowed ? children : <Navigate to="/forbidden" replace />
}

export function Can({
  permission,
  roles,
  children,
}: {
  permission?: PermissionName
  roles?: readonly EduRole[]
  children: ReactNode
}) {
  const permissions = usePermissions()
  const allowed = permission
    ? permissions.can(permission)
    : roles
      ? permissions.hasRole(roles)
      : false
  return allowed ? children : null
}
