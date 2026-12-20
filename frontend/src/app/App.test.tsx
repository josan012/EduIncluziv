import { render, screen } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { afterEach, describe, expect, it } from "vitest"

import { App } from "@/app/App"
import { queryClient } from "@/app/queryClient"
import { createTestRouter } from "@/app/router"

afterEach(() => queryClient.clear())

describe("application startup", () => {
  it("does not reveal the protected shell until authentication is resolved", async () => {
    render(<App router={createTestRouter()} />)

    expect(
      await screen.findByRole("heading", { name: "Autentificare" }),
    ).toBeVisible()
    expect(
      screen.queryByRole("navigation", { name: "Meniu principal" }),
    ).toBeNull()
  })

  it("shows a not-found page and returns to the application start page", async () => {
    const user = userEvent.setup()
    render(<App router={createTestRouter(["/missing-page"])} />)

    expect(
      screen.getByRole("heading", { name: "Pagina nu a fost găsită" }),
    ).toBeVisible()
    await user.click(
      screen.getByRole("link", { name: "Înapoi la pagina principală" }),
    )
    expect(
      await screen.findByRole("heading", { name: "Autentificare" }),
    ).toBeVisible()
  })
})
