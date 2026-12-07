import { render, screen } from "@testing-library/react"
import { describe, expect, it } from "vitest"

import { FormField } from "@/shared/components/FormField"
import { Input } from "@/shared/ui/input"

describe("FormField", () => {
  it("associates labels, hints, and validation errors with its control", () => {
    render(
      <FormField id="email" label="Email" hint="Work account" error="Required">
        <Input />
      </FormField>,
    )
    const field = screen.getByRole("textbox", { name: /Email/ })
    expect(field).toHaveAttribute("id", "email")
    expect(field).toHaveAttribute("aria-invalid", "true")
    expect(field).toHaveAttribute("aria-describedby", "email-hint email-error")
  })
})
