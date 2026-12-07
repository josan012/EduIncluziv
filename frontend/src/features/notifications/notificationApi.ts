import type { components } from "@/shared/api/generated/schema"
import { httpClient } from "@/shared/api/httpClient"

export type Notification = components["schemas"]["NotificationResponse"]
export type NotificationPage = components["schemas"]["PageNotificationResponse"]
export type ReadAllNotificationsResponse =
  components["schemas"]["ReadAllNotificationsResponse"]
export type NotificationType = NonNullable<Notification["type"]>

export const notificationTypes: readonly NotificationType[] = [
  "ACCESS_ROLE_CHANGED",
  "ACCOUNT_REACTIVATED",
  "REPORT_READY",
]

export const notificationApi = {
  async list(page = 0, size = 25, signal?: AbortSignal) {
    const { data } = await httpClient.get<NotificationPage>("/notifications", {
      params: { page, size },
      signal,
    })
    return data
  },

  async unreadCount(signal?: AbortSignal) {
    const { data } = await httpClient.get<number>(
      "/notifications/unread-count",
      { signal },
    )
    return data
  },

  async markRead(notificationId: string) {
    const { data } = await httpClient.post<Notification>(
      `/notifications/${encodeURIComponent(notificationId)}/read`,
    )
    return data
  },

  async markAllRead() {
    const { data } = await httpClient.post<ReadAllNotificationsResponse>(
      "/notifications/read-all",
    )
    return data
  },
}
