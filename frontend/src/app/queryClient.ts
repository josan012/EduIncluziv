import { QueryClient } from "@tanstack/react-query"

import { ApiError } from "@/shared/api/normalizeApiError"

export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: (failureCount, error) =>
        failureCount < 1 &&
        (!(error instanceof ApiError) ||
          error.kind === "network" ||
          error.kind === "unavailable"),
      staleTime: 30_000,
      gcTime: 5 * 60_000,
      refetchOnWindowFocus: true,
    },
    mutations: { retry: false },
  },
})
