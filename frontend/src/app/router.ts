import type { ComponentProps } from "react"
import type { RouterProvider } from "react-router"
import { createMemoryRouter } from "react-router"

import { routes } from "@/app/routes"

export type Router = ComponentProps<typeof RouterProvider>["router"]

export function createTestRouter(initialEntries: string[] = ["/"]): Router {
  return createMemoryRouter(routes, { initialEntries })
}
