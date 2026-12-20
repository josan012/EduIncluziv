import { render, screen, waitFor } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { http, HttpResponse } from "msw"
import { afterEach, describe, expect, it } from "vitest"

import { App } from "@/app/App"
import { queryClient } from "@/app/queryClient"
import { createTestRouter } from "@/app/router"
import { notificationKeys } from "@/features/notifications/notificationQueries"
import { server } from "@/test/server"

const api = "http://localhost:3000/api/v1"
const notificationId = "00000000-0000-4000-8000-000000000031"

afterEach(() => {
  queryClient.clear()
  server.resetHandlers()
})

function asRole(role = "NO_ROLE") {
  server.use(
    http.get(`${api}/users/me`, () =>
      HttpResponse.json({
        id: "00000000-0000-4000-8000-000000000032",
        email: "fictional.user@example.invalid",
        displayName: "Fictional User",
        role,
        status: "ACTIVE",
        emailVerifiedAt: "2026-01-01T00:00:00Z",
        mfaEnabled: true,
        createdAt: "2026-01-01T00:00:00Z",
      }),
    ),
  )
}

describe("notification workflows", () => {
  it("shows a generic preview and server unread count, then uses authoritative read state", async () => {
    asRole()
    let unread = 1
    let requestedListParams: URLSearchParams | undefined
    server.use(
      http.get(`${api}/notifications/unread-count`, () =>
        HttpResponse.json(unread),
      ),
      http.get(`${api}/notifications`, ({ request }) => {
        requestedListParams = new URL(request.url).searchParams
        return HttpResponse.json({
          content: [
            {
              id: notificationId,
              type: "REPORT_READY",
              title: "Confidential student diagnosis",
              message: "Confidential narrative that must not appear in preview",
              createdAt: "2026-05-03T10:00:00Z",
              readAt: null,
            },
          ],
          totalElements: 1,
          totalPages: 1,
          number: Number(requestedListParams?.get("page") ?? 0),
          size: Number(requestedListParams?.get("size") ?? 25),
        })
      }),
      http.post(`${api}/notifications/${notificationId}/read`, () => {
        unread = 0
        return HttpResponse.json({
          id: notificationId,
          type: "REPORT_READY",
          title: "Confidential student diagnosis",
          message: "Confidential narrative that must not appear in preview",
          createdAt: "2026-05-03T10:00:00Z",
          readAt: "2026-05-04T10:00:00Z",
        })
      }),
    )

    const user = userEvent.setup()
    render(<App router={createTestRouter(["/notifications"])} />)
    expect(
      await screen.findByText("Un raport solicitat este gata."),
    ).toBeVisible()
    expect(
      screen.getByText(
        "Necitite: 1. Actualizări despre cont și starea rapoartelor.",
      ),
    ).toBeVisible()
    expect(screen.queryByText(/Confidential/)).not.toBeInTheDocument()
    expect(requestedListParams?.get("page")).toBe("0")
    expect(requestedListParams?.get("size")).toBe("25")
    expect(requestedListParams?.has("recipientId")).toBe(false)

    await user.click(
      screen.getByRole("button", { name: "Marchează ca citită" }),
    )
    await waitFor(() =>
      expect(
        screen.getByText(
          "Necitite: 0. Actualizări despre cont și starea rapoartelor.",
        ),
      ).toBeVisible(),
    )
    expect(screen.getAllByText("Citită").length).toBeGreaterThan(0)
  })

  it("marks all recipient notifications through the server result and refreshes the count", async () => {
    asRole("PSYCHOLOGIST")
    let unread = 2
    let listReads = 0
    let readAllCalls = 0
    server.use(
      http.get(`${api}/notifications/unread-count`, () =>
        HttpResponse.json(unread),
      ),
      http.get(`${api}/notifications`, () => {
        listReads += 1
        return HttpResponse.json({
          content: [],
          totalElements: 0,
          totalPages: 0,
          number: 0,
          size: 25,
        })
      }),
      http.post(`${api}/notifications/read-all`, () => {
        readAllCalls += 1
        unread = 0
        return HttpResponse.json({ updatedCount: 2 })
      }),
    )

    const user = userEvent.setup()
    render(<App router={createTestRouter(["/notifications"])} />)
    expect(await screen.findByText("Nu există notificări")).toBeVisible()
    await user.click(
      await screen.findByRole("button", { name: "Marchează toate ca citite" }),
    )
    expect(
      await screen.findByText("2 notificări au fost marcate ca citite."),
    ).toBeVisible()
    await waitFor(() =>
      expect(
        screen.getByText(
          "Necitite: 0. Actualizări despre cont și starea rapoartelor.",
        ),
      ).toBeVisible(),
    )
    expect(readAllCalls).toBe(1)
    expect(listReads).toBeGreaterThan(1)
  })

  it("does not show a failed read as successful or reveal server error details", async () => {
    asRole("PSYCHOLOGIST")
    server.use(
      http.get(`${api}/notifications/unread-count`, () => HttpResponse.json(1)),
      http.get(`${api}/notifications`, () =>
        HttpResponse.json({
          content: [
            {
              id: notificationId,
              type: "ACCESS_ROLE_CHANGED",
              title: "Private title",
              message: "Private message",
              createdAt: "2026-05-03T10:00:00Z",
              readAt: null,
            },
          ],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 25,
        }),
      ),
      http.post(`${api}/notifications/${notificationId}/read`, () =>
        HttpResponse.json(
          {
            status: 500,
            code: "INTERNAL_ERROR",
            detail: "private backend detail",
          },
          {
            status: 500,
            headers: { "Content-Type": "application/problem+json" },
          },
        ),
      ),
    )

    const user = userEvent.setup()
    render(<App router={createTestRouter(["/notifications"])} />)
    await screen.findByText("Rolul de acces al contului a fost modificat.")
    await user.click(
      screen.getByRole("button", { name: "Marchează ca citită" }),
    )
    expect(
      await screen.findByText("Notificarea nu a putut fi actualizată."),
    ).toBeVisible()
    expect(screen.getByText("Necitită")).toBeVisible()
    expect(screen.queryByText(/Private/)).not.toBeInTheDocument()
    expect(screen.queryByText("private backend detail")).not.toBeInTheDocument()
  })

  it("allows NO_ROLE accounts to view their own notification page", async () => {
    asRole("NO_ROLE")
    server.use(
      http.get(`${api}/notifications/unread-count`, () => HttpResponse.json(0)),
      http.get(`${api}/notifications`, () =>
        HttpResponse.json({
          content: [],
          totalElements: 0,
          totalPages: 0,
          number: 0,
          size: 25,
        }),
      ),
    )

    render(<App router={createTestRouter(["/notifications"])} />)
    expect(await screen.findByText("Nu există notificări")).toBeVisible()
    expect(screen.getByRole("heading", { name: "Notificări" })).toBeVisible()
  })

  it("does not announce a stale unread count after its refresh fails", async () => {
    asRole("PSYCHOLOGIST")
    queryClient.setQueryData(notificationKeys.unreadCount(), 7, {
      updatedAt: Date.now() - 16_000,
    })
    server.use(
      http.get(`${api}/notifications/unread-count`, () =>
        HttpResponse.json(
          { status: 429, code: "RATE_LIMITED" },
          {
            status: 429,
            headers: { "Content-Type": "application/problem+json" },
          },
        ),
      ),
      http.get(`${api}/notifications`, () =>
        HttpResponse.json({
          content: [],
          totalElements: 0,
          totalPages: 0,
          number: 0,
          size: 25,
        }),
      ),
    )

    render(<App router={createTestRouter(["/notifications"])} />)

    expect(
      await screen.findByText(
        "Numărul notificărilor necitite nu este disponibil momentan.",
        {},
        { timeout: 5_000 },
      ),
    ).toBeVisible()
    const bellButton = screen
      .getAllByRole("button")
      .find((button) => button.querySelector("svg.lucide-bell"))
    expect(bellButton).toHaveAttribute(
      "aria-label",
      "Notificări, numărul celor necitite nu este disponibil",
    )
    expect(bellButton?.getAttribute("aria-label")).not.toBe(
      "Notificări, 0 necitite",
    )
  })
})
