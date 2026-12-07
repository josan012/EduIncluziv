import { render, screen } from "@testing-library/react"
import { I18nextProvider } from "react-i18next"
import { describe, expect, it } from "vitest"

import { i18n } from "@/locales/i18n"
import { PageHeader } from "@/shared/components/PageHeader"

describe("PageHeader", () => {
  it("sets and restores a descriptive browser document title", () => {
    const originalTitle = document.title
    const { rerender, unmount } = render(
      <I18nextProvider i18n={i18n}>
        <PageHeader title="Registrul elevilor" />
      </I18nextProvider>,
    )

    expect(screen.getByRole("heading", { level: 1 })).toHaveTextContent(
      "Registrul elevilor",
    )
    expect(document.title).toBe("Registrul elevilor | EduIncluziv")

    rerender(
      <I18nextProvider i18n={i18n}>
        <PageHeader title="Evaluări" />
      </I18nextProvider>,
    )
    expect(document.title).toBe("Evaluări | EduIncluziv")

    unmount()
    expect(document.title).toBe(originalTitle)
  })
})
