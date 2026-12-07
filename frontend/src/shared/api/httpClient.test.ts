import { http, HttpResponse } from "msw"
import { afterEach, describe, expect, it, vi } from "vitest"

import { clearCsrfToken, httpClient } from "@/shared/api/httpClient"
import { server } from "@/test/server"

describe("HTTP client", () => {
  it("uses the configured API base path and sends browser credentials", () => {
    expect(httpClient.defaults.baseURL).toBe("/api/v1")
    expect(httpClient.defaults.withCredentials).toBe(true)
  })

  it("fetches the current CSRF token for unsafe requests and uses the documented header", async () => {
    clearCsrfToken()
    let csrfReads = 0
    const observedHeaders: Array<string | null> = []
    server.use(
      http.get("http://localhost:3000/api/v1/auth/csrf", () => {
        csrfReads += 1
        return HttpResponse.json({ token: `test-only-csrf-token-${csrfReads}` })
      }),
      http.post("http://localhost:3000/api/v1/auth/sessions", ({ request }) => {
        observedHeaders.push(request.headers.get("X-XSRF-TOKEN"))
        return HttpResponse.json(
          { mfaRequired: true, user: null },
          { status: 202 },
        )
      }),
      http.delete(
        "http://localhost:3000/api/v1/auth/sessions/current",
        ({ request }) => {
          observedHeaders.push(request.headers.get("X-XSRF-TOKEN"))
          return new HttpResponse(null, { status: 204 })
        },
      ),
    )

    await httpClient.post("/auth/sessions", {
      email: "frontend-test@example.invalid",
      password: "test-only-password",
      mfaCode: null,
    })
    await httpClient.delete("/auth/sessions/current")

    expect(observedHeaders).toEqual([
      "test-only-csrf-token-1",
      "test-only-csrf-token-2",
    ])
    expect(csrfReads).toBe(2)
    clearCsrfToken()
  })

  it("discards an in-flight CSRF value when the session generation changes", async () => {
    clearCsrfToken()
    let reads = 0
    let releaseFirst: (() => void) | undefined
    let sentHeader: string | null = null
    server.use(
      http.get("http://localhost:3000/api/v1/auth/csrf", async () => {
        reads += 1
        if (reads === 1) {
          await new Promise<void>((resolve) => {
            releaseFirst = resolve
          })
          return HttpResponse.json({ token: "stale-test-csrf-token" })
        }
        return HttpResponse.json({ token: "rotated-test-csrf-token" })
      }),
      http.post("http://localhost:3000/api/v1/auth/sessions", ({ request }) => {
        sentHeader = request.headers.get("X-XSRF-TOKEN")
        return HttpResponse.json(
          { mfaRequired: true, user: null },
          { status: 202 },
        )
      }),
    )
    const pendingRequest = httpClient.post("/auth/sessions", {
      email: "fictional@example.invalid",
      password: "fictional-test-password",
    })
    await vi.waitFor(() => expect(reads).toBe(1))
    clearCsrfToken()
    releaseFirst?.()
    await pendingRequest
    expect(reads).toBe(2)
    expect(sentHeader).toBe("rotated-test-csrf-token")
  })

  it("preserves 403 and raises the global session event only for protected 401 responses", async () => {
    const expired = vi.fn()
    window.addEventListener("eduincluziv:unauthorized", expired)
    server.use(
      http.get("http://localhost:3000/api/v1/test-forbidden", () =>
        HttpResponse.json({ code: "FORBIDDEN" }, { status: 403 }),
      ),
      http.get("http://localhost:3000/api/v1/test-expired", () =>
        HttpResponse.json({ code: "UNAUTHENTICATED" }, { status: 401 }),
      ),
      http.post(
        "http://localhost:3000/api/v1/auth/mfa/enrollments/confirmation",
        () => HttpResponse.json({ code: "MFA_CODE_INVALID" }, { status: 401 }),
      ),
    )
    await expect(httpClient.get("/test-forbidden")).rejects.toMatchObject({
      status: 403,
      kind: "forbidden",
    })
    expect(expired).not.toHaveBeenCalled()
    await expect(httpClient.get("/test-expired")).rejects.toMatchObject({
      status: 401,
      kind: "unauthenticated",
    })
    expect(expired).toHaveBeenCalledTimes(1)
    await expect(
      httpClient.post("/auth/mfa/enrollments/confirmation", { code: "000000" }),
    ).rejects.toMatchObject({ code: "MFA_CODE_INVALID", status: 401 })
    expect(expired).toHaveBeenCalledTimes(1)
    window.removeEventListener("eduincluziv:unauthorized", expired)
  })

  it("treats protected own-session operations as session expiry but exempts public login failures", async () => {
    const expired = vi.fn()
    window.addEventListener("eduincluziv:unauthorized", expired)
    server.use(
      http.post("http://localhost:3000/api/v1/auth/sessions", () =>
        HttpResponse.json({ code: "INVALID_CREDENTIALS" }, { status: 401 }),
      ),
      http.get("http://localhost:3000/api/v1/auth/sessions", () =>
        HttpResponse.json({ code: "AUTHENTICATION_REQUIRED" }, { status: 401 }),
      ),
      http.delete("http://localhost:3000/api/v1/auth/sessions/current", () =>
        HttpResponse.json({ code: "AUTHENTICATION_REQUIRED" }, { status: 401 }),
      ),
    )
    await expect(
      httpClient.post("/auth/sessions", {
        email: "fictional@example.invalid",
        password: "invalid-test-password",
      }),
    ).rejects.toMatchObject({ status: 401 })
    expect(expired).not.toHaveBeenCalled()
    await expect(httpClient.get("/auth/sessions")).rejects.toMatchObject({
      status: 401,
    })
    await expect(
      httpClient.delete("/auth/sessions/current"),
    ).rejects.toMatchObject({
      status: 401,
    })
    expect(expired).toHaveBeenCalledTimes(2)
    window.removeEventListener("eduincluziv:unauthorized", expired)
  })
})

afterEach(() => clearCsrfToken())
