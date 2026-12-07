import { http, HttpResponse } from "msw"
import { setupServer } from "msw/node"

export const server = setupServer(
  http.get("http://localhost:3000/api/v1/auth/csrf", () => {
    return HttpResponse.json({ token: "test-only-csrf-token" })
  }),
  http.get("http://localhost:3000/api/v1/users/me", () =>
    HttpResponse.json(
      {
        type: "about:blank",
        title: "Unauthorized",
        status: 401,
        code: "UNAUTHENTICATED",
      },
      { status: 401, headers: { "Content-Type": "application/problem+json" } },
    ),
  ),
  http.get("http://localhost:3000/api/v1/notifications/unread-count", () =>
    HttpResponse.json(0),
  ),
  http.get("http://localhost:3000/api/v1/notifications", ({ request }) => {
    const params = new URL(request.url).searchParams
    return HttpResponse.json({
      content: [],
      totalElements: 0,
      totalPages: 0,
      number: Number(params.get("page") ?? 0),
      size: Number(params.get("size") ?? 25),
    })
  }),
  http.get("http://localhost:3000/api/v1/dashboard", () =>
    HttpResponse.json({
      dashboardType: "professional",
      role: "PSYCHOLOGIST",
      heading: "Fictional professional dashboard",
      generatedAt: "2026-01-01T00:00:00Z",
      students: { assignedTotal: 0, ces: 0, atRisk: 0, normal: 0 },
      upcomingAppointments: [],
    }),
  ),
  http.get("http://localhost:3000/api/v1/audit-events", ({ request }) => {
    const params = new URL(request.url).searchParams
    return HttpResponse.json({
      content: [],
      totalElements: 0,
      totalPages: 0,
      number: Number(params.get("page") ?? 0),
      size: Number(params.get("size") ?? 25),
    })
  }),
)
