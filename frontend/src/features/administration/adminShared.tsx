import { useQueryClient } from "@tanstack/react-query"
import { useEffect } from "react"
import { useTranslation } from "react-i18next"
import { useNavigate } from "react-router"

import { adminKeys } from "@/features/administration/adminQueries"
import { ApiError } from "@/shared/api/normalizeApiError"
import { ErrorState } from "@/shared/components/States"
import { Badge } from "@/shared/ui/badge"

export function AdminError({
  error,
  onRetry,
}: {
  error: unknown
  onRetry?: () => void
}) {
  const { t } = useTranslation("common")
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  useEffect(() => {
    if (!(error instanceof ApiError) || error.kind !== "forbidden") return
    navigate("/forbidden", { replace: true })
    const cleanupTimer = window.setTimeout(() => {
      queryClient.removeQueries({ queryKey: adminKeys.all })
    }, 0)
    return () => window.clearTimeout(cleanupTimer)
  }, [error, navigate, queryClient])
  if (!(error instanceof ApiError)) return <ErrorState />
  if (error.kind === "forbidden")
    return (
      <ErrorState
        title={t("states.forbiddenTitle")}
        description={t("states.forbiddenDescription")}
        onRetry={onRetry}
      />
    )
  return (
    <ErrorState
      description={
        error.kind === "conflict"
          ? error.code === "LAST_ADMIN_ROLE" ||
            error.code === "LAST_ADMIN_SUSPENSION"
            ? t("admin.lastAdministrator")
            : error.code === "SELF_SUSPENSION_NOT_ALLOWED"
              ? t("admin.selfSuspension")
              : error.code === "ACCOUNT_NOT_SUSPENDED"
                ? t("admin.notSuspended")
                : error.code === "CLASS_ALREADY_EXISTS"
                  ? t("admin.duplicateClass")
                  : t("admin.conflict")
          : error.kind === "validation"
            ? t("admin.validation")
            : undefined
      }
      onRetry={onRetry}
    />
  )
}

export function AccountRoleBadge({
  value,
  kind,
}: {
  value: string
  kind: "role" | "status"
}) {
  const { t } = useTranslation("common")
  const tone =
    kind === "status" && value === "SUSPENDED"
      ? "border-destructive text-destructive"
      : kind === "status" && value === "ACTIVE"
        ? "border-success text-success"
        : ""
  const label =
    kind === "role" ? t(`admin.roles.${value}`) : t(`admin.statuses.${value}`)
  return (
    <Badge variant="outline" className={tone}>
      {label}
    </Badge>
  )
}
