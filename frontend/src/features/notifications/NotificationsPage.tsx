import { useQueryClient } from "@tanstack/react-query"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { useNavigate } from "react-router"

import {
  notificationKeys,
  useMarkAllNotificationsRead,
  useMarkNotificationRead,
  useNotifications,
  useUnreadNotificationCount,
} from "@/features/notifications/notificationQueries"
import { notificationLabel } from "@/features/notifications/notificationText"
import { ApiError } from "@/shared/api/normalizeApiError"
import { PageContainer } from "@/shared/components/PageContainer"
import { PageHeader } from "@/shared/components/PageHeader"
import {
  EmptyState,
  ErrorState,
  LoadingState,
} from "@/shared/components/States"
import { formatTimestamp } from "@/shared/lib/dateTime"
import { Alert, AlertDescription } from "@/shared/ui/alert"
import { Badge } from "@/shared/ui/badge"
import { Button } from "@/shared/ui/button"
import { Card, CardContent } from "@/shared/ui/card"

const pageSize = 25

export function NotificationsPage() {
  const { t, i18n } = useTranslation("common")
  const navigate = useNavigate()
  const client = useQueryClient()
  const [page, setPage] = useState(0)
  const notifications = useNotifications(page, pageSize)
  const unreadCount = useUnreadNotificationCount()
  const markRead = useMarkNotificationRead()
  const markAllRead = useMarkAllNotificationsRead()
  const [notice, setNotice] = useState<string>()
  const [actionError, setActionError] = useState<string>()

  useEffect(() => {
    const errors = [notifications.error, unreadCount.error]
    if (
      !errors.some(
        (error) => error instanceof ApiError && error.kind === "forbidden",
      )
    )
      return
    client.removeQueries({ queryKey: notificationKeys.all })
    navigate("/forbidden", { replace: true })
  }, [client, navigate, notifications.error, unreadCount.error])

  function handleActionError(error: unknown) {
    if (error instanceof ApiError && error.kind === "forbidden") {
      client.removeQueries({ queryKey: notificationKeys.all })
      navigate("/forbidden", { replace: true })
      return
    }
    setActionError(t("notifications.actionError"))
  }

  const rows = notifications.data?.content ?? []
  const totalPages = notifications.data?.totalPages ?? 0
  const hasUnread = (unreadCount.data ?? 0) > 0

  return (
    <PageContainer>
      <PageHeader
        title={t("notifications.title")}
        description={
          unreadCount.isError
            ? t("notifications.countUnavailable")
            : t("notifications.description", {
                count: unreadCount.data ?? t("states.loading"),
              })
        }
        actions={
          <Button
            variant="outline"
            disabled={
              !hasUnread ||
              unreadCount.isError ||
              markAllRead.isPending ||
              notifications.isPending
            }
            onClick={() => {
              setActionError(undefined)
              markAllRead.mutate(undefined, {
                onSuccess: (result) =>
                  setNotice(
                    t("notifications.markedAllRead", {
                      count: result.updatedCount ?? 0,
                    }),
                  ),
                onError: handleActionError,
              })
            }}
          >
            {markAllRead.isPending
              ? t("notifications.markingRead")
              : t("notifications.markAllRead")}
          </Button>
        }
      />
      {notice && (
        <Alert className="mb-4" role="status">
          <AlertDescription>{notice}</AlertDescription>
        </Alert>
      )}
      {actionError && (
        <Alert className="mb-4" variant="destructive" role="alert">
          <AlertDescription>{actionError}</AlertDescription>
        </Alert>
      )}
      {notifications.isError ? (
        <ErrorState
          description={t("notifications.loadError")}
          onRetry={() => void notifications.refetch()}
        />
      ) : notifications.isPending ? (
        <LoadingState />
      ) : rows.length === 0 ? (
        <EmptyState
          title={t("notifications.emptyTitle")}
          description={t("notifications.emptyDescription")}
        />
      ) : (
        <>
          <div className="space-y-3">
            {rows.map((item) => (
              <Card key={item.id}>
                <CardContent className="flex flex-col gap-3 p-4 sm:flex-row sm:items-center sm:justify-between">
                  <div className="min-w-0 space-y-2">
                    <div className="flex flex-wrap items-center gap-2">
                      <h2 className="font-medium">
                        {notificationLabel(item, t)}
                      </h2>
                      <Badge variant={item.readAt ? "outline" : "secondary"}>
                        {item.readAt
                          ? t("notifications.read")
                          : t("notifications.unread")}
                      </Badge>
                    </div>
                    <time
                      className="text-muted-foreground text-sm"
                      dateTime={item.createdAt}
                    >
                      {formatDate(item.createdAt, i18n.language, t)}
                    </time>
                  </div>
                  <Button
                    variant="outline"
                    size="sm"
                    disabled={
                      !item.id || Boolean(item.readAt) || markRead.isPending
                    }
                    onClick={() => {
                      if (!item.id) return
                      setActionError(undefined)
                      markRead.mutate(item.id, {
                        onSuccess: () =>
                          setNotice(t("notifications.markedRead")),
                        onError: handleActionError,
                      })
                    }}
                  >
                    {t(
                      item.readAt
                        ? "notifications.read"
                        : "notifications.markRead",
                    )}
                  </Button>
                </CardContent>
              </Card>
            ))}
          </div>
          <div className="mt-5 flex flex-wrap items-center justify-end gap-2">
            <span className="text-muted-foreground text-sm">
              {t("forms.pageOf", {
                current: page + 1,
                total: totalPages || "–",
              })}
            </span>
            <Button
              variant="outline"
              size="sm"
              disabled={page === 0 || notifications.isFetching}
              onClick={() => setPage((value) => Math.max(value - 1, 0))}
            >
              {t("actions.previous")}
            </Button>
            <Button
              variant="outline"
              size="sm"
              disabled={page + 1 >= totalPages || notifications.isFetching}
              onClick={() => setPage((value) => value + 1)}
            >
              {t("actions.next")}
            </Button>
          </div>
        </>
      )}
    </PageContainer>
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
