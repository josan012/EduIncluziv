import { describe, expect, it } from "vitest"

import { safeInternalPath } from "@/features/auth/safeRedirect"

describe("safeInternalPath", () => {
  const origin = "https://eduincluziv.example"

  it("preserves only a same-origin path and drops query and fragment data", () => {
    expect(
      safeInternalPath("/account/security?token=secret#section", origin),
    ).toBe("/account/security")
  })

  it.each([
    "https://evil.example/path",
    "//evil.example/path",
    "/\\evil.example/path",
    "javascript:alert(1)",
    "account/security",
    null,
  ])("rejects unsafe return destinations: %s", (value) => {
    expect(safeInternalPath(value, origin)).toBe("/")
  })
})
