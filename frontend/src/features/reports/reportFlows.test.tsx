import { render, screen, waitFor, within } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { http, HttpResponse } from "msw"
import { afterEach, describe, expect, it, vi } from "vitest"

import { App } from "@/app/App"
import { queryClient } from "@/app/queryClient"
import { createTestRouter } from "@/app/router"
import {
  type ReportMetadata,
  reportPeriods,
  reportTypeForRole,
  reportTypes,
} from "@/features/reports/reportApi"
import { server } from "@/test/server"

const api = "http://localhost:3000/api/v1"
const actorId = "00000000-0000-4000-8000-000000000011"
const studentId = "00000000-0000-4000-8000-000000000031"
const reportId = "00000000-0000-4000-8000-000000000071"

const assignedStudent = {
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
const anotherStudent = {
  ...assignedStudent,
  id: "00000000-0000-4000-8000-000000000032",
  firstName: "Altul",
  registrationCode: "FICTIONAL-002",
}

const report: ReportMetadata = {
  id: reportId,
  type: "PSYCHOLOGICAL",
  period: "MONTHLY",
  startDate: "2026-02-01",
  endDate: "2026-02-28",
  academicYear: "2025-2026",
  studentId,
  generatedByUserId: actorId,
  generatedAt: "2026-03-01T10:15:00Z",
  status: "READY",
}

afterEach(() => {
  queryClient.clear()
  server.resetHandlers()
  vi.restoreAllMocks()
})

function asRole(role = "PSYCHOLOGIST") {
  server.use(
    http.get(`${api}/users/me`, () =>
      HttpResponse.json({
        id: actorId,
        email: "fictional.professional@example.invalid",
        displayName: "Fictional Professional",
        role,
        status: "ACTIVE",
        emailVerifiedAt: "2026-01-01T00:00:00Z",
        mfaEnabled: true,
        createdAt: "2026-01-01T00:00:00Z",
      }),
    ),
    http.get(`${api}/reports/students`, () =>
      HttpResponse.json({
        content: [assignedStudent, anotherStudent],
        totalElements: 2,
        totalPages: 1,
        number: 0,
        size: 10,
      }),
    ),
  )
}

async function selectStudent(user: ReturnType<typeof userEvent.setup>) {
  await user.type(
    await screen.findByRole("textbox", {
      name: "Caută elevi după nume sau cod",
    }),
    "FICTIONAL",
  )
  await user.click(
    await screen.findByRole("button", { name: /Fictiv.*FICTIONAL-001/ }),
  )
}

function emptyReportPage(page = 0) {
  return {
    content: [],
    totalElements: 0,
    totalPages: 0,
    number: page,
    size: 25,
  }
}

describe("report workflows", () => {
  it("maps professional roles to only their supported report type", () => {
    expect(reportTypes).toEqual([
      "PSYCHOLOGICAL",
      "PSYCHOPEDAGOGICAL",
      "SUPPORT_TEACHER",
      "INSTITUTIONAL",
    ])
    expect(reportPeriods).toEqual(["WEEKLY", "MONTHLY", "SEMESTER", "ANNUAL"])
    expect(reportTypeForRole("PSYCHOLOGIST")).toBe("PSYCHOLOGICAL")
    expect(reportTypeForRole("PSYCHOPEDAGOGUE")).toBe("PSYCHOPEDAGOGICAL")
    expect(reportTypeForRole("SUPPORT_TEACHER")).toBe("SUPPORT_TEACHER")
    expect(reportTypeForRole("ADMIN")).toBeUndefined()
    expect(reportTypeForRole("NO_ROLE")).toBeUndefined()
  })

  it("submits the exact synchronous report request and displays server period metadata", async () => {
    asRole("PSYCHOPEDAGOGUE")
    let requestBody: unknown
    const listParams: URLSearchParams[] = []
    server.use(
      http.get(`${api}/reports`, ({ request }) => {
        listParams.push(new URL(request.url).searchParams)
        return HttpResponse.json(emptyReportPage())
      }),
      http.post(`${api}/reports`, async ({ request }) => {
        requestBody = await request.json()
        return HttpResponse.json(
          {
            ...report,
            type: "PSYCHOPEDAGOGICAL",
            period: "SEMESTER",
            startDate: "2025-09-01",
            endDate: "2026-02-28",
            academicYear: "2025-2026",
          },
          { status: 201 },
        )
      }),
    )
    const user = userEvent.setup()
    render(<App router={createTestRouter(["/reports"])} />)
    await selectStudent(user)
    expect(
      within(screen.getByLabelText(/^Perioada/))
        .getAllByRole("option")
        .map((option) => (option as HTMLOptionElement).value),
    ).toEqual(["WEEKLY", "MONTHLY", "SEMESTER", "ANNUAL"])
    await user.type(
      await screen.findByLabelText(/Data de referință/),
      "2026-02-12",
    )
    await user.selectOptions(screen.getByLabelText(/^Perioada/), "SEMESTER")
    await user.click(screen.getByRole("button", { name: "Generează PDF" }))

    expect(await screen.findByText(/anul de studii 2025-2026/)).toBeVisible()
    await waitFor(() => expect(requestBody).toBeDefined())
    expect(requestBody).toEqual({
      type: "PSYCHOPEDAGOGICAL",
      period: "SEMESTER",
      referenceDate: "2026-02-12",
      studentIds: [studentId],
    })
    await waitFor(() => expect(listParams.length).toBeGreaterThan(0))
    expect(listParams.every((params) => !params.has("studentId"))).toBe(true)
    expect(listParams.every((params) => params.get("size") === "25")).toBe(true)
    expect(listParams.every((params) => !params.has("academicYear"))).toBe(true)
    expect(listParams.every((params) => !params.has("startDate"))).toBe(true)
    expect(listParams.every((params) => !params.has("sort"))).toBe(true)
  })

  it("uses all active students when no student is selected", async () => {
    asRole()
    let requestBody: unknown
    server.use(
      http.get(`${api}/reports`, () => HttpResponse.json(emptyReportPage())),
      http.post(`${api}/reports`, async ({ request }) => {
        requestBody = await request.json()
        return HttpResponse.json(
          { ...report, studentId: null },
          { status: 201 },
        )
      }),
    )
    const user = userEvent.setup()
    render(<App router={createTestRouter(["/reports"])} />)
    await user.type(
      await screen.findByLabelText(/Data de referință/),
      "2026-02-12",
    )
    await user.click(screen.getByRole("button", { name: "Generează PDF" }))

    await waitFor(() => expect(requestBody).toBeDefined())
    expect(requestBody).toEqual({
      type: "PSYCHOLOGICAL",
      period: "MONTHLY",
      referenceDate: "2026-02-12",
      studentIds: [],
    })
  })

  it("limits the aggregate to all selected students", async () => {
    asRole()
    let requestBody: unknown
    server.use(
      http.get(`${api}/reports`, () => HttpResponse.json(emptyReportPage())),
      http.post(`${api}/reports`, async ({ request }) => {
        requestBody = await request.json()
        return HttpResponse.json(
          { ...report, studentId: null },
          { status: 201 },
        )
      }),
    )
    const user = userEvent.setup()
    render(<App router={createTestRouter(["/reports"])} />)
    const picker = await screen.findByRole("textbox", {
      name: "Caută elevi după nume sau cod",
    })
    await user.type(picker, "FICTIONAL")
    await user.click(
      await screen.findByRole("button", { name: /Fictiv.*FICTIONAL-001/ }),
    )
    await user.click(
      await screen.findByRole("button", { name: /Fictiv.*FICTIONAL-002/ }),
    )
    await user.type(screen.getByLabelText(/Data de referință/), "2026-02-12")
    await user.click(screen.getByRole("button", { name: "Generează PDF" }))

    await waitFor(() => expect(requestBody).toBeDefined())
    expect(requestBody).toEqual({
      type: "PSYCHOLOGICAL",
      period: "MONTHLY",
      referenceDate: "2026-02-12",
      studentIds: [studentId, anotherStudent.id],
    })
  })

  it("requires a reference date and never requests the institutional report type", async () => {
    asRole()
    let createCount = 0
    server.use(
      http.get(`${api}/reports`, () => HttpResponse.json(emptyReportPage())),
      http.post(`${api}/reports`, () => {
        createCount += 1
        return HttpResponse.json(report, { status: 201 })
      }),
    )
    const user = userEvent.setup()
    render(<App router={createTestRouter(["/reports"])} />)
    await selectStudent(user)

    const typeControl = screen.getByLabelText(/^Tipul raportului/)
    expect(
      within(typeControl).queryByRole("option", {
        name: "Raport instituțional",
      }),
    ).not.toBeInTheDocument()
    await user.click(screen.getByRole("button", { name: "Generează PDF" }))

    expect(
      await screen.findByText("Introduceți data de referință."),
    ).toBeVisible()
    expect(createCount).toBe(0)
  })

  it("prevents a duplicate submission while synchronous generation is pending", async () => {
    asRole()
    let requestCount = 0
    let releaseRequest: () => void = () => {}
    const waiting = new Promise<void>((resolve) => {
      releaseRequest = resolve
    })
    server.use(
      http.get(`${api}/reports`, () => HttpResponse.json(emptyReportPage())),
      http.post(`${api}/reports`, async () => {
        requestCount += 1
        await waiting
        return HttpResponse.json(report, { status: 201 })
      }),
    )
    const user = userEvent.setup()
    render(<App router={createTestRouter(["/reports"])} />)
    await selectStudent(user)
    await user.type(screen.getByLabelText(/Data de referință/), "2026-02-12")
    await user.click(screen.getByRole("button", { name: "Generează PDF" }))
    const pendingButton = await screen.findByRole("button", {
      name: "Se generează raportul…",
    })
    expect(pendingButton).toBeDisabled()
    await user.click(pendingButton)
    expect(requestCount).toBe(1)

    releaseRequest()
    expect(
      await screen.findByText("Serverul a generat raportul."),
    ).toBeVisible()
    expect(requestCount).toBe(1)
  })

  it("applies only supported server history filters and pagination", async () => {
    asRole()
    const queries: URLSearchParams[] = []
    server.use(
      http.get(`${api}/reports`, ({ request }) => {
        const params = new URL(request.url).searchParams
        queries.push(params)
        return HttpResponse.json({
          content: [{ ...report, period: "ANNUAL" }],
          totalElements: 26,
          totalPages: 2,
          number: Number(params.get("page") ?? 0),
          size: Number(params.get("size") ?? 25),
        })
      }),
    )
    const user = userEvent.setup()
    render(<App router={createTestRouter(["/reports"])} />)
    await selectStudent(user)
    expect(await screen.findByText("2025-2026")).toBeVisible()
    await user.selectOptions(
      screen.getByLabelText("Filtrează după tip"),
      "PSYCHOLOGICAL",
    )
    await user.selectOptions(
      screen.getByLabelText("Filtrează după perioadă"),
      "ANNUAL",
    )
    await waitFor(() =>
      expect(
        queries.some(
          (params) =>
            params.get("type") === "PSYCHOLOGICAL" &&
            params.get("period") === "ANNUAL" &&
            params.get("page") === "0",
        ),
      ).toBe(true),
    )
    await user.click(screen.getByRole("button", { name: "Pagina următoare" }))
    await waitFor(() =>
      expect(
        queries.some(
          (params) =>
            params.get("type") === "PSYCHOLOGICAL" &&
            params.get("period") === "ANNUAL" &&
            params.get("page") === "1",
        ),
      ).toBe(true),
    )
    expect(queries.every((params) => !params.has("fromDate"))).toBe(true)
    expect(queries.every((params) => !params.has("academicYear"))).toBe(true)
  })

  it("downloads the authenticated server PDF filename and releases its object URL", async () => {
    asRole()
    const createObjectUrl = vi
      .spyOn(URL, "createObjectURL")
      .mockReturnValue("blob:temporary-report")
    const revokeObjectUrl = vi
      .spyOn(URL, "revokeObjectURL")
      .mockImplementation(() => undefined)
    let filename = ""
    vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(function (
      this: HTMLAnchorElement,
    ) {
      filename = this.download
    })
    let fileRequests = 0
    server.use(
      http.get(`${api}/reports`, () =>
        HttpResponse.json({
          content: [report],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 25,
        }),
      ),
      http.get(`${api}/reports/${reportId}/file`, ({ request }) => {
        fileRequests += 1
        expect(request.headers.get("accept")).toContain("application/pdf")
        return new HttpResponse(new TextEncoder().encode("%PDF-1.7\n"), {
          headers: {
            "Content-Type": "application/pdf",
            "Content-Disposition": 'attachment; filename="approved-name.pdf"',
          },
        })
      }),
    )
    const user = userEvent.setup()
    render(<App router={createTestRouter(["/reports"])} />)
    await selectStudent(user)
    await user.click(
      await screen.findByRole("button", { name: "Descarcă PDF" }),
    )

    await waitFor(() => expect(fileRequests).toBe(1))
    await waitFor(() =>
      expect(revokeObjectUrl).toHaveBeenCalledWith("blob:temporary-report"),
    )
    expect(createObjectUrl).toHaveBeenCalledOnce()
    expect(filename).toBe("approved-name.pdf")
    expect(
      queryClient
        .getQueryCache()
        .getAll()
        .some((query) => query.state.data instanceof Blob),
    ).toBe(false)
  })

  it("rejects a successful report response with a non-PDF content type", async () => {
    asRole()
    const createObjectUrl = vi.spyOn(URL, "createObjectURL")
    server.use(
      http.get(`${api}/reports`, () =>
        HttpResponse.json({
          content: [report],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 25,
        }),
      ),
      http.get(
        `${api}/reports/${reportId}/file`,
        () =>
          new HttpResponse("not a PDF", {
            headers: { "Content-Type": "text/html" },
          }),
      ),
    )
    const user = userEvent.setup()
    render(<App router={createTestRouter(["/reports"])} />)
    await selectStudent(user)
    await user.click(
      await screen.findByRole("button", { name: "Descarcă PDF" }),
    )

    expect(
      await screen.findByText("PDF-ul nu a putut fi descărcat în siguranță."),
    ).toBeVisible()
    expect(createObjectUrl).not.toHaveBeenCalled()
  })

  it("rejects a PDF media type whose body lacks a PDF signature", async () => {
    asRole()
    const createObjectUrl = vi.spyOn(URL, "createObjectURL")
    server.use(
      http.get(`${api}/reports`, () =>
        HttpResponse.json({
          content: [report],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 25,
        }),
      ),
      http.get(
        `${api}/reports/${reportId}/file`,
        () =>
          new HttpResponse("not a PDF", {
            headers: { "Content-Type": "application/pdf" },
          }),
      ),
    )
    const user = userEvent.setup()
    render(<App router={createTestRouter(["/reports"])} />)
    await selectStudent(user)
    await user.click(
      await screen.findByRole("button", { name: "Descarcă PDF" }),
    )

    expect(
      await screen.findByText("PDF-ul nu a putut fi descărcat în siguranță."),
    ).toBeVisible()
    expect(createObjectUrl).not.toHaveBeenCalled()
  })

  it("clears report cache and enters forbidden when permission is revoked during download", async () => {
    asRole()
    const createObjectUrl = vi.spyOn(URL, "createObjectURL")
    server.use(
      http.get(`${api}/reports`, () =>
        HttpResponse.json({
          content: [report],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 25,
        }),
      ),
      http.get(`${api}/reports/${reportId}/file`, () =>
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
    const router = createTestRouter(["/reports"])
    render(<App router={router} />)
    await selectStudent(user)
    await user.click(
      await screen.findByRole("button", { name: "Descarcă PDF" }),
    )

    expect(await screen.findByText("Acces interzis")).toBeVisible()
    expect(createObjectUrl).not.toHaveBeenCalled()
    expect(router.state.location.pathname).toBe("/forbidden")
    expect(
      queryClient.getQueryCache().findAll({ queryKey: ["reports"] }),
    ).toHaveLength(0)
  })

  it("archives only a READY report generated by the current user after server confirmation", async () => {
    asRole()
    let archiveCount = 0
    let archived = false
    server.use(
      http.get(`${api}/reports`, () =>
        HttpResponse.json(
          archived
            ? emptyReportPage()
            : {
                content: [report],
                totalElements: 1,
                totalPages: 1,
                number: 0,
                size: 25,
              },
        ),
      ),
      http.post(`${api}/reports/${reportId}/archive`, () => {
        archiveCount += 1
        archived = true
        return new HttpResponse(null, { status: 204 })
      }),
    )
    const user = userEvent.setup()
    render(<App router={createTestRouter(["/reports"])} />)
    await selectStudent(user)
    expect(
      await screen.findByRole("button", { name: "Arhivează" }),
    ).toBeVisible()
    await user.click(screen.getByRole("button", { name: "Arhivează" }))
    await user.click(await screen.findByRole("button", { name: "Confirmă" }))

    expect(
      await screen.findByText("Raportul a fost arhivat de server."),
    ).toBeVisible()
    await waitFor(() => expect(archiveCount).toBe(1))
    expect(
      await screen.findByText("Nu există rapoarte disponibile"),
    ).toBeVisible()
  })

  it("does not expose archive for a report generated by another account", async () => {
    asRole()
    server.use(
      http.get(`${api}/reports`, () =>
        HttpResponse.json({
          content: [{ ...report, generatedByUserId: "other-fictional-user" }],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 25,
        }),
      ),
    )
    const user = userEvent.setup()
    render(<App router={createTestRouter(["/reports"])} />)
    await selectStudent(user)
    expect(
      await screen.findByRole("button", { name: "Descarcă PDF" }),
    ).toBeVisible()
    expect(
      screen.queryByRole("button", { name: "Arhivează" }),
    ).not.toBeInTheDocument()
  })

  it("does not query or show report data for an administrator", async () => {
    asRole("ADMIN")
    let requests = 0
    server.use(
      http.get(`${api}/reports`, () => {
        requests += 1
        return HttpResponse.json(emptyReportPage())
      }),
    )
    const router = createTestRouter(["/reports"])
    render(<App router={router} />)
    await waitFor(() =>
      expect(router.state.location.pathname).toBe("/forbidden"),
    )
    expect(requests).toBe(0)
  })

  it("requires a history refresh after an uncertain server failure before retrying", async () => {
    asRole()
    let posts = 0
    let historyRequests = 0
    server.use(
      http.get(`${api}/reports`, () => {
        historyRequests += 1
        return HttpResponse.json(emptyReportPage())
      }),
      http.post(`${api}/reports`, () => {
        posts += 1
        return HttpResponse.json(
          {
            title: "Internal error",
            status: 500,
            detail: "PRIVATE_REPORT_RENDERER_STACK",
            code: "REPORT_RENDERING_FAILED",
          },
          {
            status: 500,
            headers: { "Content-Type": "application/problem+json" },
          },
        )
      }),
    )
    const user = userEvent.setup()
    render(<App router={createTestRouter(["/reports"])} />)
    await selectStudent(user)
    await user.type(screen.getByLabelText(/Data de referință/), "2026-02-12")
    await user.click(screen.getByRole("button", { name: "Generează PDF" }))

    expect(
      await screen.findByText(
        /Serverul nu a confirmat dacă generarea s-a încheiat/,
      ),
    ).toBeVisible()
    expect(
      screen.queryByText("PRIVATE_REPORT_RENDERER_STACK"),
    ).not.toBeInTheDocument()
    expect(posts).toBe(1)
    expect(screen.getByRole("button", { name: "Generează PDF" })).toBeDisabled()

    await user.click(
      screen.getByRole("button", { name: "Reîmprospătează istoricul" }),
    )
    await waitFor(() => expect(historyRequests).toBeGreaterThan(1))
    await waitFor(() =>
      expect(
        screen.getByRole("button", { name: "Generează PDF" }),
      ).toBeEnabled(),
    )
  })
})
