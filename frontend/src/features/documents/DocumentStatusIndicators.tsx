import { useTranslation } from "react-i18next"

import type {
  DocumentScanStatus,
  DocumentStatus,
} from "@/features/documents/documentApi"
import { Badge } from "@/shared/ui/badge"

export function DocumentStatusBadge({ status }: { status?: DocumentStatus }) {
  const { t } = useTranslation("common")
  return (
    <Badge variant={status === "AVAILABLE" ? "secondary" : "outline"}>
      {status
        ? t(`documents.statuses.${status}`)
        : t("documents.unknownStatus")}
    </Badge>
  )
}

export function DocumentScanStatusBadge({
  status,
}: {
  status?: DocumentScanStatus
}) {
  const { t } = useTranslation("common")
  return (
    <Badge variant={status === "CLEAN" ? "secondary" : "outline"}>
      {status
        ? t(`documents.scanStatuses.${status}`)
        : t("documents.unknownStatus")}
    </Badge>
  )
}
