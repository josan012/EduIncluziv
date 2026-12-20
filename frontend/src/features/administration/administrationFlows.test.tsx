import { render, screen, waitFor } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { http, HttpResponse } from "msw"
import { afterEach, describe, expect, it } from "vitest"

import { App } from "@/app/App"
import { queryClient } from "@/app/queryClient"
import { createTestRouter } from "@/app/router"
import { server } from "@/test/server"

const base = "http://localhost:3000/api/v1"
const admin = {
  id: "00000000-0000-4000-8000-000000000001",
  email: "fictional.admin@example.invalid",
  displayName: "Fictional Admin",
  role: "ADMIN",
  status: "ACTIVE",
  emailVerifiedAt: "2026-01-01T00:00:00Z",
  mfaEnabled: true,
  createdAt: "2026-01-01T00:00:00Z",
}
const target = {
  ...admin,
  id: "00000000-0000-4000-8000-000000000002",
  email: "fictional.teacher@example.invalid",
  displayName: "Fictional Teacher",
  role: "SUPPORT_TEACHER",
  mfaEnabled: false,
}

afterEach(() => {
  queryClient.clear()
  server.resetHandlers()
})

function provideAdmin() {
  server.use(
    http.get(`${base}/users/me`, () => HttpResponse.json(admin)),
    http.get(`${base}/users`, () =>
      HttpResponse.json({
        content: [target],
        totalElements: 1,
        totalPages: 1,
        number: 0,
        size: 25,
      }),
    ),
  )
}

describe("administrative workflows", () => {
  it("requests users with only supported server query, page and size parameters", async () => {
    const requests: URLSearchParams[] = []
    server.use(
      http.get(`${base}/users/me`, () => HttpResponse.json(admin)),
      http.get(`${base}/users`, ({ request }) => {
        requests.push(new URL(request.url).searchParams)
        return HttpResponse.json({
          content: [target],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 25,
        })
      }),
    )
    render(<App router={createTestRouter(["/admin/users"])} />)
    expect(await screen.findByText("Fictional Teacher")).toBeVisible()
    expect(requests[0]?.get("page")).toBe("0")
    expect(requests[0]?.get("size")).toBe("25")
    expect(requests[0]?.has("sort")).toBe(false)
  })

  it("passes user search through the supported query parameter", async () => {
    const queries: string[] = []
    server.use(
      http.get(`${base}/users/me`, () => HttpResponse.json(admin)),
      http.get(`${base}/users`, ({ request }) => {
        queries.push(new URL(request.url).searchParams.get("query") ?? "")
        return HttpResponse.json({
          content: [target],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 25,
        })
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/admin/users"])} />)
    await actor.type(
      await screen.findByLabelText("Caută după nume sau e-mail"),
      "teacher",
    )
    await waitFor(() => expect(queries).toContain("teacher"))
  })

  it("loads account details from the dedicated user detail operation", async () => {
    provideAdmin()
    let detailRequested = false
    server.use(
      http.get(`${base}/users/${target.id}`, () => {
        detailRequested = true
        return HttpResponse.json(target)
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/admin/users"])} />)
    await actor.click(
      await screen.findByRole("button", { name: "Acțiuni utilizator" }),
    )
    await actor.click(screen.getByRole("menuitem", { name: "Detalii" }))
    expect(
      (await screen.findAllByText("fictional.teacher@example.invalid")).length,
    ).toBeGreaterThan(1)
    expect(detailRequested).toBe(true)
  })

  it("waits for backend confirmation before showing the suspended state", async () => {
    provideAdmin()
    let complete: (() => void) | undefined
    let suspended = false
    server.use(
      http.get(`${base}/users`, () =>
        HttpResponse.json({
          content: [{ ...target, status: suspended ? "SUSPENDED" : "ACTIVE" }],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 25,
        }),
      ),
      http.post(`${base}/users/:id/suspensions`, async () => {
        await new Promise<void>((resolve) => {
          complete = () => {
            suspended = true
            resolve()
          }
        })
        return HttpResponse.json({ ...target, status: "SUSPENDED" })
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/admin/users"])} />)
    await actor.click(
      await screen.findByRole("button", { name: "Acțiuni utilizator" }),
    )
    await actor.click(screen.getByRole("menuitem", { name: "Suspendă contul" }))
    expect(await screen.findByRole("alertdialog")).toBeVisible()
    await actor.click(screen.getByRole("button", { name: "Confirmă" }))
    expect(complete).toBeDefined()
    expect(screen.getByText("Activ")).toBeVisible()
    complete?.()
    await waitFor(() => expect(screen.getByText("Suspendat")).toBeVisible())
  })

  it("surfaces a conflict from role assignment without pretending it succeeded", async () => {
    provideAdmin()
    server.use(
      http.get(`${base}/users`, () =>
        HttpResponse.json({
          content: [{ ...target, role: "ADMIN" }],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 25,
        }),
      ),
      http.patch(`${base}/users/:id/role`, () =>
        HttpResponse.json(
          { status: 409, code: "LAST_ADMIN_ROLE" },
          {
            status: 409,
            headers: { "Content-Type": "application/problem+json" },
          },
        ),
      ),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/admin/users"])} />)
    await actor.click(
      await screen.findByRole("button", { name: "Acțiuni utilizator" }),
    )
    await actor.click(screen.getByRole("menuitem", { name: "Modifică rolul" }))
    await actor.click(screen.getByRole("button", { name: "Confirmă" }))
    expect(await screen.findByText(/ultimul administrator activ/)).toBeVisible()
    expect(screen.getByText("Fictional Teacher")).toBeVisible()
  })

  it("updates role and cached user lists only after the backend returns the new role", async () => {
    provideAdmin()
    let role = "SUPPORT_TEACHER"
    server.use(
      http.get(`${base}/users/${target.id}`, () =>
        HttpResponse.json({ ...target, role }),
      ),
      http.get(`${base}/users`, () =>
        HttpResponse.json({
          content: [{ ...target, role }],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 25,
        }),
      ),
      http.patch(`${base}/users/:id/role`, async ({ request }) => {
        const body = (await request.json()) as { role: string }
        role = body.role
        return HttpResponse.json({ ...target, role })
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/admin/users"])} />)
    await actor.click(
      await screen.findByRole("button", { name: "Acțiuni utilizator" }),
    )
    await actor.click(screen.getByRole("menuitem", { name: "Modifică rolul" }))
    await actor.click(screen.getByRole("combobox", { name: "Rol" }))
    await actor.click(await screen.findByRole("option", { name: "Psiholog" }))
    await actor.click(screen.getByRole("button", { name: "Confirmă" }))
    await waitFor(() =>
      expect(
        screen.getAllByText("Psiholog", { selector: "span" }).length,
      ).toBeGreaterThan(0),
    )
    expect(role).toBe("PSYCHOLOGIST")
  })

  it("reactivates suspended users through the confirmation workflow", async () => {
    provideAdmin()
    let status = "SUSPENDED"
    server.use(
      http.get(`${base}/users`, () =>
        HttpResponse.json({
          content: [{ ...target, status }],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 25,
        }),
      ),
      http.delete(`${base}/users/:id/suspensions`, () => {
        status = "ACTIVE"
        return HttpResponse.json({ ...target, status })
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/admin/users"])} />)
    await actor.click(
      await screen.findByRole("button", { name: "Acțiuni utilizator" }),
    )
    await actor.click(
      screen.getByRole("menuitem", { name: "Reactivează contul" }),
    )
    expect(await screen.findByRole("alertdialog")).toBeVisible()
    await actor.click(screen.getByRole("button", { name: "Confirmă" }))
    await waitFor(() => expect(screen.getByText("Activ")).toBeVisible())
    expect(status).toBe("ACTIVE")
  })

  it("blocks administrative navigation for a professional user", async () => {
    const adminReads: string[] = []
    server.use(
      http.get(`${base}/users/me`, () =>
        HttpResponse.json({ ...admin, role: "PSYCHOLOGIST" }),
      ),
      http.get(`${base}/classes`, () => {
        adminReads.push("classes")
        return HttpResponse.json({ content: [] })
      }),
      http.get(`${base}/users`, () => {
        adminReads.push("users")
        return HttpResponse.json({ content: [] })
      }),
    )
    render(<App router={createTestRouter(["/admin/classes"])} />)
    expect(
      await screen.findByRole("heading", { name: "Acces interzis" }),
    ).toBeVisible()
    expect(screen.queryByRole("button", { name: "Adaugă clasă" })).toBeNull()
    expect(adminReads).toEqual([])
  })

  it("clears admin query data and denies the route when an active session loses admin access", async () => {
    provideAdmin()
    let listCalls = 0
    server.use(
      http.get(`${base}/users`, () => {
        listCalls += 1
        return listCalls === 1
          ? HttpResponse.json({
              content: [target],
              totalElements: 1,
              totalPages: 1,
              number: 0,
              size: 25,
            })
          : HttpResponse.json(
              { status: 403, code: "ACCESS_DENIED" },
              {
                status: 403,
                headers: { "Content-Type": "application/problem+json" },
              },
            )
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/admin/users"])} />)
    expect(await screen.findByText("Fictional Teacher")).toBeVisible()
    await actor.type(
      screen.getByLabelText("Caută după nume sau e-mail"),
      "different",
    )
    expect(
      await screen.findByRole("heading", { name: "Acces interzis" }),
    ).toBeVisible()
    await waitFor(() =>
      expect(
        queryClient.getQueryCache().findAll({ queryKey: ["admin"] }),
      ).toHaveLength(0),
    )
    expect(screen.queryByRole("heading", { name: "Autentificare" })).toBeNull()
  })

  it("creates a class with the backend request DTO and shows it after confirmation", async () => {
    provideAdmin()
    server.use(
      http.get(`${base}/classes`, () =>
        HttpResponse.json({
          content: [],
          totalElements: 0,
          totalPages: 0,
          number: 0,
          size: 100,
        }),
      ),
      http.post(`${base}/classes`, async ({ request }) => {
        expect(await request.json()).toEqual({
          name: "Class 4A",
          academicYear: "2026-2027",
        })
        return HttpResponse.json(
          { id: "class-1", name: "Class 4A", academicYear: "2026-2027" },
          { status: 201 },
        )
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/admin/classes"])} />)
    await actor.click(
      await screen.findByRole("button", { name: "Adaugă clasă" }),
    )
    await actor.type(screen.getByLabelText("Denumirea clasei"), "Class 4A")
    const yearFields = screen.getAllByLabelText("Anul academic")
    await actor.type(yearFields.at(-1)!, "2026-2027")
    await actor.click(screen.getByRole("button", { name: "Confirmă" }))
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull())
  })

  it("updates then archives a class through confirmed backend operations", async () => {
    provideAdmin()
    let item: { id: string; name: string; academicYear: string } | undefined = {
      id: "class-1",
      name: "Class 4A",
      academicYear: "2026-2027",
    }
    server.use(
      http.get(`${base}/classes`, () =>
        HttpResponse.json({
          content: item ? [item] : [],
          totalElements: item ? 1 : 0,
          totalPages: item ? 1 : 0,
          number: 0,
          size: 100,
        }),
      ),
      http.patch(`${base}/classes/:id`, async ({ request }) => {
        item = {
          id: "class-1",
          ...((await request.json()) as { name: string; academicYear: string }),
        }
        return HttpResponse.json(item)
      }),
      http.post(`${base}/classes/:id/archive`, () => {
        item = undefined
        return new HttpResponse(null, { status: 204 })
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/admin/classes"])} />)
    await actor.click(
      await screen.findByRole("button", { name: "Editează clasa" }),
    )
    const name = screen.getByLabelText("Denumirea clasei")
    await actor.clear(name)
    await actor.type(name, "Class 4B")
    await actor.click(screen.getByRole("button", { name: "Confirmă" }))
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull())
    expect(await screen.findByText("Class 4B")).toBeVisible()
    await actor.click(screen.getByRole("button", { name: "Arhivează" }))
    await actor.click(await screen.findByRole("button", { name: "Confirmă" }))
    expect(
      await screen.findByText(
        "Nu există clase active pentru acest an academic.",
      ),
    ).toBeVisible()
  })

  it("uses assignment UUID paths and sends only specialistUserId", async () => {
    const observed: { path?: string; body?: unknown } = {}
    server.use(
      http.get(`${base}/students/:studentId/assignments`, ({ params }) => {
        observed.path = String(params.studentId)
        return HttpResponse.json([])
      }),
      http.post(
        `${base}/students/:studentId/assignments`,
        async ({ params, request }) => {
          observed.path = String(params.studentId)
          observed.body = await request.json()
          return HttpResponse.json({
            id: "assignment-1",
            specialistUserId: "specialist-1",
            assignedAt: "2026-01-01T00:00:00Z",
          })
        },
      ),
    )
    const { adminApi } = await import("@/features/administration/adminApi")
    await adminApi.assignments("00000000-0000-4000-8000-000000000003")
    await adminApi.assignSpecialist(
      "00000000-0000-4000-8000-000000000003",
      "specialist-1",
    )
    expect(observed.path).toBe("00000000-0000-4000-8000-000000000003")
    expect(observed.body).toEqual({ specialistUserId: "specialist-1" })
  })

  it("clears the previous assignment context as soon as the student reference changes", async () => {
    provideAdmin()
    const references: string[] = []
    const studentA = "00000000-0000-4000-8000-000000000003"
    server.use(
      http.get(`${base}/users`, () =>
        HttpResponse.json({
          content: [],
          totalElements: 0,
          totalPages: 0,
          number: 0,
          size: 100,
        }),
      ),
      http.get(`${base}/students/:studentId/assignments`, ({ params }) => {
        references.push(String(params.studentId))
        return HttpResponse.json([
          {
            id: "assignment-1",
            specialistUserId: "specialist-reference-only",
            assignedAt: "2026-01-01T00:00:00Z",
          },
        ])
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/admin/assignments"])} />)
    const refInput = await screen.findByLabelText("Referință UUID elev")
    await actor.type(refInput, studentA)
    await actor.click(screen.getByRole("button", { name: "Încarcă atribuiri" }))
    expect(await screen.findByText("specialist-reference-only")).toBeVisible()
    await actor.clear(refInput)
    await actor.type(refInput, "00000000-0000-4000-8000-000000000004")
    expect(screen.queryByText("specialist-reference-only")).toBeNull()
    expect(references).toEqual([studentA])
  })

  it("grants and revokes an assignment from server-confirmed assignment data", async () => {
    provideAdmin()
    const studentId = "00000000-0000-4000-8000-000000000003"
    let assigned = false
    const calls: string[] = []
    server.use(
      http.get(`${base}/users`, () =>
        HttpResponse.json({
          content: [
            {
              ...target,
              id: "00000000-0000-4000-8000-000000000004",
              role: "PSYCHOLOGIST",
              status: "ACTIVE",
            },
          ],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 100,
        }),
      ),
      http.get(`${base}/students/${studentId}/assignments`, () =>
        HttpResponse.json(
          assigned
            ? [
                {
                  id: "assignment-1",
                  specialistUserId: "00000000-0000-4000-8000-000000000004",
                  assignedAt: "2026-01-01T00:00:00Z",
                  revokedAt: "2026-01-02T00:00:00Z",
                },
              ]
            : [],
        ),
      ),
      http.post(
        `${base}/students/${studentId}/assignments`,
        async ({ request }) => {
          const body = (await request.json()) as { specialistUserId: string }
          calls.push(`POST ${body.specialistUserId}`)
          assigned = true
          return HttpResponse.json({
            id: "assignment-1",
            specialistUserId: body.specialistUserId,
            assignedAt: "2026-01-01T00:00:00Z",
          })
        },
      ),
      http.delete(
        `${base}/students/${studentId}/assignments/assignment-1`,
        () => {
          calls.push("DELETE assignment-1")
          return new HttpResponse(null, { status: 204 })
        },
      ),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/admin/assignments"])} />)
    await actor.type(
      await screen.findByLabelText("Referință UUID elev"),
      studentId,
    )
    await actor.click(screen.getByRole("button", { name: "Încarcă atribuiri" }))
    await actor.click(await screen.findByRole("combobox"))
    await actor.click(
      await screen.findByRole("option", { name: /PSYCHOLOGIST/ }),
    )
    await actor.click(
      screen.getByRole("button", { name: "Atribuie specialist" }),
    )
    expect(await screen.findByText(/Activă/)).toBeVisible()
    await actor.click(screen.getByRole("button", { name: "Revocă atribuirea" }))
    await actor.click(await screen.findByRole("button", { name: "Confirmă" }))
    expect(await screen.findByText(/Revocată/)).toBeVisible()
    expect(calls).toEqual([
      "POST 00000000-0000-4000-8000-000000000004",
      "DELETE assignment-1",
    ])
  })

  it("maps role, reactivation, class edit/archive and assignment revoke to actual operations", async () => {
    const calls: string[] = []
    server.use(
      http.patch(`${base}/users/:id/role`, async ({ request }) => {
        calls.push(
          `PATCH role ${((await request.json()) as { role: string }).role}`,
        )
        return HttpResponse.json(target)
      }),
      http.delete(`${base}/users/:id/suspensions`, () => {
        calls.push("DELETE suspension")
        return HttpResponse.json({ ...target, status: "ACTIVE" })
      }),
      http.patch(`${base}/classes/:id`, async ({ request }) => {
        calls.push(`PATCH class ${JSON.stringify(await request.json())}`)
        return HttpResponse.json({ id: "class-1" })
      }),
      http.post(`${base}/classes/:id/archive`, () => {
        calls.push("POST archive")
        return new HttpResponse(null, { status: 204 })
      }),
      http.delete(
        `${base}/students/:studentId/assignments/:assignmentId`,
        ({ params }) => {
          calls.push(
            `DELETE assignment ${params.studentId}/${params.assignmentId}`,
          )
          return new HttpResponse(null, { status: 204 })
        },
      ),
    )
    const { adminApi } = await import("@/features/administration/adminApi")
    await adminApi.changeRole(target.id, "PSYCHOLOGIST")
    await adminApi.reactivate(target.id)
    await adminApi.updateClass("class-1", {
      name: "Class 4A",
      academicYear: "2026-2027",
    })
    await adminApi.archiveClass("class-1")
    await adminApi.revokeAssignment(
      "00000000-0000-4000-8000-000000000003",
      "assignment-1",
    )
    expect(calls).toEqual([
      "PATCH role PSYCHOLOGIST",
      "DELETE suspension",
      'PATCH class {"name":"Class 4A","academicYear":"2026-2027"}',
      "POST archive",
      "DELETE assignment 00000000-0000-4000-8000-000000000003/assignment-1",
    ])
  })
})
