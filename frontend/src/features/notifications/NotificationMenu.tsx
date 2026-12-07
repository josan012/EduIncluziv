import { useQueryClient } from "@tanstack/react-query"
import { Bell } from "lucide-react"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { Link, useNavigate } from "react-router"

import type { Notification } from "@/features/notifications/notificationApi"
import {
  useMarkNotificationRead,
  useNotifications,
  useUnreadNotificationCount,
} from "@/features/notifications/notificationQueries"
import { notificationKeys } from "@/features/notifications/notificationQueries"
import { notificationLabel } from "@/features/notifications/notificationText"
import { ApiError } from "@/shared/api/normalizeApiError"
import { formatTimestamp } from "@/shared/lib/dateTime"
import { Button } from "@/shared/ui/button"
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/shared/ui/dropdown-menu"

export function NotificationMenu() {
  const { t, i18n } = useTranslation("common")
  const navigate = useNavigate()
  const client = useQueryClient()
  const [open, setOpen] = useState(false)
  const count = useUnreadNotificationCount()
  const latest = useNotifications(0, 5, open)
  const markRead = useMarkNotificationRead()

  useEffect(() => {
    const errors = [count.error, latest.error]
    if (
      !errors.some(
        (error) => error instanceof ApiError && error.kind === "forbidden",
      )
    )
      return
    client.removeQueries({ queryKey: notificationKeys.all })
    navigate("/forbidden", { replace: true })
  }, [client, count.error, latest.error, navigate])

  function handleError(error: unknown) {
    if (error instanceof ApiError && error.kind === "forbidden") {
      client.removeQueries({ queryKey: notificationKeys.all })
      navigate("/forbidden", { replace: true })
    }
  }

  function mark(notification: Notification) {
    if (!notification.id || notification.readAt) return
    markRead.mutate(notification.id, { onError: handleError })
  }

  const unread = count.isSuccess ? count.data : undefined
  return (
    <DropdownMenu open={open} onOpenChange={setOpen}>
      <DropdownMenuTrigger asChild>
        <Button
          variant="ghost"
          size="icon"
          aria-label={
            count.isError
              ? t("controls.notificationsCountUnavailable")
              : unread === undefined
                ? t("controls.notifications")
                : t("controls.notificationsCount", { count: unread })
          }
          className="relative"
        >
          <Bell aria-hidden="true" className="size-4" />
          {unread !== undefined && unread > 0 && (
            <span
              aria-hidden="true"
              className="bg-destructive text-destructive-foreground absolute -top-1 -right-1 min-w-4 rounded-full px-1 text-[10px] leading-4"
            >
              {unread > 99 ? "99+" : unread}
            </span>
          )}
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent
        align="end"
        className="max-h-[min(70vh,32rem)] w-[min(22rem,calc(100vw-2rem))] overflow-y-auto"
      >
        <DropdownMenuLabel>{t("notifications.title")}</DropdownMenuLabel>
        {count.isError && (
          <p className="text-destructive px-2 py-2 text-sm">
            {t("notifications.countUnavailable")}
          </p>
        )}
        <DropdownMenuSeparator />
        {latest.isPending ? (
          <p role="status" className="text-muted-foreground px-2 py-3 text-sm">
            {t("states.loading")}
          </p>
        ) : latest.isError ? (
          <div className="space-y-2 px-2 py-3">
            <p className="text-muted-foreground text-sm">
              {t("notifications.loadError")}
            </p>
            <Button
              size="sm"
              variant="outline"
              onClick={() => void latest.refetch()}
            >
              {t("actions.retry")}
            </Button>
          </div>
        ) : latest.data?.content?.length ? (
          latest.data.content.map((item) => (
            <DropdownMenuItem
              key={item.id}
              disabled={!item.id || Boolean(item.readAt) || markRead.isPending}
              onSelect={() => mark(item)}
              className="items-start whitespace-normal"
            >
              <div className="min-w-0">
                <p className="font-medium">{notificationLabel(item, t)}</p>
                <p className="text-muted-foreground text-xs">
                  {formatDate(item.createdAt, i18n.language, t)}
                </p>
                {!item.readAt && (
                  <span className="text-primary text-xs">
                    {t("notifications.markReadHint")}
                  </span>
                )}
              </div>
            </DropdownMenuItem>
          ))
        ) : (
          <p className="text-muted-foreground px-2 py-3 text-sm">
            {t("notifications.emptyTitle")}
          </p>
        )}
        <DropdownMenuSeparator />
        <DropdownMenuItem asChild>
          <Link to="/notifications" onClick={() => setOpen(false)}>
            {t("notifications.viewAll")}
          </Link>
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  )
}

function formatDate(
  value: string | undefined,
  locale: string,
  t: (key: string) => string,
): string {
  if (!value) return t("notifications.dateUnavailable")
  return formatTimestamp(value, locale) ?? t("notifications.dateUnavailable")
}
