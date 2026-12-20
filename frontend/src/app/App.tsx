import { QueryClientProvider } from "@tanstack/react-query"
import { I18nextProvider } from "react-i18next"
import { createBrowserRouter, RouterProvider } from "react-router"

import { AppErrorBoundary } from "@/app/components/AppErrorBoundary"
import { queryClient } from "@/app/queryClient"
import type { Router } from "@/app/router"
import { routes } from "@/app/routes"
import { ThemeProvider } from "@/app/ThemeProvider"
import { AuthProvider } from "@/features/auth/AuthProvider"
import { i18n } from "@/locales/i18n"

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
