import { render, screen, waitFor, within } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { http, HttpResponse } from "msw"
import { afterEach, describe, expect, it } from "vitest"

import { App } from "@/app/App"
import { queryClient } from "@/app/queryClient"
import { createTestRouter } from "@/app/router"
import { server } from "@/test/server"

const api = "http://localhost:3000/api/v1"
const professional = {
  id: "00000000-0000-4000-8000-000000000011",
  email: "fictional.professional@example.invalid",
  displayName: "Fictional Professional",
  role: "PSYCHOLOGIST",
  status: "ACTIVE",
  emailVerifiedAt: "2026-01-01T00:00:00Z",
  mfaEnabled: true,
  createdAt: "2026-01-01T00:00:00Z",
}
const schoolClass = {
  id: "00000000-0000-4000-8000-000000000021",
  name: "Clasa 4A",
  academicYear: "2026-2027",
}
const student = {
  id: "00000000-0000-4000-8000-000000000031",
  registrationCode: "FICTIONAL-001",
  firstName: "Elev",
  lastName: "Fictiv",
  dateOfBirth: "2014-03-10",
  status: "CES",
  schoolClassId: schoolClass.id,
  schoolClassName: schoolClass.name,
  academicYear: schoolClass.academicYear,
  archivedAt: null,
  createdAt: "2026-01-01T00:00:00Z",
  updatedAt: "2026-01-01T00:00:00Z",
}

afterEach(() => {
  queryClient.clear()
  server.resetHandlers()
})

function asProfessional(role = "PSYCHOLOGIST") {
  server.use(
    http.get(`${api}/users/me`, () =>
      HttpResponse.json({ ...professional, role }),
    ),
    http.get(`${api}/classes`, () =>
      HttpResponse.json({
        content: [schoolClass],
        totalElements: 1,
        totalPages: 1,
        number: 0,
        size: 100,
      }),
    ),
  )
}

function studentPage(content: unknown[] = [student], page = 0, totalPages = 1) {
  return HttpResponse.json({
    content,
    totalElements: content.length,
    totalPages,
    number: page,
    size: 25,
  })
}

describe("student registry workflows", () => {
  it("offers only CES status in the registry for psychopedagogues and support teachers", async () => {
    asProfessional("PSYCHOPEDAGOGUE")
    server.use(http.get(`${api}/students`, () => studentPage()))

    render(<App router={createTestRouter(["/students"])} />)

    const statusFilter = await screen.findByLabelText("Statut educațional")
    expect(within(statusFilter).getAllByRole("option")).toHaveLength(1)
    expect(
      within(statusFilter).getByRole("option", {
        name: "Cerințe educaționale speciale",
      }),
    ).toBeInTheDocument()
  })

  it("sends only supported server filters and displays localized status", async () => {
    asProfessional()
    const queries: URLSearchParams[] = []
    server.use(
      http.get(`${api}/students`, ({ request }) => {
        queries.push(new URL(request.url).searchParams)
        return studentPage()
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/students"])} />)
    expect(
      (await screen.findAllByText("Cerințe educaționale speciale")).length,
    ).toBeGreaterThan(0)
    await actor.type(
      screen.getByLabelText("Caută după nume sau cod de înregistrare"),
      "Fictiv",
    )
    await actor.selectOptions(
      screen.getByLabelText("Statut educațional"),
      "CES",
    )
    await actor.selectOptions(screen.getByLabelText("Clasă"), schoolClass.id)
    await actor.click(screen.getByLabelText("Include evidențele arhivate"))
    await waitFor(() => {
      expect(queries.some((params) => params.get("query") === "Fictiv")).toBe(
        true,
      )
      expect(queries.some((params) => params.get("status") === "CES")).toBe(
        true,
      )
      expect(
        queries.some((params) => params.get("classId") === schoolClass.id),
      ).toBe(true)
      expect(
        queries.some((params) => params.get("includeArchived") === "true"),
      ).toBe(true)
    })
    for (const params of queries) {
      expect(params.has("sort")).toBe(false)
      expect(params.get("size")).toBe("25")
    }
  })

  it("uses server pagination rather than deriving pages from loaded rows", async () => {
    asProfessional()
    const requestedPages: string[] = []
    const second = {
      ...student,
      id: "00000000-0000-4000-8000-000000000032",
      registrationCode: "FICTIONAL-026",
    }
    server.use(
      http.get(`${api}/students`, ({ request }) => {
        const params = new URL(request.url).searchParams
        const page = params.get("page") ?? "0"
        requestedPages.push(page)
        return HttpResponse.json({
          content: page === "0" ? [student] : [second],
          totalElements: 26,
          totalPages: 2,
          number: Number(page),
          size: 25,
        })
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/students"])} />)
    expect(await screen.findByText("FICTIONAL-001")).toBeVisible()
    const nextPage = screen.getByRole("button", { name: "Pagina următoare" })
    expect(nextPage).toBeEnabled()
    await actor.click(nextPage)
    expect(await screen.findByText("Pagina 2 din 2")).toBeVisible()
    await waitFor(() => expect(requestedPages).toContain("1"), {
      timeout: 10_000,
    })
    await waitFor(
      () => expect(screen.getByText("FICTIONAL-026")).toBeVisible(),
      { timeout: 10_000 },
    )
  }, 15_000)

  it("reconciles the current page when archiving removes the last page", async () => {
    asProfessional()
    const requestedPages: string[] = []
    let archived = false
    server.use(
      http.get(`${api}/students`, ({ request }) => {
        const params = new URL(request.url).searchParams
        const page = Number(params.get("page") ?? "0")
        requestedPages.push(String(page))
        if (page === 0) {
          return HttpResponse.json({
            content: [student],
            totalElements: archived ? 25 : 26,
            totalPages: archived ? 1 : 2,
            number: 0,
            size: 25,
          })
        }
        const lastPageStudent = {
          ...student,
          id: "00000000-0000-4000-8000-000000000032",
        }
        return HttpResponse.json({
          content: page === 1 ? [lastPageStudent] : [],
          totalElements: 25,
          totalPages: 1,
          number: page,
          size: 25,
        })
      }),
      http.post(`${api}/students/${student.id}/archive`, () => {
        archived = true
        return HttpResponse.json({
          ...student,
          archivedAt: "2026-02-01T10:00:00Z",
        })
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/students"])} />)
    await actor.click(
      await screen.findByRole("button", { name: "Pagina următoare" }),
    )
    expect(await screen.findByText("FICTIONAL-001")).toBeVisible()
    await actor.click(await screen.findByRole("button", { name: "Arhivează" }))
    await actor.click(screen.getByRole("button", { name: "Confirmă" }))
    await waitFor(() => expect(requestedPages.slice(-2)).toEqual(["1", "0"]))
    expect(await screen.findByText("Pagina 1 din 1")).toBeVisible()
  })

  it("limits search to the backend's 100-character query contract", async () => {
    asProfessional()
    const queries: string[] = []
    server.use(
      http.get(`${api}/students`, ({ request }) => {
        const query = new URL(request.url).searchParams.get("query")
        if (query) queries.push(query)
        return studentPage([])
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/students"])} />)
    const search = await screen.findByRole("textbox", {
      name: "Caută după nume sau cod de înregistrare",
    })
    await actor.type(search, "x".repeat(120))
    expect(search).toHaveValue("x".repeat(100))
    await waitFor(() => expect(queries.at(-1)).toHaveLength(100))
    expect(queries.every((query) => query.length <= 100)).toBe(true)
  })

  it("keeps the registry loading state visible while the student request is pending", async () => {
    asProfessional()
    let release: (() => void) | undefined
    server.use(
      http.get(`${api}/students`, async () => {
        await new Promise<void>((resolve) => {
          release = resolve
        })
        return studentPage()
      }),
    )
    render(<App router={createTestRouter(["/students"])} />)
    expect(await screen.findByRole("status")).toBeVisible()
    await waitFor(() => expect(release).toBeDefined())
    expect(
      screen.getByRole("textbox", {
        name: "Caută după nume sau cod de înregistrare",
      }),
    ).toBeVisible()
    release?.()
    expect(await screen.findByText("FICTIONAL-001")).toBeVisible()
  })

  it("shows the distinct no-assigned-students empty state", async () => {
    asProfessional("SUPPORT_TEACHER")
    server.use(
      http.get(`${api}/students`, () =>
        HttpResponse.json({
          content: [],
          totalElements: 0,
          totalPages: 0,
          number: 0,
          size: 25,
        }),
      ),
    )
    render(<App router={createTestRouter(["/students"])} />)
    expect(
      await screen.findByText("Nu există elevi atribuiți acestui cont."),
    ).toBeVisible()
  })

  it("creates a student using only the backend request fields", async () => {
    asProfessional()
    let created = false
    server.use(
      http.get(`${api}/students`, () =>
        studentPage(
          created ? [{ ...student, registrationCode: "NEW-001" }] : [],
        ),
      ),
      http.post(`${api}/students`, async ({ request }) => {
        const body = await request.json()
        expect(body).toEqual({
          registrationCode: "NEW-001",
          firstName: "Elev",
          lastName: "Nou",
          dateOfBirth: "2015-04-12",
          status: "NORMAL",
          schoolClassId: schoolClass.id,
        })
        created = true
        return HttpResponse.json(
          {
            ...student,
            registrationCode: "NEW-001",
            lastName: "Nou",
            status: "NORMAL",
          },
          { status: 201 },
        )
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/students"])} />)
    await actor.click(
      await screen.findByRole("button", { name: "Adaugă elev" }),
    )
    const dialog = within(await screen.findByRole("dialog"))
    await actor.type(dialog.getByLabelText("Cod de înregistrare"), "NEW-001")
    await actor.type(dialog.getByLabelText("Prenume"), "Elev")
    await actor.type(dialog.getByLabelText("Nume de familie"), "Nou")
    await actor.type(dialog.getByLabelText("Data nașterii"), "2015-04-12")
    await actor.selectOptions(
      dialog.getByLabelText("Statut educațional"),
      "NORMAL",
    )
    await actor.selectOptions(dialog.getByLabelText("Clasă"), schoolClass.id)
    await actor.click(screen.getByRole("button", { name: "Confirmă" }))
    expect(await screen.findByText("NEW-001")).toBeVisible()
  })

  it("rejects a future date of birth before sending a create request", async () => {
    asProfessional()
    let createRequests = 0
    server.use(
      http.get(`${api}/students`, () => studentPage([])),
      http.post(`${api}/students`, () => {
        createRequests += 1
        return HttpResponse.json(student, { status: 201 })
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/students"])} />)
    await actor.click(
      await screen.findByRole("button", { name: "Adaugă elev" }),
    )
    const dialog = within(await screen.findByRole("dialog"))
    await actor.type(dialog.getByLabelText("Cod de înregistrare"), "FUTURE-001")
    await actor.type(dialog.getByLabelText("Prenume"), "Elev")
    await actor.type(dialog.getByLabelText("Nume de familie"), "Fictiv")
    await actor.type(dialog.getByLabelText("Data nașterii"), "2099-01-01")
    await actor.click(screen.getByRole("button", { name: "Confirmă" }))
    expect(await dialog.findByRole("alert")).toBeVisible()
    expect(createRequests).toBe(0)
    expect(dialog.getByLabelText("Data nașterii")).toHaveValue("2099-01-01")
  })

  it("updates using PUT replacement fields without registration-code or version fields", async () => {
    asProfessional()
    let firstName = student.firstName
    const requestBodies: unknown[] = []
    server.use(
      http.get(`${api}/students`, () =>
        studentPage([{ ...student, firstName }]),
      ),
      http.put(`${api}/students/${student.id}`, async ({ request }) => {
        const body = (await request.json()) as Record<string, unknown>
        requestBodies.push(body)
        firstName = String(body.firstName)
        return HttpResponse.json({ ...student, firstName })
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/students"])} />)
    await actor.click(await screen.findByRole("button", { name: "Editează" }))
    const dialog = within(await screen.findByRole("dialog"))
    const firstNameField = dialog.getByLabelText("Prenume")
    await actor.clear(firstNameField)
    await actor.type(firstNameField, "Nume actualizat")
    await actor.click(dialog.getByRole("button", { name: "Confirmă" }))
    await waitFor(() => expect(firstName).toBe("Nume actualizat"))
    expect(await screen.findByText("Fictiv Nume actualizat")).toBeVisible()
    expect(requestBodies[0]).toEqual({
      firstName: "Nume actualizat",
      lastName: student.lastName,
      dateOfBirth: student.dateOfBirth,
      status: "CES",
      schoolClassId: schoolClass.id,
    })
    expect(requestBodies[0]).not.toHaveProperty("registrationCode")
    expect(requestBodies[0]).not.toHaveProperty("version")
  })

  it("maps duplicate registration conflict and preserves submitted values", async () => {
    asProfessional()
    server.use(
      http.get(`${api}/students`, () => studentPage([])),
      http.post(`${api}/students`, () =>
        HttpResponse.json(
          { status: 409, code: "REGISTRATION_CODE_EXISTS" },
          {
            status: 409,
            headers: { "Content-Type": "application/problem+json" },
          },
        ),
      ),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/students"])} />)
    await actor.click(
      await screen.findByRole("button", { name: "Adaugă elev" }),
    )
    const dialog = within(await screen.findByRole("dialog"))
    await actor.type(
      dialog.getByLabelText("Cod de înregistrare"),
      "DUPLICATE-1",
    )
    await actor.type(dialog.getByLabelText("Prenume"), "Elev")
    await actor.type(dialog.getByLabelText("Nume de familie"), "Nou")
    await actor.type(dialog.getByLabelText("Data nașterii"), "2015-04-12")
    await actor.click(screen.getByRole("button", { name: "Confirmă" }))
    expect(
      await screen.findByText("Acest cod de înregistrare este deja folosit."),
    ).toBeVisible()
    expect(dialog.getByLabelText("Cod de înregistrare")).toHaveValue(
      "DUPLICATE-1",
    )
  })

  it("loads a student detail projection without requesting narrative or future sections", async () => {
    asProfessional()
    const endpoints: string[] = []
    server.use(
      http.get(`${api}/students`, () => studentPage()),
      http.get(`${api}/students/:id`, () => {
        endpoints.push("detail")
        return HttpResponse.json(student)
      }),
      http.get(`${api}/students/:id/assessments`, () => {
        endpoints.push("assessments")
        return HttpResponse.json({ content: [] })
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/students"])} />)
    await actor.click(await screen.findByRole("button", { name: "Detalii" }))
    expect(
      await screen.findByText("Informații generale despre elev"),
    ).toBeVisible()
    expect(
      screen.getByText(
        "Sunt afișate doar câmpurile din răspunsul de bază al elevului. Informațiile clinice nu sunt incluse.",
      ),
    ).toBeVisible()
    expect(endpoints).toEqual(["detail"])
    expect(screen.queryByText(/diagnos|clinical narrative/i)).toBeNull()
  })

  it("hides cached detail when the backend later masks the unassigned student with 404", async () => {
    asProfessional()
    let allowed = true
    server.use(
      http.get(`${api}/students`, () => studentPage()),
      http.get(`${api}/students/:id`, () =>
        allowed
          ? HttpResponse.json(student)
          : HttpResponse.json(
              { status: 404, code: "STUDENT_NOT_FOUND" },
              {
                status: 404,
                headers: { "Content-Type": "application/problem+json" },
              },
            ),
      ),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/students"])} />)
    await actor.click(await screen.findByRole("button", { name: "Detalii" }))
    expect(
      await screen.findByText("Informații generale despre elev"),
    ).toBeVisible()
    await actor.keyboard("{Escape}")
    allowed = false
    await actor.click(screen.getByRole("button", { name: "Detalii" }))
    const dialog = within(await screen.findByRole("dialog"))
    expect(
      await dialog.findByText("Evidența nu este disponibilă"),
    ).toBeVisible()
    expect(dialog.queryByRole("button", { name: "Editează" })).toBeNull()
  })

  it("archives a student through a confirmation and waits for server refresh", async () => {
    asProfessional()
    let archived = false
    server.use(
      http.get(`${api}/students`, () =>
        studentPage(
          archived
            ? [{ ...student, archivedAt: "2026-02-01T10:00:00Z" }]
            : [student],
        ),
      ),
      http.post(`${api}/students/${student.id}/archive`, () => {
        archived = true
        return HttpResponse.json({
          ...student,
          archivedAt: "2026-02-01T10:00:00Z",
        })
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/students"])} />)
    await actor.click(await screen.findByRole("button", { name: "Arhivează" }))
    expect(await screen.findByRole("alertdialog")).toBeVisible()
    await actor.click(screen.getByRole("button", { name: "Confirmă" }))
    expect(await screen.findByText("Arhivată")).toBeVisible()
    expect(archived).toBe(true)
  })

  it("denies admin access before issuing student or class requests", async () => {
    const calls: string[] = []
    server.use(
      http.get(`${api}/users/me`, () =>
        HttpResponse.json({ ...professional, role: "ADMIN" }),
      ),
      http.get(`${api}/students`, () => {
        calls.push("students")
        return studentPage()
      }),
      http.get(`${api}/classes`, () => {
        calls.push("classes")
        return HttpResponse.json({ content: [] })
      }),
    )
    render(<App router={createTestRouter(["/students"])} />)
    expect(
      await screen.findByRole("heading", { name: "Acces interzis" }),
    ).toBeVisible()
    expect(calls).toEqual([])
  })

  it("keeps NO_ROLE users on the waiting page without student requests", async () => {
    const calls: string[] = []
    server.use(
      http.get(`${api}/users/me`, () =>
        HttpResponse.json({ ...professional, role: "NO_ROLE" }),
      ),
      http.get(`${api}/students`, () => {
        calls.push("students")
        return studentPage()
      }),
      http.get(`${api}/classes`, () => {
        calls.push("classes")
        return HttpResponse.json({ content: [] })
      }),
    )
    render(<App router={createTestRouter(["/students"])} />)
    expect(
      await screen.findByRole("heading", {
        name: "Contul așteaptă un rol profesional",
      }),
    ).toBeVisible()
    expect(calls).toEqual([])
  })
})
