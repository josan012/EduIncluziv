import type { ComponentProps } from "react"
import { useTranslation } from "react-i18next"

import { Badge } from "@/shared/ui/badge"

const statusVariants = {
  active: "success",
  completed: "success",
  available: "success",
  draft: "secondary",
  pending: "warning",
  archived: "secondary",
  unavailable: "destructive",
  quarantined: "destructive",
  notScanned: "warning",
  success: "success",
  warning: "warning",
  information: "information",
} as const
type Status = keyof typeof statusVariants
const styles: Record<string, string> = {
  success: "border-transparent bg-success text-success-foreground",
  warning: "border-transparent bg-warning text-warning-foreground",
  information: "border-transparent bg-information text-information-foreground",
}
export function StatusBadge({
  status,
  className,
}: {
  status: Status
  className?: string
}) {
  const { t } = useTranslation("common")
  const variant = statusVariants[status]
  const label = t(`status.${status === "notScanned" ? "notScanned" : status}`)
  return (
    <Badge
      aria-label={`${t("states.status")}: ${label}`}
      className={`${styles[variant] ?? ""} ${className ?? ""}`}
      variant={
        variant === "success" ||
        variant === "warning" ||
        variant === "information"
          ? "outline"
          : (variant as ComponentProps<typeof Badge>["variant"])
      }
    >
      {label}
    </Badge>
  )
}
