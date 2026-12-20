import { render, screen, waitFor, within } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { http, HttpResponse } from "msw"
import { afterEach, describe, expect, it } from "vitest"

import { App } from "@/app/App"
import { queryClient } from "@/app/queryClient"
import { createTestRouter } from "@/app/router"
import { stageDossierStudent } from "@/features/dossier/dossierNavigation"
import { server } from "@/test/server"

const api = "http://localhost:3000/api/v1"
const studentId = "00000000-0000-4000-8000-000000000031"
const assessmentId = "00000000-0000-4000-8000-000000000051"
const documentId = "00000000-0000-4000-8000-000000000054"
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
const student = {
  id: studentId,
  registrationCode: "FICTIONAL-001",
  firstName: "Elev",
  lastName: "Fictiv",
  dateOfBirth: "2014-03-10",
  status: "CES",
  schoolClassName: "Clasa 4A",
  academicYear: "2026-2027",
  archivedAt: null,
}
const assessment = {
  id: assessmentId,
  studentId,
  assessmentType: "INITIAL",
  assessmentDate: "2026-01-05",
  results: "CONFIDENTIAL_DOSSIER_NARRATIVE",
  professionalObservations: "PRIVATE_OBSERVATION",
  recommendations: "PRIVATE_RECOMMENDATION",
}
const dossier = {
  student,
  assessments: {
    items: [assessment],
    page: 0,
    size: 10,
    totalItems: 11,
    hasMore: true,
  },
  sessions: {
    items: [
      {
        id: "00000000-0000-4000-8000-000000000052",
        sessionType: "INDIVIDUAL",
        activityType: "PSYCHOLOGICAL_COUNSELING",
        sessionDate: "2026-01-06",
        topic: "Fictional topic",
        professionalObservations: "PRIVATE_SESSION_OBSERVATION",
      },
    ],
    page: 0,
    size: 10,
    totalItems: 1,
    hasMore: false,
  },
  educationPlans: {
    items: [
      {
        id: "00000000-0000-4000-8000-000000000053",
        planType: "INDIVIDUAL_EDUCATIONAL",
        title: "Plan fictiv",
        academicYear: "2026-2027",
        status: "DRAFT",
      },
    ],
    page: 0,
    size: 10,
    totalItems: 1,
    hasMore: false,
  },
  documents: {
    items: [
      {
        id: "00000000-0000-4000-8000-000000000054",
        originalFilename: "document-fictiv.pdf",
        category: "STUDENT_RECORD",
        status: "QUARANTINED",
        scanStatus: "NOT_SCANNED",
      },
    ],
    page: 0,
    size: 10,
    totalItems: 1,
    hasMore: false,
  },
  activity: [
    {
      date: "2026-01-05",
      resourceType: "ASSESSMENT",
      resourceId: assessmentId,
    },
  ],
}

afterEach(() => {
  queryClient.clear()
  server.resetHandlers()
  stageDossierStudent(undefined)
})

function asProfessional() {
  server.use(http.get(`${api}/users/me`, () => HttpResponse.json(professional)))
}

describe("student dossier workflows", () => {
  it("uses the bounded aggregate page, hides identifiers and narratives in summaries, then loads explicit details", async () => {
    asProfessional()
    const requestedPages: string[] = []
    const router = createTestRouter(["/dossier"])
    stageDossierStudent(studentId)
    server.use(
      http.get(`${api}/students/${studentId}/dossier`, ({ request }) => {
        const page = new URL(request.url).searchParams.get("page") ?? "0"
        requestedPages.push(page)
        return HttpResponse.json(
          page === "0"
            ? dossier
            : {
                student,
                assessments: {
                  items: [],
                  page: 1,
                  size: 10,
                  totalItems: 11,
                  hasMore: false,
                },
                sessions: {
                  items: [],
                  page: 1,
                  size: 10,
                  totalItems: 1,
                  hasMore: false,
                },
                educationPlans: {
                  items: [],
                  page: 1,
                  size: 10,
                  totalItems: 1,
                  hasMore: false,
                },
                documents: {
                  items: [],
                  page: 1,
                  size: 10,
                  totalItems: 1,
                  hasMore: false,
                },
                activity: [],
              },
        )
      }),
      http.get(`${api}/assessments/${assessmentId}`, () =>
        HttpResponse.json(assessment),
      ),
    )
    const user = userEvent.setup()
    render(<App router={router} />)
    await waitFor(() => expect(router.state.initialized).toBe(true))

    expect(await screen.findByText("FICTIONAL-001")).toBeVisible()
    expect(screen.getByText("Plan fictiv")).toBeVisible()
    expect(screen.getByText("document-fictiv.pdf")).toBeVisible()
    expect(
      screen.queryByText("CONFIDENTIAL_DOSSIER_NARRATIVE"),
    ).not.toBeInTheDocument()
    expect(screen.queryByText("PRIVATE_OBSERVATION")).not.toBeInTheDocument()
    expect(screen.queryByText(assessmentId)).not.toBeInTheDocument()
    await waitFor(() => {
      expect(router.state.location.state).toBeNull()
      expect(requestedPages).toContain("0")
    })
    expect(new URLSearchParams(router.state.location.search).toString()).toBe(
      "",
    )

    const detailButtons = screen.getAllByRole("button", {
      name: "Deschide detaliile",
    })
    expect(detailButtons.length).toBeGreaterThan(0)
    await user.click(detailButtons[0]!)
    expect(
      await screen.findByText("CONFIDENTIAL_DOSSIER_NARRATIVE"),
    ).toBeVisible()
    expect(screen.getByText("PRIVATE_OBSERVATION")).toBeVisible()

    await user.keyboard("{Escape}")
    await user.click(
      screen.getByRole("button", { name: "Pagina următoare pentru secțiuni" }),
    )
    await waitFor(() => expect(requestedPages).toContain("1"))
    expect(
      await screen.findByText(/Pagina 2 · până la 10 înregistrări/),
    ).toBeVisible()
  })

  it("does not request dossier data for an administrator", async () => {
    const admin = { ...professional, role: "ADMIN" }
    let dossierRequests = 0
    server.use(
      http.get(`${api}/users/me`, () => HttpResponse.json(admin)),
      http.get(`${api}/students/${studentId}/dossier`, () => {
        dossierRequests += 1
        return HttpResponse.json(dossier)
      }),
    )
    const router = createTestRouter(["/dossier"])
    render(<App router={router} />)
    await waitFor(() => expect(router.state.initialized).toBe(true))
    expect(await screen.findByText("Acces interzis")).toBeVisible()
    expect(dossierRequests).toBe(0)
  })

  it("shows a safe retry state for aggregate failures without displaying server details", async () => {
    asProfessional()
    stageDossierStudent(studentId)
    let requests = 0
    let allowSuccess = false
    server.use(
      http.get(`${api}/students/${studentId}/dossier`, () => {
        requests += 1
        return !allowSuccess
          ? HttpResponse.json(
              {
                title: "Unavailable",
                status: 503,
                detail: "CONFIDENTIAL_BACKEND_DIAGNOSTIC",
              },
              { status: 503 },
            )
          : HttpResponse.json(dossier)
      }),
    )
    const user = userEvent.setup()
    render(<App router={createTestRouter(["/dossier"])} />)
    await waitFor(() => expect(requests).toBeGreaterThanOrEqual(2), {
      timeout: 5_000,
    })

    expect(
      await screen.findByText(
        "Dosarul nu a putut fi încărcat.",
        {},
        { timeout: 4_000 },
      ),
    ).toBeVisible()
    expect(
      screen.queryByText("CONFIDENTIAL_BACKEND_DIAGNOSTIC"),
    ).not.toBeInTheDocument()
    allowSuccess = true
    await user.click(screen.getByRole("button", { name: "Încearcă din nou" }))
    expect(await screen.findByText("FICTIONAL-001")).toBeVisible()
    expect(requests).toBeGreaterThan(2)
  })

  it("clears dossier and metadata caches when document-detail access is revoked", async () => {
    asProfessional()
    stageDossierStudent(studentId)
    server.use(
      http.get(`${api}/students/${studentId}/dossier`, () =>
        HttpResponse.json(dossier),
      ),
      http.get(`${api}/documents/${documentId}/metadata`, () =>
        HttpResponse.json(
          { title: "Forbidden", status: 403, code: "FORBIDDEN" },
          {
            status: 403,
            headers: { "Content-Type": "application/problem+json" },
          },
        ),
      ),
    )
    const user = userEvent.setup()
    const router = createTestRouter(["/dossier"])
    render(<App router={router} />)
    const filename = await screen.findByText("document-fictiv.pdf")
    await user.click(
      within(filename.closest("li")!).getByRole("button", {
        name: "Deschide detaliile",
      }),
    )

    expect(await screen.findByText("Acces interzis")).toBeVisible()
    expect(
      queryClient.getQueryCache().findAll({ queryKey: ["student-dossier"] }),
    ).toHaveLength(0)
    expect(
      queryClient.getQueryCache().findAll({ queryKey: ["documents"] }),
    ).toHaveLength(0)
    expect(router.state.location.pathname).toBe("/forbidden")
  })

  it("opens the selected dossier from student details without adding the ID to router history", async () => {
    asProfessional()
    let dossierRequests = 0
    server.use(
      http.get(`${api}/students`, () =>
        HttpResponse.json({
          content: [student],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 25,
        }),
      ),
      http.get(`${api}/classes`, () =>
        HttpResponse.json({
          content: [],
          totalElements: 0,
          totalPages: 0,
          number: 0,
          size: 100,
        }),
      ),
      http.get(`${api}/students/${studentId}`, () =>
        HttpResponse.json(student),
      ),
      http.get(`${api}/students/${studentId}/dossier`, () => {
        dossierRequests += 1
        return HttpResponse.json(dossier)
      }),
    )
    const router = createTestRouter(["/students"])
    const user = userEvent.setup()
    render(<App router={router} />)
    await user.click(await screen.findByRole("button", { name: "Detalii" }))
    await user.click(
      await screen.findByRole("button", { name: "Deschide dosarul" }),
    )

    expect(await screen.findByText("FICTIONAL-001")).toBeVisible()
    expect(router.state.location.pathname).toBe("/dossier")
    expect(router.state.location.search).toBe("")
    expect(router.state.location.hash).toBe("")
    expect(router.state.location.state).toBeNull()
    expect(dossierRequests).toBe(1)
  })

  it("clears protected dossier state and exits when assignment authorization is revoked", async () => {
    asProfessional()
    server.use(
      http.get(`${api}/students/${studentId}/dossier`, () =>
        HttpResponse.json(
          { title: "Forbidden", status: 403, code: "FORBIDDEN" },
          {
            status: 403,
            headers: { "Content-Type": "application/problem+json" },
          },
        ),
      ),
    )
    const router = createTestRouter(["/dossier"])
    stageDossierStudent(studentId)
    render(<App router={router} />)
    await waitFor(() => expect(router.state.initialized).toBe(true))
    expect(await screen.findByText("Acces interzis")).toBeVisible()
    expect(
      queryClient.getQueryCache().findAll({ queryKey: ["student-dossier"] }),
    ).toHaveLength(0)
  })
})
