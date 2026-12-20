import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { DateTime } from "luxon"
import { http, HttpResponse } from "msw"
import { afterEach, describe, expect, it } from "vitest"

import { App } from "@/app/App"
import { queryClient } from "@/app/queryClient"
import { createTestRouter } from "@/app/router"
import { server } from "@/test/server"

const api = "http://localhost:3000/api/v1"
const specialist = {
  id: "00000000-0000-4000-8000-000000000011",
  email: "fictional.professional@example.invalid",
  displayName: "Specialist fictiv",
  role: "PSYCHOLOGIST",
  status: "ACTIVE",
  emailVerifiedAt: "2026-01-01T00:00:00Z",
  mfaEnabled: true,
  createdAt: "2026-01-01T00:00:00Z",
}
const appointment = {
  id: "00000000-0000-4000-8000-000000000071",
  responsibleSpecialistId: specialist.id,
  studentId: null,
  recurrenceRuleId: null,
  activityType: "PERSONAL",
  title: "Consultare fictivă",
  startsAt: "2026-12-08T09:30:00+02:00",
  endsAt: "2026-12-08T10:00:00+02:00",
  timeZoneId: "Europe/Chisinau",
  location: "Cabinet fictiv",
  observations: "Notă de test",
  status: "SCHEDULED",
  createdAt: "2026-01-01T00:00:00Z",
  updatedAt: "2026-01-01T00:00:00Z",
  version: 1,
}

afterEach(() => {
  queryClient.clear()
  server.resetHandlers()
})

describe("appointment calendar workflows", () => {
  it("renders appointments in bounded daily and weekly views with keyboard access", async () => {
    const startsAt = DateTime.now()
      .setZone("Europe/Chisinau")
      .set({ hour: 9, minute: 30, second: 0, millisecond: 0 })
      .toISO()!
    const event = {
      ...appointment,
      startsAt,
      endsAt: DateTime.fromISO(startsAt).plus({ minutes: 30 }).toISO()!,
    }
    const requests: URLSearchParams[] = []
    server.use(
      http.get(`${api}/users/me`, () => HttpResponse.json(specialist)),
      http.get(`${api}/appointments`, ({ request }) => {
        requests.push(new URL(request.url).searchParams)
        return HttpResponse.json({
          content: [event],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 100,
        })
      }),
      http.get(`${api}/appointments/${appointment.id}`, () =>
        HttpResponse.json(event),
      ),
    )
    const actor = userEvent.setup()
    const { container } = render(
      <App router={createTestRouter(["/calendar"])} />,
    )
    expect(
      await screen.findByRole("heading", { name: "Calendar" }),
    ).toBeVisible()
    await waitFor(() =>
      expect(
        requests.some(
          (params) =>
            params.has("fromDate") &&
            params.has("toDate") &&
            params.get("size") === "100",
        ),
      ).toBe(true),
    )
    const requestedRange = requests[requests.length - 1]
    expect(requestedRange).toBeDefined()
    if (!requestedRange)
      throw new Error("Expected a visible calendar range request")
    expect(requestedRange.get("fromDate")).toMatch(/^\d{4}-\d{2}-\d{2}$/)
    expect(requestedRange.get("toDate")).toMatch(/^\d{4}-\d{2}-\d{2}$/)
    expect(requestedRange.get("fromDate")).toBe(
      DateTime.now().setZone("Europe/Chisinau").startOf("week").toISODate(),
    )
    await waitFor(() =>
      expect(container.querySelector(".fc-timegrid-event")).toBeInTheDocument(),
    )
    const weeklyEvent = container.querySelector(".fc-timegrid-event")
    expect(weeklyEvent).toBeInTheDocument()
    expect(weeklyEvent).toHaveTextContent("Consultare fictivă")
    expect(weeklyEvent).toHaveAttribute("tabindex", "0")
    expect(weeklyEvent).not.toHaveClass("fc-event-draggable")
    expect(weeklyEvent?.textContent).toContain("9:30")
    const weekTitle = container.querySelector(".fc-toolbar-title")?.textContent
    const dayButton = screen.getByRole("button", { name: "Zi" })
    fireEvent.click(dayButton)
    await waitFor(() =>
      expect(dayButton).toHaveAttribute("aria-pressed", "true"),
    )
    expect(container.querySelector(".fc-toolbar-title")?.textContent).not.toBe(
      weekTitle,
    )
    await waitFor(() => expect(requests.length).toBeGreaterThan(1))
    await waitFor(() =>
      expect(container.querySelector(".fc-timegrid-event")).toBeInTheDocument(),
    )
    const dailyEvent = container.querySelector(".fc-timegrid-event")
    expect(dailyEvent).toBeInTheDocument()
    expect(dailyEvent).toHaveTextContent("Consultare fictivă")
    expect(dailyEvent?.textContent).toContain("9:30")
    await actor.click(container.querySelector(".fc-next-button")!)
    await waitFor(() => expect(requests.length).toBeGreaterThan(1))
    await actor.click(container.querySelector(".fc-prev-button")!)
    await waitFor(() => expect(requests.length).toBeGreaterThan(2))
    const returnedEvent = container.querySelector(".fc-timegrid-event")
    expect(returnedEvent).toBeInTheDocument()
    expect(returnedEvent).toHaveTextContent("Consultare fictivă")
    expect(
      container.querySelector(".fc-timegrid-event")?.textContent,
    ).toContain("9:30")
    if (!(returnedEvent instanceof HTMLElement))
      throw new Error(
        "Expected the visible appointment to be keyboard-focusable",
      )
    returnedEvent.focus()
    await actor.keyboard("{Enter}")
    expect(
      await screen.findByRole("heading", { name: "Consultare fictivă" }),
    ).toBeVisible()
  })

  it("creates a personal appointment with local wall-clock DTO values", async () => {
    server.use(
      http.get(`${api}/users/me`, () => HttpResponse.json(specialist)),
      http.get(`${api}/appointments`, () =>
        HttpResponse.json({
          content: [],
          totalElements: 0,
          totalPages: 0,
          number: 0,
          size: 100,
        }),
      ),
    )
    let body: Record<string, unknown> | undefined
    server.use(
      http.post(`${api}/appointments`, async ({ request }) => {
        body = (await request.json()) as Record<string, unknown>
        return HttpResponse.json(
          {
            firstAppointment: appointment,
            recurrenceRuleId: null,
            occurrencesCreated: 1,
          },
          { status: 201 },
        )
      }),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/calendar"])} />)
    await actor.click(
      await screen.findByRole("button", { name: "Programare nouă" }),
    )
    const dialog = within(await screen.findByRole("dialog"))
    await actor.type(dialog.getByLabelText("Titlu"), "Întâlnire fictivă")
    fireEvent.change(dialog.getByLabelText("Începe la"), {
      target: { value: "2026-12-08T09:30" },
    })
    fireEvent.change(dialog.getByLabelText("Se încheie la"), {
      target: { value: "2026-12-08T10:00" },
    })
    await actor.click(dialog.getByLabelText("Repetă săptămânal"))
    fireEvent.change(dialog.getByLabelText("Repetă săptămânal până la"), {
      target: { value: "2026-12-29" },
    })
    await actor.click(dialog.getByRole("button", { name: "Confirmă" }))
    await waitFor(() => expect(body).toBeDefined())
    expect(body).toMatchObject({
      activityType: "PERSONAL",
      title: "Întâlnire fictivă",
      startsAt: "2026-12-08T09:30:00",
      endsAt: "2026-12-08T10:00:00",
      recurrence: { endDate: "2026-12-29" },
    })
    expect(body).not.toHaveProperty("studentId")
  })

  it("keeps entered values visible after the backend rejects a conflicting appointment", async () => {
    server.use(
      http.get(`${api}/users/me`, () => HttpResponse.json(specialist)),
      http.get(`${api}/appointments`, () =>
        HttpResponse.json({
          content: [],
          totalElements: 0,
          totalPages: 0,
          number: 0,
          size: 100,
        }),
      ),
      http.post(`${api}/appointments`, () =>
        HttpResponse.json(
          {
            type: "about:blank",
            title: "Conflict",
            status: 409,
            code: "APPOINTMENT_CONFLICT",
          },
          {
            status: 409,
            headers: { "Content-Type": "application/problem+json" },
          },
        ),
      ),
    )
    const actor = userEvent.setup()
    render(<App router={createTestRouter(["/calendar"])} />)
    await actor.click(
      await screen.findByRole("button", { name: "Programare nouă" }),
    )
    const dialog = within(await screen.findByRole("dialog"))
    await actor.type(dialog.getByLabelText("Titlu"), "Întâlnire de păstrat")
    fireEvent.change(dialog.getByLabelText("Începe la"), {
      target: { value: "2026-12-08T09:30" },
    })
    fireEvent.change(dialog.getByLabelText("Se încheie la"), {
      target: { value: "2026-12-08T10:00" },
    })
    await actor.click(dialog.getByRole("button", { name: "Confirmă" }))
    expect(
      await screen.findByText(
        "Programarea intră în conflict cu o altă activitate. Verifică ora și încearcă din nou.",
      ),
    ).toBeVisible()
    expect(dialog.getByLabelText("Titlu")).toHaveValue("Întâlnire de păstrat")
    expect(dialog.getByLabelText("Începe la")).toHaveValue("2026-12-08T09:30")
    expect(dialog.getByLabelText("Se încheie la")).toHaveValue(
      "2026-12-08T10:00",
    )
  })

  it("updates an appointment only with a student returned by the authorized selector", async () => {
    const localStart = DateTime.now()
      .setZone("Europe/Chisinau")
      .set({ hour: 9, minute: 30, second: 0, millisecond: 0 })
    const current = {
      ...appointment,
      startsAt: localStart.toISO()!,
      endsAt: localStart.plus({ minutes: 30 }).toISO()!,
    }
    const allowedStudentId = "00000000-0000-4000-8000-000000000072"
    let updateBody: Record<string, unknown> | undefined
    server.use(
      http.get(`${api}/users/me`, () => HttpResponse.json(specialist)),
      http.get(`${api}/appointments`, () =>
        HttpResponse.json({
          content: [current],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 100,
        }),
      ),
      http.get(`${api}/appointments/${current.id}`, () =>
        HttpResponse.json(current),
      ),
      http.get(`${api}/students`, () =>
        HttpResponse.json({
          content: [
            {
              id: allowedStudentId,
              firstName: "Elev",
              lastName: "Autorizat",
              registrationCode: "FICTIV-ALOCAT-01",
            },
          ],
          number: 0,
          totalPages: 1,
          totalElements: 1,
        }),
      ),
      http.put(`${api}/appointments/${current.id}`, async ({ request }) => {
        updateBody = (await request.json()) as Record<string, unknown>
        return HttpResponse.json({ ...current, studentId: allowedStudentId })
      }),
    )
    const actor = userEvent.setup()
    const { container } = render(
      <App router={createTestRouter(["/calendar"])} />,
    )
    await waitFor(() =>
      expect(container.querySelector(".fc-timegrid-event")).toBeInTheDocument(),
    )
    fireEvent.click(container.querySelector(".fc-timegrid-event")!)
    await actor.click(await screen.findByRole("button", { name: "Modifică" }))
    const search = screen.getByLabelText("Caută elevi atribuiți")
    await actor.type(search, "FICTIV")
    const allowedOption = await screen.findByRole("button", {
      name: "Autorizat Elev · FICTIV-ALOCAT-01",
    })
    await actor.click(allowedOption)
    await actor.click(screen.getByRole("button", { name: "Confirmă" }))
    await waitFor(() => expect(updateBody).toBeDefined())
    expect(updateBody).toMatchObject({ studentId: allowedStudentId })
  })

  it("distinguishes stale-version conflicts from schedule conflicts and keeps edits", async () => {
    const localStart = DateTime.now()
      .setZone("Europe/Chisinau")
      .set({ hour: 9, minute: 30, second: 0, millisecond: 0 })
    const current = {
      ...appointment,
      startsAt: localStart.toISO()!,
      endsAt: localStart.plus({ minutes: 30 }).toISO()!,
    }
    server.use(
      http.get(`${api}/users/me`, () => HttpResponse.json(specialist)),
      http.get(`${api}/appointments`, () =>
        HttpResponse.json({
          content: [current],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 100,
        }),
      ),
      http.get(`${api}/appointments/${current.id}`, () =>
        HttpResponse.json(current),
      ),
      http.put(`${api}/appointments/${current.id}`, () =>
        HttpResponse.json(
          {
            type: "about:blank",
            title: "Conflict",
            status: 409,
            code: "CONCURRENT_UPDATE",
          },
          {
            status: 409,
            headers: { "Content-Type": "application/problem+json" },
          },
        ),
      ),
    )
    const actor = userEvent.setup()
    const { container } = render(
      <App router={createTestRouter(["/calendar"])} />,
    )
    await waitFor(() =>
      expect(container.querySelector(".fc-timegrid-event")).toBeInTheDocument(),
    )
    fireEvent.click(container.querySelector(".fc-timegrid-event")!)
    await actor.click(await screen.findByRole("button", { name: "Modifică" }))
    const title = screen.getByLabelText("Titlu")
    await actor.clear(title)
    await actor.type(title, "Titlu nou păstrat")
    await actor.click(screen.getByRole("button", { name: "Confirmă" }))
    expect(
      await screen.findByText(
        "Programarea s-a modificat de la încărcare. Valorile tale au fost păstrate; închide și redeschide programarea pentru a încărca versiunea curentă.",
      ),
    ).toBeVisible()
    expect(title).toHaveValue("Titlu nou păstrat")
  })

  it("cancels through the API and refetches calendar ranges only after confirmation", async () => {
    const localStart = DateTime.now()
      .setZone("Europe/Chisinau")
      .set({ hour: 9, minute: 30, second: 0, millisecond: 0 })
    const current = {
      ...appointment,
      startsAt: localStart.toISO()!,
      endsAt: localStart.plus({ minutes: 30 }).toISO()!,
    }
    let cancelled = false
    let rangeRequests = 0
    server.use(
      http.get(`${api}/users/me`, () => HttpResponse.json(specialist)),
      http.get(`${api}/appointments`, () => {
        rangeRequests += 1
        return HttpResponse.json({
          content: cancelled ? [] : [current],
          totalElements: cancelled ? 0 : 1,
          totalPages: cancelled ? 0 : 1,
          number: 0,
          size: 100,
        })
      }),
      http.get(`${api}/appointments/${current.id}`, () =>
        HttpResponse.json(current),
      ),
      http.post(`${api}/appointments/${current.id}/cancel`, () => {
        cancelled = true
        return new HttpResponse(null, { status: 204 })
      }),
    )
    const actor = userEvent.setup()
    const { container } = render(
      <App router={createTestRouter(["/calendar"])} />,
    )
    await waitFor(() =>
      expect(container.querySelector(".fc-timegrid-event")).toBeInTheDocument(),
    )
    fireEvent.click(container.querySelector(".fc-timegrid-event")!)
    await actor.click(
      await screen.findByRole("button", { name: "Anulează programarea" }),
    )
    const confirmation = screen.getByRole("alertdialog")
    await actor.click(
      within(confirmation).getByRole("button", { name: "Confirmă" }),
    )
    await waitFor(() => expect(cancelled).toBe(true))
    await waitFor(() => expect(rangeRequests).toBeGreaterThan(1))
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument()
  })
})
