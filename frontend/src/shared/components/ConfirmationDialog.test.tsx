import { render, screen } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { I18nextProvider } from "react-i18next"
import { describe, expect, it, vi } from "vitest"

import { i18n } from "@/locales/i18n"
import { ConfirmationDialog } from "@/shared/components/ConfirmationDialog"
import { Button } from "@/shared/ui/button"

describe("ConfirmationDialog", () => {
  it("announces the prompt, supports keyboard cancellation, and restores focus", async () => {
    const user = userEvent.setup()
    render(
      <I18nextProvider i18n={i18n}>
        <ConfirmationDialog
          trigger={<Button>Open confirmation</Button>}
          title="Confirm action"
          description="Review before continuing."
          onConfirm={vi.fn()}
        />
      </I18nextProvider>,
    )
    const trigger = screen.getByRole("button", { name: "Open confirmation" })
    await user.click(trigger)
    expect(
      screen.getByRole("alertdialog", { name: "Confirm action" }),
    ).toBeVisible()
    await user.keyboard("{Escape}")
    expect(trigger).toHaveFocus()
  })
})
