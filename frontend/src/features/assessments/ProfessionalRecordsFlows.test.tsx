import { render, screen, waitFor, within } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { http, HttpResponse } from "msw"
import { afterEach, describe, expect, it } from "vitest"

import { App } from "@/app/App"
import { queryClient } from "@/app/queryClient"
import { createTestRouter } from "@/app/router"
import { server } from "@/test/server"

const api = "http://localhost:3000/api/v1"
const studentId = "00000000-0000-4000-8000-000000000031"
const secondStudentId = "00000000-0000-4000-8000-000000000032"
const assessmentId = "00000000-0000-4000-8000-000000000041"
const sessionId = "00000000-0000-4000-8000-000000000051"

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

const students = [
  {
    id: studentId,
    firstName: "Test",
    lastName: "Boros",
    registrationCode: "FICTIONAL-031",
    status: "CES",
  },
  {
    id: secondStudentId,
    firstName: "Ana",
    lastName: "Fictivă",
    registrationCode: "FICTIONAL-032",
    status: "NORMAL",
  },
]

const assessment = {
  id: assessmentId,
  studentId,
  responsibleSpecialistId: professional.id,
  assessmentType: "STAP",
  assessmentDate: "2025-02-01",
  results: "Confidential result text",
  professionalObservations: "Confidential observation text",
  recommendations: "Confidential recommendations",
  previousAssessmentId: null,
  nextAssessmentDate: "2025-08-01",
  archivedAt: null,
  createdAt: "2025-02-01T10:00:00Z",
  updatedAt: "2025-02-01T10:00:00Z",
  version: 2,
}

const session = {
  id: sessionId,
  responsibleSpecialistId: professional.id,
  sessionType: "INDIVIDUAL",
  activityType: "EDUCATIONAL_ACTIVITY",
  sessionDate: "2025-03-01",
  startTime: "10:00:00",
  durationMinutes: 45,
  subject: "Matematică",
  teacherName: "Cadru fictiv",
  topic: "Subiect fictiv",
  description: "Descriere profesională fictivă",
  professionalObservations: "Observație privată fictivă",
  participantIds: [studentId],
  participants: [
    {
      id: studentId,
      firstName: "Test",
      lastName: "Boros",
      registrationCode: "FICTIONAL-031",
    },
  ],
  archivedAt: null,
  createdAt: "2025-03-01T11:00:00Z",
  updatedAt: "2025-03-01T11:00:00Z",
  version: 3,
}

afterEach(() => {
  queryClient.clear()
  server.resetHandlers()
})

function asProfessional() {
  server.use(
    http.get(`${api}/users/me`, () => HttpResponse.json(professional)),
    http.get(`${api}/students`, ({ request }) => {
      const query = new URL(request.url).searchParams.get("query") ?? ""
      const found = students.filter((student) =>
        `${student.firstName} ${student.lastName} ${student.registrationCode}`
          .toLowerCase()
          .includes(query.toLowerCase()),
      )
      return page(found, 0, 1, 10)
    }),
  )
}

function page<T>(content: T[], number = 0, totalPages = 1, size = 25) {
  return HttpResponse.json({
    content,
    totalElements: content.length,
    totalPages,
    number,
    size,
  })
}

describe("assessment and professional session workflows", () => {
  it("filters assessment history with source-supported parameters and keeps narratives out of list rows", async () => {
    asProfessional()
    const requests: URLSearchParams[] = []
    server.use(
      http.get(`${api}/assessments`, ({ request }) => {
        requests.push(new URL(request.url).searchParams)
        return page([assessment])
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/assessments"])} />)
    expect(await screen.findByText("STAP")).toBeVisible()
    expect(screen.queryByText("Confidential observation text")).toBeNull()
    await actor.selectOptions(screen.getByLabelText("Tipul evaluării"), "STAP")
    await actor.type(screen.getByLabelText("De la data"), "2025-01-01")
    await actor.type(screen.getByLabelText("Până la data"), "2025-12-31")
    await waitFor(() => {
      expect(requests.some((params) => params.get("type") === "STAP")).toBe(
        true,
      )
      expect(
        requests.some((params) => params.get("fromDate") === "2025-01-01"),
      ).toBe(true)
      expect(
        requests.some((params) => params.get("toDate") === "2025-12-31"),
      ).toBe(true)
    })
    expect(requests.every((params) => !params.has("sort"))).toBe(true)
  })

  it("hides assessment mutations for records owned by another specialist", async () => {
    asProfessional()
    server.use(
      http.get(`${api}/assessments`, () =>
        page([{ ...assessment, responsibleSpecialistId: secondStudentId }]),
      ),
    )
    render(<App router={createTestRouter(["/assessments"])} />)
    const row = await screen.findByRole("row", { name: /STAP/ })
    expect(within(row).getByRole("button", { name: "Detalii" })).toBeVisible()
    expect(within(row).queryByRole("button", { name: "Editează" })).toBeNull()
    expect(within(row).queryByRole("button", { name: "Arhivează" })).toBeNull()
  })

  it("hides session mutations for records owned by another specialist", async () => {
    asProfessional()
    server.use(
      http.get(`${api}/sessions`, () =>
        page([{ ...session, responsibleSpecialistId: secondStudentId }]),
      ),
      http.get(`${api}/sessions/statistics`, () => HttpResponse.json({})),
    )
    render(<App router={createTestRouter(["/sessions"])} />)
    const row = await screen.findByRole("row", { name: /Subiect fictiv/ })
    expect(within(row).getByRole("button", { name: "Detalii" })).toBeVisible()
    expect(within(row).queryByRole("button", { name: "Editează" })).toBeNull()
    expect(within(row).queryByRole("button", { name: "Arhivează" })).toBeNull()
  })

  it("loads confidential assessment content only after opening the authorized detail view", async () => {
    asProfessional()
    server.use(
      http.get(`${api}/assessments`, () => page([assessment])),
      http.get(`${api}/assessments/${assessmentId}`, () =>
        HttpResponse.json(assessment),
      ),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/assessments"])} />)
    await actor.click(await screen.findByRole("button", { name: "Detalii" }))
    const detail = within(await screen.findByRole("dialog"))
    expect(
      await detail.findByText("Confidential observation text"),
    ).toBeVisible()
    expect(detail.getByText("Confidential recommendations")).toBeVisible()
  })

  it("requires a same-student prior STAP record for a STAP reassessment", async () => {
    asProfessional()
    let creates = 0
    const previous = {
      ...assessment,
      id: "00000000-0000-4000-8000-000000000042",
      assessmentDate: "2024-02-01",
    }
    server.use(
      http.get(`${api}/assessments`, () => page([])),
      http.get(`${api}/students/${studentId}/assessments`, () =>
        page([previous]),
      ),
      http.post(`${api}/assessments`, async ({ request }) => {
        creates += 1
        const body = await request.json()
        expect(body).toMatchObject({
          studentId,
          assessmentType: "STAP_REASSESSMENT",
          previousAssessmentId: previous.id,
        })
        return HttpResponse.json(
          { ...assessment, assessmentType: "STAP_REASSESSMENT" },
          { status: 201 },
        )
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/assessments"])} />)
    await actor.click(
      await screen.findByRole("button", { name: "Adaugă evaluare" }),
    )
    const dialog = within(await screen.findByRole("dialog"))
    await actor.type(
      dialog.getByLabelText("Caută elevi atribuiți"),
      "FICTIONAL-031",
    )
    await actor.click(await dialog.findByRole("button", { name: /Boros Test/ }))
    await actor.selectOptions(
      dialog.getByLabelText("Tipul evaluării"),
      "STAP_REASSESSMENT",
    )
    await actor.type(dialog.getByLabelText("Data evaluării"), "2025-02-01")
    await actor.type(
      dialog.getByLabelText("Rezultate"),
      "Rezultat profesional fictiv",
    )
    await actor.click(dialog.getByRole("button", { name: "Confirmă" }))
    expect(await dialog.findByText("Verifică această valoare.")).toBeVisible()
    expect(creates).toBe(0)
    await actor.selectOptions(
      dialog.getByLabelText("Evaluare precedentă"),
      previous.id,
    )
    await actor.click(dialog.getByRole("button", { name: "Confirmă" }))
    await waitFor(() => expect(creates).toBe(1))
  })

  it("sends the loaded assessment version on update and preserves input after concurrent update conflict", async () => {
    asProfessional()
    let body: Record<string, unknown> | undefined
    server.use(
      http.get(`${api}/assessments`, () => page([assessment])),
      http.put(`${api}/assessments/${assessmentId}`, async ({ request }) => {
        body = (await request.json()) as Record<string, unknown>
        return HttpResponse.json(
          { status: 409, code: "CONCURRENT_UPDATE" },
          {
            status: 409,
            headers: { "Content-Type": "application/problem+json" },
          },
        )
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/assessments"])} />)
    await actor.click(await screen.findByRole("button", { name: "Modifică" }))
    const dialog = within(await screen.findByRole("dialog"))
    const results = dialog.getByLabelText("Rezultate")
    await actor.clear(results)
    await actor.type(results, "Revizuit cu atenție")
    await actor.click(dialog.getByRole("button", { name: "Confirmă" }))
    expect(await dialog.findByText(/Evidența s-a modificat/)).toBeVisible()
    expect(results).toHaveValue("Revizuit cu atenție")
    expect(body).toMatchObject({ version: 2, results: "Revizuit cu atenție" })
  })

  it("maps backend field validation errors to the assessment form without losing content", async () => {
    asProfessional()
    server.use(
      http.get(`${api}/assessments`, () => page([])),
      http.post(`${api}/assessments`, () =>
        HttpResponse.json(
          {
            status: 400,
            code: "INVALID_ASSESSMENT",
            fieldErrors: [{ field: "results", code: "NotBlank" }],
          },
          {
            status: 400,
            headers: { "Content-Type": "application/problem+json" },
          },
        ),
      ),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/assessments"])} />)
    await actor.click(
      await screen.findByRole("button", { name: "Adaugă evaluare" }),
    )
    const dialog = within(await screen.findByRole("dialog"))
    await actor.type(
      dialog.getByLabelText("Caută elevi atribuiți"),
      "FICTIONAL-031",
    )
    await actor.click(await dialog.findByRole("button", { name: /Boros Test/ }))
    await actor.type(dialog.getByLabelText("Data evaluării"), "2025-02-01")
    await actor.type(dialog.getByLabelText("Rezultate"), "Valori păstrate")
    await actor.click(dialog.getByRole("button", { name: "Confirmă" }))
    expect(await dialog.findByText("Verifică această valoare.")).toBeVisible()
    expect(dialog.getByLabelText("Rezultate")).toHaveValue("Valori păstrate")
    expect(await dialog.findByText(/Verifică datele introduse/)).toBeVisible()
  })

  it("shows server-owned session metrics separately from the paginated session list", async () => {
    asProfessional()
    let statisticsRequests = 0
    server.use(
      http.get(`${api}/sessions`, () => page([session])),
      http.get(`${api}/sessions/statistics`, () => {
        statisticsRequests += 1
        return HttpResponse.json({
          numberOfSessions: 91,
          numberOfIndividualSessions: 44,
          numberOfGroupSessions: 47,
          numberOfUniqueParticipants: 34,
          totalParticipantSessionAssociations: 105,
          averageSessionParticipationsPerBeneficiary: 3.09,
        })
      }),
    )
    render(<App router={createTestRouter(["/sessions"])} />)
    expect(await screen.findByText("91")).toBeVisible()
    expect(screen.getByText("44")).toBeVisible()
    expect(screen.getByText("47")).toBeVisible()
    expect(screen.getByText("34")).toBeVisible()
    expect(screen.getByText("105")).toBeVisible()
    expect(statisticsRequests).toBeGreaterThan(0)
  })

  it("creates a group session with any two distinct active students for a psychologist", async () => {
    asProfessional()
    let created = false
    const studentQueries: URLSearchParams[] = []
    server.use(
      http.get(`${api}/sessions`, () => page(created ? [session] : [])),
      http.get(`${api}/sessions/statistics`, () =>
        HttpResponse.json({
          numberOfSessions: created ? 1 : 0,
          numberOfIndividualSessions: 0,
          numberOfGroupSessions: created ? 1 : 0,
          numberOfUniqueParticipants: created ? 2 : 0,
          totalParticipantSessionAssociations: created ? 2 : 0,
          averageSessionParticipationsPerBeneficiary: 1,
        }),
      ),
      http.get(`${api}/students`, ({ request }) => {
        studentQueries.push(new URL(request.url).searchParams)
        const query = new URL(request.url).searchParams.get("query") ?? ""
        const found = students.filter((student) =>
          `${student.firstName} ${student.lastName} ${student.registrationCode}`
            .toLowerCase()
            .includes(query.toLowerCase()),
        )
        return page(found, 0, 1, 10)
      }),
      http.post(`${api}/sessions`, async ({ request }) => {
        const body = (await request.json()) as Record<string, unknown>
        expect(body).toEqual({
          sessionType: "GROUP",
          activityType: "EDUCATIONAL_ACTIVITY",
          sessionDate: "2025-04-01",
          startTime: "10:00:00",
          durationMinutes: 45,
          topic: "Group discussion",
          description: "Descriere fictivă",
          participantIds: [studentId, secondStudentId],
        })
        created = true
        return HttpResponse.json(
          {
            ...session,
            sessionType: "GROUP",
            participantIds: [studentId, secondStudentId],
            participants: [
              session.participants[0],
              {
                id: secondStudentId,
                firstName: "Ana",
                lastName: "Fictivă",
                registrationCode: "FICTIONAL-032",
              },
            ],
            topic: "Group discussion",
          },
          { status: 201 },
        )
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/sessions"])} />)
    await actor.click(
      await screen.findByRole("button", { name: "Înregistrează ședință" }),
    )
    const dialog = within(await screen.findByRole("dialog"))
    await actor.selectOptions(dialog.getByLabelText("Tip ședință"), "GROUP")
    await actor.type(dialog.getByLabelText("Data ședinței"), "2025-04-01")
    await actor.type(dialog.getByLabelText("Ora de început"), "10:00")
    await actor.clear(dialog.getByLabelText("Durata în minute"))
    await actor.type(dialog.getByLabelText("Durata în minute"), "45")
    await actor.type(dialog.getByLabelText("Subiect"), "Group discussion")
    await actor.type(dialog.getByLabelText("Descriere"), "Descriere fictivă")
    const picker = dialog.getByLabelText("Caută orice elev activ")
    await actor.type(picker, "FICTIONAL")
    const studentResults = within(
      await dialog.findByRole("list", { name: "Elevi activi găsiți" }),
    )
    await waitFor(() =>
      expect(
        studentQueries.some((params) => params.get("assignedOnly") === "false"),
      ).toBe(true),
    )
    await actor.click(
      studentResults.getByRole("button", { name: /Boros Test/ }),
    )
    expect(
      studentResults.getByRole("button", { name: /Boros Test/ }),
    ).toBeDisabled()
    await actor.click(dialog.getByRole("button", { name: "Confirmă" }))
    expect(
      await dialog.findByText(/ședința de grup necesită cel puțin doi/),
    ).toBeVisible()
    expect(created).toBe(false)
    await actor.click(
      studentResults.getByRole("button", { name: /Fictivă Ana/ }),
    )
    expect(
      dialog.getByRole("list", { name: "Elevi selectați" }).children,
    ).toHaveLength(2)
    await actor.click(dialog.getByRole("button", { name: "Confirmă" }))
    await waitFor(() => expect(created).toBe(true))
  })

  it("submits an individual session with one unassigned student selected", async () => {
    asProfessional()
    let submittedBody: Record<string, unknown> | undefined
    server.use(
      http.get(`${api}/sessions`, () => page([])),
      http.get(`${api}/sessions/statistics`, () => HttpResponse.json({})),
      http.post(`${api}/sessions`, async ({ request }) => {
        submittedBody = (await request.json()) as Record<string, unknown>
        return HttpResponse.json(session, { status: 201 })
      }),
    )

    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/sessions"])} />)
    await actor.click(
      await screen.findByRole("button", { name: "Înregistrează ședință" }),
    )
    const dialog = within(await screen.findByRole("dialog"))
    await actor.type(dialog.getByLabelText("Data ședinței"), "2025-04-01")
    await actor.type(dialog.getByLabelText("Ora de început"), "10:00")
    await actor.type(dialog.getByLabelText("Subiect"), "Individual discussion")
    await actor.type(dialog.getByLabelText("Descriere"), "Descriere fictivă")
    await actor.type(
      dialog.getByLabelText("Caută orice elev activ"),
      "FICTIONAL-031",
    )
    await actor.click(
      await within(
        await dialog.findByRole("list", { name: "Elevi activi găsiți" }),
      ).findByRole("button", { name: /Boros Test/ }),
    )

    await actor.click(dialog.getByRole("button", { name: "Confirmă" }))

    await waitFor(() =>
      expect(submittedBody?.participantIds).toEqual([studentId]),
    )
  })

  it("shows participant names in session details", async () => {
    asProfessional()
    server.use(
      http.get(`${api}/sessions`, () => page([session])),
      http.get(`${api}/sessions/statistics`, () => HttpResponse.json({})),
      http.get(`${api}/sessions/${sessionId}`, () =>
        HttpResponse.json(session),
      ),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/sessions"])} />)
    await actor.click(await screen.findByRole("button", { name: "Detalii" }))
    const details = within(await screen.findByRole("dialog"))
    expect(details.getByText("Boros Test · FICTIONAL-031")).toBeVisible()
  })

  it("sends the current session version and preserves edited text after a concurrent update conflict", async () => {
    asProfessional()
    let body: Record<string, unknown> | undefined
    server.use(
      http.get(`${api}/sessions`, () => page([session])),
      http.get(`${api}/sessions/statistics`, () => HttpResponse.json({})),
      http.put(`${api}/sessions/${sessionId}`, async ({ request }) => {
        body = (await request.json()) as Record<string, unknown>
        return HttpResponse.json(
          { status: 409, code: "CONCURRENT_UPDATE" },
          {
            status: 409,
            headers: { "Content-Type": "application/problem+json" },
          },
        )
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/sessions"])} />)
    await actor.click(await screen.findByRole("button", { name: "Modifică" }))
    const dialog = within(await screen.findByRole("dialog"))
    expect(
      dialog.getByRole("list", { name: "Elevi selectați" }),
    ).toHaveTextContent("Boros Test · FICTIONAL-031")
    const topic = dialog.getByLabelText("Subiect")
    await actor.clear(topic)
    await actor.type(topic, "Subiect editat")
    await actor.click(dialog.getByRole("button", { name: "Confirmă" }))
    expect(await dialog.findByText(/Evidența s-a modificat/)).toBeVisible()
    expect(topic).toHaveValue("Subiect editat")
    expect(body).toMatchObject({
      version: 3,
      topic: "Subiect editat",
      participantIds: [studentId],
    })
  })

  it("archives a completed session only after confirmation and refreshes the server list", async () => {
    asProfessional()
    let archived = false
    server.use(
      http.get(`${api}/sessions`, () => page(archived ? [] : [session])),
      http.get(`${api}/sessions/statistics`, () =>
        HttpResponse.json({ numberOfSessions: archived ? 0 : 1 }),
      ),
      http.post(`${api}/sessions/${sessionId}/archive`, () => {
        archived = true
        return new HttpResponse(null, { status: 204 })
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/sessions"])} />)
    await actor.click(await screen.findByRole("button", { name: "Arhivează" }))
    expect(await screen.findByRole("alertdialog")).toBeVisible()
    await actor.click(screen.getByRole("button", { name: "Confirmă" }))
    await waitFor(() => expect(archived).toBe(true))
    expect(
      await screen.findByText("Nu există ședințe pentru filtrele selectate."),
    ).toBeVisible()
  })

  it("rejects an individual session without exactly one participant before calling the API", async () => {
    asProfessional()
    let creates = 0
    server.use(
      http.get(`${api}/sessions`, () => page([])),
      http.get(`${api}/sessions/statistics`, () => HttpResponse.json({})),
      http.post(`${api}/sessions`, () => {
        creates += 1
        return HttpResponse.json(session, { status: 201 })
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/sessions"])} />)
    await actor.click(
      await screen.findByRole("button", { name: "Înregistrează ședință" }),
    )
    const dialog = within(await screen.findByRole("dialog"))
    await actor.type(dialog.getByLabelText("Data ședinței"), "2025-04-01")
    await actor.type(dialog.getByLabelText("Ora de început"), "10:00")
    await actor.clear(dialog.getByLabelText("Durata în minute"))
    await actor.type(dialog.getByLabelText("Durata în minute"), "0")
    await actor.type(dialog.getByLabelText("Subiect"), "Individual")
    await actor.type(dialog.getByLabelText("Descriere"), "Descriere fictivă")
    await actor.click(dialog.getByRole("button", { name: "Confirmă" }))
    expect(
      await dialog.findByText(/Ședința individuală necesită un participant/),
    ).toBeVisible()
    const participantErrorId = dialog
      .getByLabelText("Caută orice elev activ")
      .getAttribute("aria-describedby")
    expect(participantErrorId).toBe("session-participants-error")
    expect(document.getElementById(participantErrorId ?? "")).toBeVisible()
    const durationErrorId = dialog
      .getByLabelText("Durata în minute")
      .getAttribute("aria-describedby")
    expect(durationErrorId).toBe("session-duration-error")
    expect(document.getElementById(durationErrorId ?? "")).toBeVisible()
    expect(dialog.getAllByRole("alert").length).toBeGreaterThan(1)
    expect(creates).toBe(0)
  })

  it("shows only server-returned active student choices and preserves values after a resource denial", async () => {
    asProfessional()
    let creates = 0
    let assignmentActive = true
    server.use(
      http.get(`${api}/students`, () =>
        page(assignmentActive ? [students[0]] : []),
      ),
      http.get(`${api}/sessions`, () => page([])),
      http.get(`${api}/sessions/statistics`, () => HttpResponse.json({})),
      http.post(`${api}/sessions`, () => {
        creates += 1
        assignmentActive = false
        return HttpResponse.json(
          { status: 404, code: "STUDENT_NOT_FOUND" },
          {
            status: 404,
            headers: { "Content-Type": "application/problem+json" },
          },
        )
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/sessions"])} />)
    await actor.click(
      await screen.findByRole("button", { name: "Înregistrează ședință" }),
    )
    const dialog = within(await screen.findByRole("dialog"))
    await actor.type(dialog.getByLabelText("Data ședinței"), "2025-04-01")
    await actor.type(dialog.getByLabelText("Ora de început"), "10:00")
    await actor.clear(dialog.getByLabelText("Durata în minute"))
    await actor.type(dialog.getByLabelText("Durata în minute"), "30")
    await actor.type(dialog.getByLabelText("Subiect"), "Authorized participant")
    await actor.type(dialog.getByLabelText("Descriere"), "Descriere fictivă")
    await actor.type(
      dialog.getByLabelText("Caută orice elev activ"),
      "FICTIONAL",
    )
    const studentResults = within(
      await dialog.findByRole("list", { name: "Elevi activi găsiți" }),
    )
    await actor.click(
      studentResults.getByRole("button", { name: /Boros Test/ }),
    )
    expect(dialog.queryByRole("button", { name: /Fictivă Ana/ })).toBeNull()
    await actor.click(dialog.getByRole("button", { name: "Confirmă" }))
    expect(
      await dialog.findByText(
        /Elevul nu mai este disponibil pentru contul curent/,
      ),
    ).toBeVisible()
    expect(dialog.getByLabelText("Subiect")).toHaveValue(
      "Authorized participant",
    )
    expect(dialog.queryByText("Boros Test · FICTIONAL-031")).toBeNull()
    expect(creates).toBe(1)
  })

  it("exposes bounded assessment and session histories from the student details view", async () => {
    asProfessional()
    const historyRequests: string[] = []
    server.use(
      http.get(`${api}/students`, () => page([students[0]])),
      http.get(`${api}/students/${studentId}`, () =>
        HttpResponse.json({
          ...students[0],
          dateOfBirth: "2014-01-01",
          schoolClassName: "4A",
          academicYear: "2025-2026",
        }),
      ),
      http.get(`${api}/classes`, () => page([])),
      http.get(`${api}/students/${studentId}/assessments`, ({ request }) => {
        historyRequests.push(
          new URL(request.url).pathname + new URL(request.url).search,
        )
        return page([assessment], 0, 1, 10)
      }),
      http.get(`${api}/students/${studentId}/sessions`, ({ request }) => {
        historyRequests.push(
          new URL(request.url).pathname + new URL(request.url).search,
        )
        return page([session], 0, 1, 10)
      }),
      http.get(`${api}/assessments/${assessmentId}`, () =>
        HttpResponse.json(assessment),
      ),
      http.get(`${api}/sessions/${sessionId}`, () =>
        HttpResponse.json(session),
      ),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/students"])} />)
    await actor.click(await screen.findByRole("button", { name: "Detalii" }))
    const studentDialog = within(await screen.findByRole("dialog"))
    await actor.click(studentDialog.getByRole("tab", { name: "Evaluări" }))
    expect(await studentDialog.findByText("STAP")).toBeVisible()
    await actor.click(studentDialog.getByRole("tab", { name: "Ședințe" }))
    expect(await studentDialog.findByText("Subiect fictiv")).toBeVisible()
    expect(historyRequests.some((request) => request.includes("size=10"))).toBe(
      true,
    )
  })

  it("denies professional record routes to administrators before issuing feature requests", async () => {
    const calls: string[] = []
    server.use(
      http.get(`${api}/users/me`, () =>
        HttpResponse.json({ ...professional, role: "ADMIN" }),
      ),
      http.get(`${api}/sessions`, () => {
        calls.push("sessions")
        return page([])
      }),
      http.get(`${api}/assessments`, () => {
        calls.push("assessments")
        return page([])
      }),
    )
    render(<App router={createTestRouter(["/sessions"])} />)
    expect(
      await screen.findByRole("heading", { name: "Acces interzis" }),
    ).toBeVisible()
    expect(calls).toEqual([])
  })
})
