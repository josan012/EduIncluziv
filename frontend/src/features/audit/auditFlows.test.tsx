import { render, screen, waitFor } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { http, HttpResponse } from "msw"
import { afterEach, describe, expect, it } from "vitest"

import { App } from "@/app/App"
import { queryClient } from "@/app/queryClient"
import { createTestRouter } from "@/app/router"
import { auditKeys } from "@/features/audit/auditQueries"
import { server } from "@/test/server"

const api = "http://localhost:3000/api/v1"
const admin = {
  id: "00000000-0000-4000-8000-000000000131",
  email: "fictional.admin@example.invalid",
  displayName: "Fictional Admin",
  role: "ADMIN",
  status: "ACTIVE",
  mfaEnabled: true,
}

afterEach(() => {
  queryClient.clear()
  server.resetHandlers()
})

function authenticate(role: string) {
  server.use(
    http.get(`${api}/users/me`, () => HttpResponse.json({ ...admin, role })),
  )
}

describe("administrative audit listing", () => {
  it("uses supported filters and server pagination while redacting resource identifiers", async () => {
    authenticate("ADMIN")
    const queries: URLSearchParams[] = []
    server.use(
      http.get(`${api}/audit-events`, ({ request }) => {
        const params = new URL(request.url).searchParams
        queries.push(params)
        const page = Number(params.get("page") ?? 0)
        return HttpResponse.json({
          content: [
            {
              id: "00000000-0000-4000-8000-000000000132",
              actorUserId: "00000000-0000-4000-8000-000000000133",
              actorDisplayName: "Mihai Popescu",
              action: page === 0 ? "USER_SUSPENDED" : "USER_REACTIVATED",
              resourceType: "USER",
              resourceId: "CONFIDENTIAL-RESOURCE-REFERENCE",
              outcome: "SUCCEEDED",
              occurredAt: "2026-12-01T10:00:00Z",
            },
          ],
          totalElements: 2,
          totalPages: 2,
          number: page,
          size: Number(params.get("size") ?? 25),
        })
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/admin/audit"])} />)
    expect(
      await screen.findByText(
        `Datele și orele sunt interpretate în fusul acestui browser: ${Intl.DateTimeFormat().resolvedOptions().timeZone || "UTC"}.`,
      ),
    ).toBeVisible()
    expect(await screen.findByText("USER_SUSPENDED")).toBeVisible()
    expect(
      screen.queryByText("CONFIDENTIAL-RESOURCE-REFERENCE"),
    ).not.toBeInTheDocument()
    expect(screen.getByText("Mihai Popescu")).toBeVisible()

    await actor.type(
      screen.getByLabelText("UUID actor"),
      "00000000-0000-4000-8000-000000000133",
    )
    await actor.type(screen.getByLabelText("Acțiune"), "USER_SUSPENDED")
    await actor.type(screen.getByLabelText("Tip entitate"), "USER")
    await actor.type(screen.getByLabelText("De la"), "2026-11-30T10:00")
    await actor.type(screen.getByLabelText("Până la"), "2026-12-02T10:00")
    await actor.click(screen.getByRole("button", { name: "Aplică filtrele" }))
    await waitFor(() => expect(queries.length).toBeGreaterThan(1))
    const applied = queries.at(-1)
    expect(applied?.get("actorId")).toBe("00000000-0000-4000-8000-000000000133")
    expect(applied?.get("action")).toBe("USER_SUSPENDED")
    expect(applied?.get("resourceType")).toBe("USER")
    expect(applied?.get("from")).toBe(
      new Date("2026-11-30T10:00").toISOString(),
    )
    expect(applied?.get("to")).toBe(new Date("2026-12-02T10:00").toISOString())
    expect(applied?.get("size")).toBe("25")
    expect(applied?.get("outcome")).toBeNull()
    expect(applied?.has("sort")).toBe(false)

    await actor.click(screen.getByRole("button", { name: "Pagina următoare" }))
    expect(await screen.findByText("USER_REACTIVATED")).toBeVisible()
    expect(queries.at(-1)?.get("page")).toBe("1")
  })

  it("does not request audit events for non-administrative roles", async () => {
    authenticate("PSYCHOLOGIST")
    let calls = 0
    server.use(
      http.get(`${api}/audit-events`, () => {
        calls += 1
        return HttpResponse.json({ content: [] })
      }),
    )
    render(<App router={createTestRouter(["/admin/audit"])} />)
    expect(await screen.findByText("Acces interzis")).toBeVisible()
    expect(calls).toBe(0)
    expect(
      queryClient.getQueryCache().findAll({ queryKey: auditKeys.all }),
    ).toHaveLength(0)
  })

  it("rejects a reversed date range without issuing another API request", async () => {
    authenticate("ADMIN")
    let calls = 0
    server.use(
      http.get(`${api}/audit-events`, () => {
        calls += 1
        return HttpResponse.json({
          content: [],
          totalElements: 0,
          totalPages: 0,
          number: 0,
          size: 25,
        })
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/admin/audit"])} />)
    await screen.findByText("Nu există evenimente")
    const initialCalls = calls

    await actor.type(screen.getByLabelText("De la"), "2026-12-02T10:00")
    await actor.type(screen.getByLabelText("Până la"), "2026-12-01T10:00")
    await actor.click(screen.getByRole("button", { name: "Aplică filtrele" }))

    expect(
      await screen.findByText(
        "Data de început trebuie să fie anterioară datei de sfârșit.",
      ),
    ).toBeVisible()
    expect(calls).toBe(initialCalls)
  })

  it("removes audit cache when the backend denies a previously allowed administrator", async () => {
    authenticate("ADMIN")
    queryClient.setQueryData(auditKeys.list({ page: 0, size: 25 }), {
      content: [
        {
          id: "00000000-0000-4000-8000-000000000134",
          actorUserId: "00000000-0000-4000-8000-000000000135",
          action: "CONFIDENTIAL_CACHED_ACTION",
          resourceType: "STUDENT",
          resourceId: "cached-private-resource",
          outcome: "SUCCEEDED",
          occurredAt: "2026-12-01T10:00:00Z",
        },
      ],
    })
    server.use(
      http.get(`${api}/audit-events`, () =>
        HttpResponse.json(
          { status: 403, code: "FORBIDDEN" },
          {
            status: 403,
            headers: { "Content-Type": "application/problem+json" },
          },
        ),
      ),
    )
    render(<App router={createTestRouter(["/admin/audit"])} />)
    expect(
      await screen.findByText(
        "Accesul la jurnalul de audit a fost refuzat de server.",
      ),
    ).toBeVisible()
    await waitFor(() => {
      const query = queryClient
        .getQueryCache()
        .find({ queryKey: auditKeys.list({ page: 0, size: 25 }) })
      expect(query).toBeDefined()
      expect(query?.state.data).toBeUndefined()
    })
  })
})
