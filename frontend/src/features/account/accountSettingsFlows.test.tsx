import { render, screen, waitFor } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { http, HttpResponse } from "msw"
import { afterEach, describe, expect, it } from "vitest"

import { App } from "@/app/App"
import { queryClient } from "@/app/queryClient"
import { createTestRouter } from "@/app/router"
import { authQueryKeys } from "@/features/auth/authQueryKeys"
import { server } from "@/test/server"

const api = "http://localhost:3000/api/v1"
const baseUser = {
  id: "00000000-0000-4000-8000-000000000121",
  email: "fictional.account@example.invalid",
  displayName: "Original Name",
  role: "PSYCHOLOGIST",
  status: "ACTIVE",
  emailVerifiedAt: "2026-01-01T00:00:00Z",
  mfaEnabled: false,
  createdAt: "2026-01-01T00:00:00Z",
}

afterEach(() => {
  queryClient.clear()
  server.resetHandlers()
  window.localStorage.clear()
  window.sessionStorage.clear()
})

function serveUser(user: typeof baseUser) {
  server.use(http.get(`${api}/users/me`, () => HttpResponse.json(user)))
}

describe("account profile and security settings", () => {
  it("updates only the supported display-name field and trusts the response", async () => {
    serveUser(baseUser)
    let submitted: unknown
    server.use(
      http.patch(`${api}/users/me`, async ({ request }) => {
        submitted = await request.json()
        return HttpResponse.json({ ...baseUser, displayName: "Updated Name" })
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/account/profile"])} />)
    const name = await screen.findByLabelText(/Nume afișat/)
    await actor.clear(name)
    await actor.type(name, "Updated Name")
    await actor.click(screen.getByRole("button", { name: "Salvează" }))

    expect(await screen.findByText("Profilul a fost actualizat.")).toBeVisible()
    expect(submitted).toEqual({ displayName: "Updated Name" })
    expect(name).toHaveValue("Updated Name")
    expect(queryClient.getQueryData(authQueryKeys.currentUser())).toMatchObject(
      {
        displayName: "Updated Name",
      },
    )
    expect(
      screen.getByText(
        "Limba și tema se păstrează numai în acest browser; nu sunt setări salvate în contul backend.",
      ),
    ).toBeVisible()
  })

  it("keeps MFA setup material and one-time recovery codes out of browser persistence", async () => {
    serveUser(baseUser)
    let confirmBody: unknown
    server.use(
      http.post(`${api}/auth/mfa/enrollments`, () =>
        HttpResponse.json({
          provisioningUri:
            "otpauth://totp/EduIncluziv:test?secret=JBSWY3DPEHPK3PXP&issuer=EduIncluziv",
        }),
      ),
      http.post(
        `${api}/auth/mfa/enrollments/confirmation`,
        async ({ request }) => {
          confirmBody = await request.json()
          return HttpResponse.json({
            enabled: true,
            recoveryCodes: ["ABCD-EFGH", "JKLM-NOPQ"],
          })
        },
      ),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/account/security"])} />)
    await actor.click(
      await screen.findByRole("button", { name: "Configurează MFA" }),
    )
    expect(
      await screen.findByRole("img", {
        name: "Cod QR pentru configurarea MFA",
      }),
    ).toBeVisible()
    expect(screen.queryByText("JBSWY3DPEHPK3PXP")).not.toBeInTheDocument()
    expect(window.localStorage.getItem("JBSWY3DPEHPK3PXP")).toBeNull()
    expect(window.sessionStorage.getItem("JBSWY3DPEHPK3PXP")).toBeNull()

    await actor.type(
      screen.getByLabelText("Cod de autentificare din 6 cifre"),
      "123456",
    )
    await actor.click(screen.getByRole("button", { name: "Activează MFA" }))
    expect(await screen.findByText("ABCD-EFGH")).toBeVisible()
    expect(await screen.findByText("JKLM-NOPQ")).toBeVisible()
    expect(confirmBody).toEqual({ code: "123456" })
    expect(window.localStorage.getItem("ABCD-EFGH")).toBeNull()
    expect(window.sessionStorage.getItem("JKLM-NOPQ")).toBeNull()
    const currentUserCache = JSON.stringify(
      queryClient.getQueryData(authQueryKeys.currentUser()),
    )
    expect(currentUserCache).not.toContain("JBSWY3DPEHPK3PXP")
    expect(currentUserCache).not.toContain("ABCD-EFGH")
    expect(currentUserCache).not.toContain("JKLM-NOPQ")

    await actor.click(
      screen.getByRole("button", {
        name: "Am salvat codurile și închideți afișarea",
      }),
    )
    expect(screen.queryByText("ABCD-EFGH")).not.toBeInTheDocument()
    expect(screen.queryByText("JBSWY3DPEHPK3PXP")).not.toBeInTheDocument()
  })

  it("keeps the session and explains an invalid MFA enrollment code", async () => {
    serveUser(baseUser)
    server.use(
      http.post(`${api}/auth/mfa/enrollments`, () =>
        HttpResponse.json({
          provisioningUri:
            "otpauth://totp/EduIncluziv:test?secret=JBSWY3DPEHPK3PXP&issuer=EduIncluziv",
        }),
      ),
      http.post(`${api}/auth/mfa/enrollments/confirmation`, () =>
        HttpResponse.json({ code: "MFA_CODE_INVALID" }, { status: 401 }),
      ),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/account/security"])} />)
    await actor.click(
      await screen.findByRole("button", { name: "Configurează MFA" }),
    )
    await screen.findByRole("img", { name: "Cod QR pentru configurarea MFA" })
    await actor.type(
      screen.getByLabelText("Cod de autentificare din 6 cifre"),
      "123456",
    )
    await actor.click(screen.getByRole("button", { name: "Activează MFA" }))

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Codul din aplicația de autentificare nu este valid sau a expirat.",
    )
    expect(
      screen.getByRole("img", { name: "Cod QR pentru configurarea MFA" }),
    ).toBeVisible()
  })

  it("sends the actual MFA disable body and does not claim unsupported account workflows", async () => {
    let mfaEnabled = true
    server.use(
      http.get(`${api}/users/me`, () =>
        HttpResponse.json({ ...baseUser, mfaEnabled }),
      ),
    )
    let disableBody: unknown
    server.use(
      http.delete(`${api}/auth/mfa`, async ({ request }) => {
        disableBody = await request.json()
        mfaEnabled = false
        return new HttpResponse(null, { status: 204 })
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/account/security"])} />)
    await actor.type(
      await screen.findByLabelText("Parola curentă", {
        selector: "input#mfa-current-password",
      }),
      "fictional-password",
    )
    await actor.type(
      screen.getByLabelText("Cod de autentificare sau recuperare"),
      "123456",
    )
    await actor.click(screen.getByRole("button", { name: "Dezactivează MFA" }))
    await waitFor(() =>
      expect(disableBody).toEqual({
        currentPassword: "fictional-password",
        code: "123456",
      }),
    )
    expect(await screen.findByText("MFA a fost dezactivată.")).toBeVisible()
    expect(
      screen.getByText(/API-ul curent nu oferă ștergerea sau anonimizarea/),
    ).toBeVisible()
  })

  it("changes the current user's password after confirmation and supports reveal toggles", async () => {
    serveUser(baseUser)
    let submitted: unknown
    server.use(
      http.put(`${api}/auth/password`, async ({ request }) => {
        submitted = await request.json()
        return new HttpResponse(null, { status: 204 })
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/account/security"])} />)

    await actor.type(
      await screen.findByLabelText("Parola curentă", { selector: "input" }),
      "fictional-current-password",
    )
    const newPassword = screen.getByLabelText("Parolă nouă", {
      selector: "input",
    })
    await actor.type(newPassword, "fictional-new-password")
    await actor.type(
      screen.getByLabelText("Confirmă parola", { selector: "input" }),
      "fictional-new-password",
    )
    expect(newPassword).toHaveAttribute("type", "password")
    await actor.click(
      screen.getAllByRole("button", { name: "Afișează parola" })[1]!,
    )
    expect(newPassword).toHaveAttribute("type", "text")
    expect(
      screen.getAllByRole("button", { name: "Ascunde parola" }),
    ).toHaveLength(1)

    await actor.click(screen.getByRole("button", { name: "Schimbă parola" }))
    await waitFor(() =>
      expect(submitted).toEqual({
        currentPassword: "fictional-current-password",
        newPassword: "fictional-new-password",
      }),
    )
    expect(submitted).not.toHaveProperty("confirmPassword")
    expect(
      await screen.findByText(
        "Parola a fost schimbată. Celelalte sesiuni au fost deconectate.",
      ),
    ).toBeVisible()
  })
})
