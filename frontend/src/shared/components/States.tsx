import { AlertCircle, Ban, Inbox, LoaderCircle } from "lucide-react"
import { useTranslation } from "react-i18next"

import { Alert, AlertDescription, AlertTitle } from "@/shared/ui/alert"
import { Button } from "@/shared/ui/button"

export function LoadingState({ label }: { label?: string }) {
  const { t } = useTranslation("common")
  return (
    <div
      className="text-muted-foreground flex min-h-40 flex-col items-center justify-center gap-3 text-sm"
      role="status"
    >
      <LoaderCircle
        aria-hidden="true"
        className="size-5 animate-spin motion-reduce:animate-none"
      />
      <span>{label ?? t("states.loading")}</span>
    </div>
  )
}
export function EmptyState({
  title,
  description,
}: {
  title?: string
  description?: string
}) {
  const { t } = useTranslation("common")
  return (
    <div className="flex min-h-48 flex-col items-center justify-center gap-2 rounded-lg border border-dashed p-6 text-center">
      <Inbox aria-hidden="true" className="text-muted-foreground size-6" />
      <h2 className="font-medium">{title ?? t("states.emptyTitle")}</h2>
      <p className="text-muted-foreground max-w-md text-sm">
        {description ?? t("states.emptyDescription")}
      </p>
    </div>
  )
}
export function ErrorState({
  title,
  description,
  onRetry,
}: {
  title?: string
  description?: string
  onRetry?: () => void
}) {
  const { t } = useTranslation("common")
  return (
    <Alert variant="destructive">
      <AlertCircle aria-hidden="true" />
      <AlertTitle>{title ?? t("states.errorTitle")}</AlertTitle>
      <AlertDescription className="flex flex-col items-start gap-3">
        {description ?? t("states.errorDescription")}
        {onRetry && (
          <Button size="sm" variant="outline" onClick={onRetry}>
            {t("actions.retry")}
          </Button>
        )}
      </AlertDescription>
    </Alert>
  )
}
export function ForbiddenState() {
  const { t } = useTranslation("common")
  return (
    <div className="flex min-h-48 flex-col items-center justify-center gap-2 text-center">
      <Ban aria-hidden="true" className="text-muted-foreground size-6" />
      <h2 className="font-medium">{t("states.forbiddenTitle")}</h2>
      <p className="text-muted-foreground text-sm">
        {t("states.forbiddenDescription")}
      </p>
    </div>
  )
}
