import { useQuery } from "@tanstack/react-query"

import { dashboardApi } from "@/features/dashboard/dashboardApi"

export const dashboardKeys = {
  all: ["dashboard"] as const,
  current: () => [...dashboardKeys.all, "current"] as const,
}

export function useDashboard() {
  return useQuery({
    queryKey: dashboardKeys.current(),
    queryFn: ({ signal }) => dashboardApi.get(signal),
    staleTime: 60_000,
    gcTime: 0,
    retry: false,
  })
}
