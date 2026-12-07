import { describe, expect, it } from "vitest"

describe("test API isolation", () => {
  it("serves the documented CSRF bootstrap operation from an MSW-only fixture", async () => {
    const response = await fetch("http://localhost:3000/api/v1/auth/csrf")

    expect(response.ok).toBe(true)
    await expect(response.json()).resolves.toEqual({
      token: "test-only-csrf-token",
    })
  })
})
