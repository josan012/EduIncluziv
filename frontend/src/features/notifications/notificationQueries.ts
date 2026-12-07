import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query"

import {
  notificationApi,
  type NotificationPage,
} from "@/features/notifications/notificationApi"

export const notificationKeys = {
  all: ["notifications"] as const,
  lists: () => [...notificationKeys.all, "list"] as const,
  list: (page: number, size: number) =>
    [...notificationKeys.lists(), page, size] as const,
  unreadCount: () => [...notificationKeys.all, "unreadCount"] as const,
}

export function useNotifications(page = 0, size = 25, enabled = true) {
  return useQuery({
    queryKey: notificationKeys.list(page, size),
    queryFn: ({ signal }) => notificationApi.list(page, size, signal),
    enabled,
    staleTime: 15_000,
  })
}

export function useUnreadNotificationCount(enabled = true) {
  return useQuery({
    queryKey: notificationKeys.unreadCount(),
    queryFn: ({ signal }) => notificationApi.unreadCount(signal),
    enabled,
    staleTime: 15_000,
    refetchInterval: () =>
      document.visibilityState === "visible" ? 60_000 : false,
    refetchIntervalInBackground: false,
  })
}

function updateLoadedNotificationPages(
  client: ReturnType<typeof useQueryClient>,
  update: (page: NotificationPage) => NotificationPage,
) {
  client.setQueriesData<NotificationPage>(
    { queryKey: notificationKeys.lists() },
    (page) => (page ? update(page) : page),
  )
}

export function useMarkNotificationRead() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: notificationApi.markRead,
    onSuccess: (authoritative) => {
      updateLoadedNotificationPages(client, (page) => ({
        ...page,
        content: page.content?.map((item) =>
          item.id === authoritative.id ? authoritative : item,
        ),
      }))
      void client.invalidateQueries({
        queryKey: notificationKeys.unreadCount(),
      })
    },
  })
}

export function useMarkAllNotificationsRead() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: notificationApi.markAllRead,
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: notificationKeys.lists() })
      void client.invalidateQueries({
        queryKey: notificationKeys.unreadCount(),
      })
    },
  })
}
