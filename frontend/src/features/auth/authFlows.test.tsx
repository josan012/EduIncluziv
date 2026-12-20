import { render, screen, waitFor } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { http, HttpResponse } from "msw"
import { afterEach, describe, expect, it } from "vitest"

import { App } from "@/app/App"
import { queryClient } from "@/app/queryClient"
import { createTestRouter } from "@/app/router"
import { authQueryKeys } from "@/features/auth/authQueryKeys"
import { httpClient } from "@/shared/api/httpClient"
import { server } from "@/test/server"

const user = {
  id: "00000000-0000-4000-8000-000000000001",
  email: "fictional.specialist@example.invalid",
  displayName: "Test Specialist",
  role: "PSYCHOLOGIST",
  status: "ACTIVE",
  emailVerifiedAt: "2026-01-01T00:00:00Z",
  mfaEnabled: false,
  createdAt: "2026-01-01T00:00:00Z",
}
const base = "http://localhost:3000/api/v1"

afterEach(() => {
  queryClient.clear()
  server.resetHandlers()
  window.history.replaceState({}, "", "/")
})

describe("authentication workflows", () => {
  it("signs in with the session cookie flow and routes from the returned user projection", async () => {
    const requests: Array<{
      email?: string
      password?: string
      csrf: string | null
    }> = []
    server.use(
      http.post(`${base}/auth/sessions`, async ({ request }) => {
        requests.push({
          ...((await request.json()) as { email: string; password: string }),
          csrf: request.headers.get("X-XSRF-TOKEN"),
        })
        return HttpResponse.json(
          { mfaRequired: false, user },
          { headers: { "Cache-Control": "no-store" } },
        )
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/login"])} />)
    await actor.type(
      await screen.findByLabelText(/Adresă de e-mail/),
      user.email,
    )
    await actor.type(
      screen.getByLabelText(/^Parolă/),
      "fictional-test-password",
    )
    await actor.click(screen.getByRole("button", { name: "Conectare" }))
    expect(
      await screen.findByRole("heading", { name: "Panou profesional" }),
    ).toBeVisible()
    expect(requests).toEqual([
      {
        email: user.email,
        password: "fictional-test-password",
        csrf: "test-only-csrf-token",
      },
    ])
  })

  it("keeps invalid credentials generic and does not treat a 401 login as session expiry", async () => {
    server.use(
      http.post(`${base}/auth/sessions`, () =>
        HttpResponse.json(
          {
            status: 401,
            code: "INVALID_CREDENTIALS",
            detail: "Do not show this",
          },
          {
            status: 401,
            headers: { "Content-Type": "application/problem+json" },
          },
        ),
      ),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/login"])} />)
    await actor.type(
      await screen.findByLabelText(/Adresă de e-mail/),
      "fictional@example.invalid",
    )
    await actor.type(screen.getByLabelText(/^Parolă/), "wrong-test-password")
    await actor.click(screen.getByRole("button", { name: "Conectare" }))
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Datele de autentificare nu sunt valide",
    )
    expect(screen.queryByText("Do not show this")).toBeNull()
    expect(screen.getByRole("heading", { name: "Autentificare" })).toBeVisible()
    expect(
      screen.queryByRole("link", {
        name: "Retrimite verificarea e-mailului",
      }),
    ).not.toBeInTheDocument()
  })

  it("disables repeated authentication submission while the request is pending", async () => {
    let calls = 0
    let finishResponse: (() => void) | undefined
    server.use(
      http.post(`${base}/auth/sessions`, async () => {
        calls += 1
        await new Promise<void>((resolve) => {
          finishResponse = resolve
        })
        return HttpResponse.json({ mfaRequired: false, user })
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/login"])} />)
    await actor.type(
      await screen.findByLabelText(/Adresă de e-mail/),
      user.email,
    )
    await actor.type(
      screen.getByLabelText(/^Parolă/),
      "fictional-test-password",
    )
    const submit = screen.getByRole("button", { name: "Conectare" })
    await actor.click(submit)
    await waitFor(() => expect(submit).toBeDisabled())
    await actor.click(submit)
    expect(calls).toBe(1)
    finishResponse?.()
    expect(
      await screen.findByRole("heading", { name: "Panou profesional" }),
    ).toBeVisible()
    expect(calls).toBe(1)
  })

  it("handles the backend 202 MFA challenge and submits recovery codes through the same MFA contract", async () => {
    const codes: string[] = []
    server.use(
      http.post(`${base}/auth/sessions`, () =>
        HttpResponse.json({ mfaRequired: true, user: null }, { status: 202 }),
      ),
      http.post(`${base}/auth/sessions/mfa`, async ({ request }) => {
        codes.push(((await request.json()) as { code: string }).code)
        return HttpResponse.json({ mfaRequired: false, user })
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/login"])} />)
    await actor.type(
      await screen.findByLabelText(/Adresă de e-mail/),
      user.email,
    )
    await actor.type(
      screen.getByLabelText(/^Parolă/),
      "fictional-test-password",
    )
    await actor.click(screen.getByRole("button", { name: "Conectare" }))
    expect(
      await screen.findByRole("heading", { name: "Verificare suplimentară" }),
    ).toBeVisible()
    await actor.click(
      screen.getByRole("button", { name: "Folosește un cod de recuperare" }),
    )
    await actor.type(
      screen.getByLabelText(/Cod de recuperare/),
      "FICTIONAL-RECOVERY-CODE",
    )
    await actor.click(screen.getByRole("button", { name: "Verifică" }))
    expect(
      await screen.findByRole("heading", { name: "Panou profesional" }),
    ).toBeVisible()
    expect(codes).toEqual(["FICTIONAL-RECOVERY-CODE"])
  })

  it.each(["/register", "/forgot-password"])(
    "renders the %s email action form",
    async (path) => {
      let actionRequestCount = 0
      const countActionRequest = () => {
        actionRequestCount += 1
        return new HttpResponse(null, { status: 202 })
      }
      server.use(
        http.post(`${base}/auth/registrations`, countActionRequest),
        http.post(`${base}/auth/password-recovery`, countActionRequest),
        http.post(`${base}/auth/email-verification/resend`, countActionRequest),
        http.post(
          `${base}/auth/email-verification/complete`,
          countActionRequest,
        ),
        http.post(
          `${base}/auth/password-recovery/complete`,
          countActionRequest,
        ),
      )

      const { container } = render(<App router={createTestRouter([path])} />)
      expect((await screen.findAllByRole("button")).length).toBeGreaterThan(0)
      expect(container.querySelector("form")).not.toBeNull()
      expect(
        screen
          .getByRole("link", { name: "Autentificare" })
          .getAttribute("href"),
      ).toBe("/login")
      expect(actionRequestCount).toBe(0)
    },
  )

  it("takes the verification token from the email link without a code field", async () => {
    const token = "fictional-one-time-token"
    let submitted: unknown
    server.use(
      http.post(
        `${base}/auth/email-verification/complete`,
        async ({ request }) => {
          submitted = await request.json()
          return new HttpResponse(null, { status: 204 })
        },
      ),
    )
    window.history.replaceState({}, "", `/verify-email?token=${token}`)
    const actor = userEvent.setup()
    render(<App router={createTestRouter([`/verify-email?token=${token}`])} />)
    expect(
      screen.queryByLabelText("Cod de verificare din e-mail"),
    ).not.toBeInTheDocument()
    await actor.click(
      await screen.findByRole("button", { name: "Verifică adresa de e-mail" }),
    )
    expect(await screen.findByRole("status")).toHaveTextContent(
      "Adresa de e-mail a fost verificată. Te poți autentifica.",
    )
    expect(await screen.findByLabelText(/^Adresă de e-mail/)).toBeVisible()
    expect(screen.getByRole("button", { name: "Conectare" })).toBeVisible()
    expect(submitted).toEqual({ token })
    await waitFor(() => expect(window.location.search).toBe(""))
  })

  it("takes the password-reset token from the email link without manual entry", async () => {
    const token = "fictional-password-reset-token"
    let submitted: unknown
    server.use(
      http.post(
        `${base}/auth/password-recovery/complete`,
        async ({ request }) => {
          submitted = await request.json()
          return new HttpResponse(null, { status: 204 })
        },
      ),
    )
    window.history.replaceState({}, "", `/reset-password?token=${token}`)
    const actor = userEvent.setup()
    render(
      <App router={createTestRouter([`/reset-password?token=${token}`])} />,
    )
    expect(
      screen.queryByLabelText("Cod de verificare din e-mail"),
    ).not.toBeInTheDocument()
    await actor.type(
      await screen.findByLabelText(/^Parolă/),
      "fictional-new-password",
    )
    await actor.type(
      screen.getByLabelText("Confirmă parola"),
      "fictional-new-password",
    )
    await actor.click(
      screen.getByRole("button", { name: "Salvează parola nouă" }),
    )
    expect(await screen.findByRole("status")).toHaveTextContent(
      "Parola a fost schimbată.",
    )
    expect(await screen.findByLabelText(/^Adresă de e-mail/)).toBeVisible()
    expect(screen.getByRole("button", { name: "Conectare" })).toBeVisible()
    expect(submitted).toEqual({ token, newPassword: "fictional-new-password" })
    await waitFor(() => expect(window.location.search).toBe(""))
  })

  it("requires matching password confirmation before registration", async () => {
    let registrations = 0
    server.use(
      http.post(`${base}/auth/registrations`, () => {
        registrations += 1
        return HttpResponse.json({ message: "Submitted" }, { status: 202 })
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/register"])} />)
    await actor.type(await screen.findByLabelText("Nume afișat"), "Cont fictiv")
    await actor.type(
      screen.getByLabelText("Adresă de e-mail"),
      "fictional-new@example.invalid",
    )
    await actor.type(screen.getByLabelText("Parolă"), "fictional-long-password")
    await actor.type(
      screen.getByLabelText("Confirmă parola"),
      "fictional-other-password",
    )
    await actor.click(screen.getByRole("button", { name: "Creează cont" }))
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Parolele nu coincid.",
    )
    expect(registrations).toBe(0)

    await actor.clear(screen.getByLabelText("Confirmă parola"))
    await actor.type(
      screen.getByLabelText("Confirmă parola"),
      "fictional-long-password",
    )
    await actor.click(screen.getByRole("button", { name: "Creează cont" }))
    expect(await screen.findByText("Submitted")).toBeVisible()
    expect(registrations).toBe(1)
  })

  it("bootstraps authenticated users from the current-user API and limits NO_ROLE to account routes", async () => {
    server.use(
      http.get(`${base}/users/me`, () =>
        HttpResponse.json({ ...user, role: "NO_ROLE" }),
      ),
    )
    render(<App router={createTestRouter(["/"])} />)
    expect(
      await screen.findByRole("heading", {
        name: "Contul așteaptă un rol profesional",
      }),
    ).toBeVisible()
    expect(
      screen.queryByRole("navigation", { name: "Meniu principal" }),
    ).toBeNull()
  })

  it("does not render cached protected content while revalidating bootstrap identity", async () => {
    let finishBootstrap: (() => void) | undefined
    server.use(
      http.get(`${base}/users/me`, async () => {
        await new Promise<void>((resolve) => {
          finishBootstrap = resolve
        })
        return HttpResponse.json(
          { status: 401, code: "UNAUTHENTICATED" },
          { status: 401 },
        )
      }),
    )
    queryClient.setQueryData(authQueryKeys.currentUser(), user)
    render(<App router={createTestRouter(["/"])} />)
    expect(await screen.findByText("Se încarcă")).toBeVisible()
    expect(
      screen.queryByRole("heading", { name: "Panou profesional" }),
    ).toBeNull()
    await waitFor(() => expect(finishBootstrap).toBeTypeOf("function"))
    finishBootstrap?.()
    expect(
      await screen.findByRole("heading", { name: "Autentificare" }),
    ).toBeVisible()
  })

  it("clears protected server cache when a protected request reports an expired session", async () => {
    let sessionActive = true
    server.use(
      http.get(`${base}/users/me`, () =>
        sessionActive
          ? HttpResponse.json(user)
          : HttpResponse.json(
              { status: 401, code: "UNAUTHENTICATED" },
              { status: 401 },
            ),
      ),
      http.get(`${base}/protected-test`, () => {
        sessionActive = false
        return HttpResponse.json(
          { status: 401, code: "UNAUTHENTICATED" },
          { status: 401 },
        )
      }),
    )
    queryClient.setQueryData(["students", "fictional-private"], {
      name: "Fictional record",
    })
    queryClient.setQueryData(authQueryKeys.sessions(), [
      { sessionReference: "fictional-session-reference", current: false },
    ])
    render(<App router={createTestRouter(["/"])} />)
    expect(
      await screen.findByRole("heading", { name: "Panou profesional" }),
    ).toBeVisible()
    await expect(httpClient.get("/protected-test")).rejects.toMatchObject({
      status: 401,
    })
    expect(
      await screen.findByRole("heading", { name: "Autentificare" }),
    ).toBeVisible()
    await waitFor(() =>
      expect(
        queryClient.getQueryData(["students", "fictional-private"]),
      ).toBeUndefined(),
    )
    expect(queryClient.getQueryData(authQueryKeys.sessions())).toBeUndefined()
  })

  it("removes cached own-session data when bootstrap reports 401", async () => {
    server.use(
      http.get(`${base}/users/me`, () =>
        HttpResponse.json(
          { status: 401, code: "UNAUTHENTICATED" },
          { status: 401 },
        ),
      ),
    )
    queryClient.setQueryData(authQueryKeys.sessions(), [
      { sessionReference: "fictional-session-reference", current: false },
    ])
    render(<App router={createTestRouter(["/"])} />)
    expect(
      await screen.findByRole("heading", { name: "Autentificare" }),
    ).toBeVisible()
    await waitFor(() =>
      expect(
        queryClient.getQueryData(authQueryKeys.sessions()),
      ).toBeUndefined(),
    )
    expect(queryClient.getQueryData(authQueryKeys.currentUser())).toBeNull()
  })

  it("denies suspended principals during bootstrap and discards their cached sessions", async () => {
    server.use(
      http.get(`${base}/users/me`, () =>
        HttpResponse.json({ ...user, status: "SUSPENDED" }),
      ),
    )
    queryClient.setQueryData(authQueryKeys.sessions(), [
      { sessionReference: "fictional-session-reference", current: true },
    ])
    render(<App router={createTestRouter(["/"])} />)
    expect(
      await screen.findByRole("heading", { name: "Autentificare" }),
    ).toBeVisible()
    await waitFor(() =>
      expect(
        queryClient.getQueryData(authQueryKeys.sessions()),
      ).toBeUndefined(),
    )
    expect(queryClient.getQueryData(authQueryKeys.currentUser())).toBeNull()
  })

  it("removes feature cache when the server principal changes", async () => {
    let role = "PSYCHOLOGIST"
    server.use(
      http.get(`${base}/users/me`, () => HttpResponse.json({ ...user, role })),
    )
    render(<App router={createTestRouter(["/"])} />)
    const navigation = await screen.findByRole("navigation", {
      name: "Meniu principal",
    })
    expect(navigation).toHaveTextContent("Elevi")
    queryClient.setQueryData(["students", "fictional-private"], {
      name: "Fictional record",
    })
    queryClient.setQueryData(authQueryKeys.sessions(), [
      { sessionReference: "previous-principal-session", current: false },
    ])
    role = "ADMIN"
    await queryClient.invalidateQueries({
      queryKey: authQueryKeys.currentUser(),
      exact: true,
    })
    await waitFor(() =>
      expect(
        queryClient.getQueryData(["students", "fictional-private"]),
      ).toBeUndefined(),
    )
    expect(queryClient.getQueryData(authQueryKeys.sessions())).toBeUndefined()
    expect(navigation).toHaveTextContent("Acasă")
    expect(screen.queryByText("Elevi")).toBeNull()
  })

  it("offers a session list and signs out through the backend before clearing protected cache", async () => {
    let sessionActive = true
    server.use(
      http.get(`${base}/users/me`, () =>
        sessionActive
          ? HttpResponse.json(user)
          : HttpResponse.json(
              { status: 401, code: "UNAUTHENTICATED" },
              { status: 401 },
            ),
      ),
      http.get(`${base}/auth/sessions`, () =>
        HttpResponse.json([
          {
            sessionReference: "fictional-session-reference",
            createdAt: "2026-01-01T00:00:00Z",
            lastAccessedAt: "2026-01-01T00:05:00Z",
            current: true,
          },
        ]),
      ),
      http.delete(`${base}/auth/sessions/current`, ({ request }) => {
        expect(request.headers.get("X-XSRF-TOKEN")).toBe("test-only-csrf-token")
        sessionActive = false
        return new HttpResponse(null, { status: 204 })
      }),
    )
    queryClient.setQueryData(["students", "fictional-private"], {
      narrative: "fictional confidential note",
    })
    queryClient.setQueryData(authQueryKeys.sessions(), [
      { sessionReference: "fictional-session-reference", current: true },
    ])
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/"])} />)
    await actor.click(
      await screen.findByRole("button", { name: "Deschide meniul contului" }),
    )
    await actor.click(screen.getByRole("menuitem", { name: "Sesiuni active" }))
    expect(
      await screen.findByRole("heading", { name: "Sesiuni active" }),
    ).toBeVisible()
    expect(await screen.findByText("Sesiunea curentă")).toBeVisible()
    await actor.click(
      screen.getByRole("button", { name: "Deschide meniul contului" }),
    )
    await actor.click(screen.getByRole("menuitem", { name: "Deconectare" }))
    expect(
      await screen.findByRole("heading", { name: "Autentificare" }),
    ).toBeVisible()
    await waitFor(() =>
      expect(queryClient.getQueryData(["auth", "currentUser"])).toBeFalsy(),
    )
    expect(
      queryClient.getQueryData(["students", "fictional-private"]),
    ).toBeUndefined()
    expect(queryClient.getQueryData(authQueryKeys.sessions())).toBeUndefined()
  })

  it("revokes a selected non-current session without logging out the current user", async () => {
    const revoked: string[] = []
    server.use(
      http.get(`${base}/users/me`, () => HttpResponse.json(user)),
      http.get(`${base}/auth/sessions`, () =>
        HttpResponse.json([
          {
            sessionReference: "fictional-current-session",
            createdAt: "2026-01-01T00:00:00Z",
            lastAccessedAt: "2026-01-01T00:05:00Z",
            current: true,
          },
          {
            sessionReference: "fictional-other-session",
            createdAt: "2026-01-02T00:00:00Z",
            lastAccessedAt: "2026-01-02T00:05:00Z",
            current: false,
          },
        ]),
      ),
      http.delete(
        `${base}/auth/sessions/:sessionReference`,
        ({ params, request }) => {
          revoked.push(String(params.sessionReference))
          expect(request.headers.get("X-XSRF-TOKEN")).toBe(
            "test-only-csrf-token",
          )
          return new HttpResponse(null, { status: 204 })
        },
      ),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/account/sessions"])} />)
    expect(
      await screen.findByRole("heading", { name: "Sesiuni active" }),
    ).toBeVisible()
    const revokeButton = await screen.findByRole("button", {
      name: "Revocă sesiunea",
    })
    await actor.click(revokeButton)
    await actor.click(screen.getByRole("button", { name: "Confirmă" }))
    await waitFor(() => expect(revoked).toEqual(["fictional-other-session"]))
    expect(
      screen.getByRole("heading", { name: "Sesiuni active" }),
    ).toBeVisible()
    expect(queryClient.getQueryData(authQueryKeys.currentUser())).toMatchObject(
      {
        role: "PSYCHOLOGIST",
      },
    )
  })
})
