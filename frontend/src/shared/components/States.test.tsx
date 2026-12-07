import { render, screen } from "@testing-library/react"
import type { ReactNode } from "react"
import { I18nextProvider } from "react-i18next"
import { describe, expect, it } from "vitest"

import { i18n } from "@/locales/i18n"
import {
  EmptyState,
  ForbiddenState,
  LoadingState,
} from "@/shared/components/States"

describe("shared feedback states", () => {
  function Wrapper({ children }: { children: ReactNode }) {
    return <I18nextProvider i18n={i18n}>{children}</I18nextProvider>
  }
  it("uses the active Romanian locale and semantic status role", () => {
    render(<LoadingState />, { wrapper: Wrapper })
    expect(screen.getByRole("status")).toHaveTextContent("Se încarcă")
  })
  it("exposes empty and forbidden messages as headings", () => {
    const { rerender } = render(<EmptyState />, { wrapper: Wrapper })
    expect(
      screen.getByRole("heading", { name: "Nu există elemente de afișat" }),
    ).toBeVisible()
    rerender(<ForbiddenState />)
    expect(
      screen.getByRole("heading", { name: "Acces indisponibil" }),
    ).toBeVisible()
  })
})
