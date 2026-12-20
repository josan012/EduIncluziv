import { render, screen } from "@testing-library/react"
import { http, HttpResponse } from "msw"
import { afterEach, describe, expect, it } from "vitest"

import { App } from "@/app/App"
import { queryClient } from "@/app/queryClient"
import { createTestRouter } from "@/app/router"
import { server } from "@/test/server"

const api = "http://localhost:3000/api/v1"

afterEach(() => {
  queryClient.clear()
  server.resetHandlers()
})

function authenticate(role: string) {
  server.use(
    http.get(`${api}/users/me`, () =>
      HttpResponse.json({
        id: "00000000-0000-4000-8000-000000000101",
        email: "fictional.dashboard@example.invalid",
        displayName: "Fictional Dashboard User",
        role,
        status: "ACTIVE",
        mfaEnabled: false,
      }),
    ),
  )
}

describe("role dashboards", () => {
  it("maps only administrative account metrics and does not request student records", async () => {
    authenticate("ADMIN")
    let studentRequests = 0
    let auditPageSize: string | null = null
    server.use(
      http.get(`${api}/dashboard`, () =>
        HttpResponse.json({
          dashboardType: "administrator",
          role: "ADMIN",
          heading: "ignored server heading",
          generatedAt: "2026-12-01T10:00:00Z",
          registeredAccounts: 9,
          awaitingRoleAssignment: 2,
          suspendedAccounts: 1,
          accountsByRole: {
            ADMIN: 1,
            PSYCHOLOGIST: 3,
            PSYCHOPEDAGOGUE: 2,
            SUPPORT_TEACHER: 1,
            NO_ROLE: 2,
          },
        }),
      ),
      http.get(`${api}/students`, () => {
        studentRequests += 1
        return HttpResponse.json({ content: [], totalElements: 0 })
      }),
      http.get(`${api}/audit-events`, ({ request }) => {
        auditPageSize = new URL(request.url).searchParams.get("size")
        return HttpResponse.json({
          content: [
            {
              id: "00000000-0000-4000-8000-000000000112",
              actorUserId: "00000000-0000-4000-8000-000000000113",
              action: "USER_SUSPENDED",
              resourceType: "USER",
              resourceId: "CONFIDENTIAL-RESOURCE-ID",
              outcome: "SUCCEEDED",
              occurredAt: "2026-12-01T10:00:00Z",
            },
          ],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 5,
        })
      }),
    )

    render(<App router={createTestRouter(["/"])} />)
    expect(await screen.findByText("Conturi înregistrate")).toBeVisible()
    expect(
      screen.getByText("Conturi în așteptarea atribuirii rolului"),
    ).toBeVisible()
    expect(screen.getByText("Conturi suspendate")).toBeVisible()
    expect(screen.getByText("Psiholog")).toBeVisible()
    expect(await screen.findByText("USER_SUSPENDED")).toBeVisible()
    expect(screen.getByText("3", { selector: "td" })).toBeVisible()
    expect(screen.getAllByText("2", { selector: "td" })).toHaveLength(2)
    expect(screen.getAllByText("1", { selector: "td" })).toHaveLength(2)
    expect(
      screen.queryByText("CONFIDENTIAL-RESOURCE-ID"),
    ).not.toBeInTheDocument()
    expect(auditPageSize).toBe("5")
    expect(studentRequests).toBe(0)
  })

  it.each(["PSYCHOLOGIST", "PSYCHOPEDAGOGUE", "SUPPORT_TEACHER"] as const)(
    "renders the authorized professional projection for %s with an accessible data alternative",
    async (role) => {
      authenticate(role)
      server.use(
        http.get(`${api}/dashboard`, () =>
          HttpResponse.json({
            dashboardType: "professional",
            role,
            heading: "ignored server heading",
            generatedAt: "2026-12-01T10:00:00Z",
            students: { assignedTotal: 12, ces: 4, atRisk: 3, normal: 5 },
            upcomingAppointments: [
              {
                id: "00000000-0000-4000-8000-000000000111",
                title: "Planning meeting",
                activityType: "PERSONAL",
                startsAt: "2026-12-07T08:00:00Z",
                endsAt: "2026-12-07T08:30:00Z",
                timeZoneId: "Europe/Chisinau",
                location: "Office",
              },
            ],
          }),
        ),
      )

      render(<App router={createTestRouter(["/"])} />)
      expect(await screen.findByText("Elevi atribuiți")).toBeVisible()
      expect(screen.getByText("12")).toBeVisible()
      expect(
        screen.getByRole("table", { name: /Categorii de elevi/ }),
      ).toBeVisible()
      expect(screen.getByText("Cerințe educaționale speciale")).toBeVisible()
      expect(screen.getByText("4", { selector: "td" })).toBeVisible()
      expect(screen.getByText("3", { selector: "td" })).toBeVisible()
      expect(screen.getByText("5", { selector: "td" })).toBeVisible()
      expect(screen.getByText("Planning meeting")).toBeVisible()
      expect(
        screen.queryByText(/diagnostic|observație clinică/i),
      ).not.toBeInTheDocument()
    },
  )

  it("treats missing upcoming appointments as an honest empty state", async () => {
    authenticate("PSYCHOLOGIST")
    server.use(
      http.get(`${api}/dashboard`, () =>
        HttpResponse.json({
          dashboardType: "professional",
          role: "PSYCHOLOGIST",
          students: { assignedTotal: 0, ces: 0, atRisk: 0, normal: 0 },
          upcomingAppointments: [],
        }),
      ),
    )
    render(<App router={createTestRouter(["/"])} />)
    expect(
      await screen.findByText("Nu există programări viitoare"),
    ).toBeVisible()
    expect(screen.getAllByText("0").length).toBeGreaterThan(0)
  })

  it.each([
    [
      "a professional projection paired with an administrator role",
      {
        dashboardType: "professional",
        role: "ADMIN",
        students: { assignedTotal: 0, ces: 0, atRisk: 0, normal: 0 },
        upcomingAppointments: [],
      },
    ],
    [
      "an administrator projection missing a role count",
      {
        dashboardType: "administrator",
        role: "ADMIN",
        registeredAccounts: 0,
        awaitingRoleAssignment: 0,
        suspendedAccounts: 0,
        accountsByRole: {
          ADMIN: 1,
          PSYCHOLOGIST: 0,
          PSYCHOPEDAGOGUE: 0,
          SUPPORT_TEACHER: 0,
        },
      },
    ],
  ])(
    "fails closed for %s rather than showing fabricated zeroes",
    async (_, body) => {
      authenticate("ADMIN")
      server.use(http.get(`${api}/dashboard`, () => HttpResponse.json(body)))

      render(<App router={createTestRouter(["/"])} />)

      expect(
        await screen.findByText(
          "Panoul nu a putut fi încărcat. Încercați din nou.",
        ),
      ).toBeVisible()
      expect(screen.queryByText("Conturi înregistrate")).not.toBeInTheDocument()
      expect(screen.queryByText("Elevi atribuiți")).not.toBeInTheDocument()
    },
  )
})
