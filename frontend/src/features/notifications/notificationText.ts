import type { Notification } from "@/features/notifications/notificationApi"

export function notificationLabel(
  notification: Notification,
  t: (key: string) => string,
): string {
  const type = notification.type
  if (type === "ACCESS_ROLE_CHANGED")
    return t("notifications.types.ACCESS_ROLE_CHANGED")
  if (type === "ACCOUNT_REACTIVATED")
    return t("notifications.types.ACCOUNT_REACTIVATED")
  if (type === "REPORT_READY") return t("notifications.types.REPORT_READY")
  return t("notifications.types.UNKNOWN")
}
