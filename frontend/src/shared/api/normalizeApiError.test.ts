import { describe, expect, it } from "vitest"

import { normalizeApiError } from "@/shared/api/normalizeApiError"

describe("API error normalization", () => {
  it("keeps status and a safe machine code but discards private problem details", () => {
    const error = {
      isAxiosError: true,
      response: {
        status: 500,
        data: {
          code: "INTERNAL_ERROR",
          detail: "A private student narrative must not appear in the UI.",
        },
      },
    }

    const normalized = normalizeApiError(error)

    expect(normalized.status).toBe(500)
    expect(normalized.code).toBe("INTERNAL_ERROR")
    expect(normalized.message).toBe("API request failed")
    expect(normalized.message).not.toContain("private student narrative")
  })
})
