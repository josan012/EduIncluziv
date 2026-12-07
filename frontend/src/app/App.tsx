import { QueryClient, QueryClientProvider } from "@tanstack/react-query"
import { I18nextProvider } from "react-i18next"
import { createBrowserRouter, RouterProvider } from "react-router"

import { AppErrorBoundary } from "@/app/components/AppErrorBoundary"
import type { Router } from "@/app/router"
import { routes } from "@/app/routes"
import { ThemeProvider } from "@/app/ThemeProvider"
import { AuthProvider } from "@/features/auth/AuthProvider"
import { i18n } from "@/locales/i18n"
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

const browserRouter = createBrowserRouter(routes)

export interface AppProps {
  router?: Router
}

export function App({ router = browserRouter }: AppProps) {
  return (
    <QueryClientProvider client={queryClient}>
      <I18nextProvider i18n={i18n}>
        <ThemeProvider>
          <AuthProvider>
            <AppErrorBoundary>
              <RouterProvider router={router} />
            </AppErrorBoundary>
          </AuthProvider>
        </ThemeProvider>
      </I18nextProvider>
    </QueryClientProvider>
  )
}
