import { render, screen, waitFor, within } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { http, HttpResponse } from "msw"
import { afterEach, describe, expect, it } from "vitest"

import { App } from "@/app/App"
import { queryClient } from "@/app/queryClient"
import { createTestRouter } from "@/app/router"
import type { Objective } from "@/features/education-plans/educationPlanApi"
import { educationPlanKeys } from "@/features/education-plans/educationPlanQueries"
import { server } from "@/test/server"

const api = "http://localhost:3000/api/v1"
const planId = "00000000-0000-4000-8000-000000000081"
const studentId = "00000000-0000-4000-8000-000000000031"
const ownerId = "00000000-0000-4000-8000-000000000011"
const groupId = "00000000-0000-4000-8000-000000000091"
const objectiveId = "00000000-0000-4000-8000-000000000092"

const professional = {
  id: ownerId,
  email: "fictional.professional@example.invalid",
  displayName: "Fictional Professional",
  role: "PSYCHOLOGIST",
  status: "ACTIVE",
  emailVerifiedAt: "2026-01-01T00:00:00Z",
  mfaEnabled: true,
  createdAt: "2026-01-01T00:00:00Z",
}

const plan = {
  id: planId,
  studentId,
  responsibleSpecialistId: ownerId,
  planType: "INDIVIDUAL_EDUCATIONAL",
  title: "Plan fictiv pentru sprijin educațional",
  description: "Narațiune profesională confidențială de test.",
  academicYear: "2025-2026",
  startDate: "2025-09-01",
  endDate: "2026-06-30",
  status: "DRAFT",
  createdAt: "2025-09-01T10:00:00Z",
  updatedAt: "2025-09-01T10:00:00Z",
  version: 3,
}

const objectiveTree: Objective[] = [
  {
    id: groupId,
    kind: "GROUP",
    title: "Grup de obiective fictiv",
    description: "Descriere ierarhică privată.",
    displayOrder: 0,
    dueDate: "2026-06-01",
    version: 0,
    children: [
      {
        id: objectiveId,
        kind: "INDIVIDUAL",
        title: "Obiectiv individual fictiv",
        description: "Descrierea obiectivului.",
        displayOrder: 0,
        dueDate: "2026-05-01",
        version: 1,
        children: [],
      },
    ],
  },
]

afterEach(() => {
  queryClient.clear()
  server.resetHandlers()
})

function asProfessional() {
  server.use(http.get(`${api}/users/me`, () => HttpResponse.json(professional)))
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

function renderPlans() {
  return render(<App router={createTestRouter(["/education-plans"])} />)
}

function educationPlanHandlers(
  data: typeof plan = plan,
  tree: typeof objectiveTree = objectiveTree,
) {
  return [
    http.get(`${api}/education-plans`, () => page([data])),
    http.get(`${api}/education-plans/${planId}`, () => HttpResponse.json(data)),
    http.get(`${api}/education-plans/${planId}/objectives`, () =>
      HttpResponse.json(tree),
    ),
  ]
}

function hiddenResourceResponse() {
  return HttpResponse.json(
    {
      type: "about:blank",
      title: "Not Found",
      status: 404,
      detail: "Not found",
      code: "RESOURCE_NOT_FOUND",
    },
    {
      status: 404,
      headers: { "Content-Type": "application/problem+json" },
    },
  )
}

describe("education plan workflows", () => {
  it("purges protected plan data when the detail endpoint hides a revoked assignment", async () => {
    asProfessional()
    server.use(
      http.get(`${api}/education-plans`, () => page([plan])),
      http.get(`${api}/education-plans/${planId}`, () =>
        hiddenResourceResponse(),
      ),
    )
    const actor = userEvent.setup()
    renderPlans()
    expect(await screen.findByText(plan.title)).toBeVisible()
    await actor.click(screen.getByRole("button", { name: "Detalii" }))

    expect(
      await screen.findByRole("heading", { name: "Pagina nu a fost găsită" }),
    ).toBeVisible()
    expect(screen.queryByText(plan.title)).toBeNull()
    expect(screen.queryByText(plan.description)).toBeNull()
    await waitFor(() => {
      expect(
        queryClient.getQueryCache().findAll({
          queryKey: educationPlanKeys.all,
        }),
      ).toHaveLength(0)
    })
  })

  it("purges the plan cache when progress history reports a hidden resource", async () => {
    asProfessional()
    server.use(
      ...educationPlanHandlers({ ...plan, status: "ACTIVE" }),
      http.get(`${api}/education-plans/objectives/:objectiveId/progress`, () =>
        hiddenResourceResponse(),
      ),
    )
    const actor = userEvent.setup()
    renderPlans()
    await actor.click(await screen.findByRole("button", { name: "Detalii" }))
    expect(await screen.findByText(plan.description)).toBeVisible()
    await actor.click(
      (
        await screen.findAllByRole("button", { name: "Istoricul progresului" })
      )[1]!,
    )

    expect(
      await screen.findByRole("heading", { name: "Pagina nu a fost găsită" }),
    ).toBeVisible()
    expect(screen.queryByText(plan.title)).toBeNull()
    expect(screen.queryByText(plan.description)).toBeNull()
    await waitFor(() => {
      expect(
        queryClient.getQueryCache().findAll({
          queryKey: educationPlanKeys.all,
        }),
      ).toHaveLength(0)
    })
  })

  it("uses only supported filters and keeps confidential descriptions out of the collection", async () => {
    asProfessional()
    const requests: URLSearchParams[] = []
    server.use(
      http.get(`${api}/education-plans`, ({ request }) => {
        requests.push(new URL(request.url).searchParams)
        return page([plan])
      }),
    )
    const actor = userEvent.setup()
    renderPlans()

    expect(await screen.findByText(plan.title)).toBeVisible()
    expect(screen.queryByText(plan.description)).toBeNull()
    await actor.type(screen.getByLabelText(/Anul de studii/), "2025-2026")
    await actor.selectOptions(screen.getByLabelText("Stare"), "DRAFT")
    await waitFor(() => {
      expect(
        requests.some((params) => params.get("academicYear") === "2025-2026"),
      ).toBe(true)
      expect(requests.some((params) => params.get("status") === "DRAFT")).toBe(
        true,
      )
      expect(
        requests.every((params) => !params.has("sort") && !params.has("query")),
      ).toBe(true)
    })
    expect((await screen.findAllByText("Ciornă")).at(-1)).toBeVisible()
  })

  it("creates a plan with the generated request contract and an authorized student reference", async () => {
    asProfessional()
    const captured: unknown[] = []
    server.use(
      ...educationPlanHandlers(),
      http.get(`${api}/students`, () =>
        page([
          {
            id: studentId,
            firstName: "Elev",
            lastName: "Fictiv",
            registrationCode: "FICTIONAL-PLAN-1",
            status: "NORMAL",
          },
        ]),
      ),
      http.post(`${api}/education-plans`, async ({ request }) => {
        captured.push(await request.json())
        return HttpResponse.json({ ...plan, status: "DRAFT" }, { status: 201 })
      }),
    )
    const actor = userEvent.setup()
    renderPlans()
    await actor.click(await screen.findByRole("button", { name: "Plan nou" }))
    await actor.click(screen.getByRole("button", { name: "Salvează" }))
    const invalidTitle = screen.getByLabelText(/Titlu/)
    await waitFor(() =>
      expect(invalidTitle).toHaveAttribute("aria-invalid", "true"),
    )
    expect(invalidTitle.getAttribute("aria-describedby")).toContain(
      "education-plan-title-error",
    )
    await actor.type(
      screen.getAllByLabelText("Caută elevi atribuiți")[1]!,
      "Fictiv",
    )
    await actor.click(
      await screen.findByRole("button", { name: /Fictiv Elev/ }),
    )
    await actor.type(screen.getByLabelText(/Titlu/), "Plan educațional nou")
    await actor.type(
      screen.getAllByLabelText(/Anul de studii/)[1]!,
      "2025-2026",
    )
    await actor.type(screen.getByLabelText(/Data începerii/), "2025-09-01")
    await actor.type(screen.getByLabelText(/Data încheierii/), "2026-06-30")
    await actor.click(screen.getByRole("button", { name: "Salvează" }))

    await waitFor(() => expect(captured).toHaveLength(1))
    expect(captured[0]).toEqual({
      planType: "INDIVIDUAL_EDUCATIONAL",
      title: "Plan educațional nou",
      academicYear: "2025-2026",
      startDate: "2025-09-01",
      endDate: "2026-06-30",
      studentId,
    })
  })

  it("submits a draft using its version and does not expose policy-blocked approval actions", async () => {
    asProfessional()
    let current = plan
    server.use(
      ...educationPlanHandlers(),
      http.get(`${api}/education-plans/${planId}`, () =>
        HttpResponse.json(current),
      ),
      http.post(
        `${api}/education-plans/${planId}/transitions`,
        async ({ request }) => {
          const body = (await request.json()) as {
            action: string
            version: number
          }
          expect(body).toEqual({ action: "SUBMIT_FOR_APPROVAL", version: 3 })
          current = { ...current, status: "PENDING_APPROVAL", version: 4 }
          return HttpResponse.json(current)
        },
      ),
    )
    const actor = userEvent.setup()
    renderPlans()
    await actor.click(await screen.findByRole("button", { name: "Detalii" }))
    await actor.click(
      await screen.findByRole("button", { name: "Trimite spre aprobare" }),
    )
    expect(await screen.findByRole("alertdialog")).toBeVisible()
    await actor.click(
      within(screen.getByRole("alertdialog")).getByRole("button", {
        name: "Confirmă",
      }),
    )

    expect(
      await screen.findByText(
        /Politica instituțională de aprobare nu este configurată/,
      ),
    ).toBeVisible()
    expect(screen.queryByRole("button", { name: /Aprobă/ })).toBeNull()
    expect(
      screen.queryByRole("button", { name: /Returnează pentru revizuire/ }),
    ).toBeNull()
    expect(screen.queryByRole("button", { name: "Editează" })).toBeNull()
  })

  it("announces a policy-blocked lifecycle response inside the confirmation dialog", async () => {
    asProfessional()
    server.use(
      ...educationPlanHandlers(),
      http.post(`${api}/education-plans/${planId}/transitions`, () =>
        HttpResponse.json(
          {
            type: "about:blank",
            title: "Forbidden",
            status: 403,
            detail: "Policy not configured",
            code: "PLAN_APPROVAL_POLICY_UNCONFIGURED",
          },
          {
            status: 403,
            headers: { "Content-Type": "application/problem+json" },
          },
        ),
      ),
    )
    const actor = userEvent.setup()
    renderPlans()
    await actor.click(await screen.findByRole("button", { name: "Detalii" }))
    await actor.click(
      await screen.findByRole("button", { name: "Trimite spre aprobare" }),
    )
    await actor.click(
      within(screen.getByRole("alertdialog")).getByRole("button", {
        name: "Confirmă",
      }),
    )

    const dialog = await screen.findByRole("alertdialog")
    expect(within(dialog).getByRole("alert")).toHaveTextContent(
      /Aprobarea sau returnarea planului este blocată/,
    )
    expect(
      within(dialog).getByRole("button", { name: "Confirmă" }),
    ).toBeVisible()
  })

  it("renders nested groups and creates a child using the actual parent reference", async () => {
    asProfessional()
    let tree: Objective[] = objectiveTree
    const captured: unknown[] = []
    server.use(
      http.get(`${api}/education-plans`, () => page([plan])),
      http.get(`${api}/education-plans/${planId}`, () =>
        HttpResponse.json(plan),
      ),
      http.get(`${api}/education-plans/${planId}/objectives`, () =>
        HttpResponse.json(tree),
      ),
      http.post(
        `${api}/education-plans/${planId}/objectives`,
        async ({ request }) => {
          captured.push(await request.json())
          const child: Objective = {
            id: "00000000-0000-4000-8000-000000000093",
            kind: "GROUP",
            title: "Subgrup fictiv",
            displayOrder: 1,
            version: 0,
            children: [],
          }
          const root = tree[0]
          if (root) {
            tree = [{ ...root, children: [...(root.children ?? []), child] }]
          }
          return HttpResponse.json(child, { status: 201 })
        },
      ),
    )
    const actor = userEvent.setup()
    renderPlans()
    await actor.click(await screen.findByRole("button", { name: "Detalii" }))
    expect(await screen.findByText("Obiectiv individual fictiv")).toBeVisible()
    await actor.click(
      screen.getByRole("button", { name: "Adaugă subobiectiv" }),
    )
    await actor.selectOptions(
      screen.getByLabelText(/Tipul obiectivului/),
      "GROUP",
    )
    await actor.type(
      screen.getByLabelText(/Titlul obiectivului/),
      "Subgrup fictiv",
    )
    await actor.click(screen.getByRole("button", { name: "Salvează" }))

    await waitFor(() => expect(captured).toHaveLength(1))
    expect(captured[0]).toEqual({
      parentObjectiveId: groupId,
      kind: "GROUP",
      title: "Subgrup fictiv",
      displayOrder: 0,
    })
    expect(await screen.findByText("Subgrup fictiv")).toBeVisible()
    expect(
      screen.getByRole("button", {
        name: /Restrânge grupul Grup de obiective fictiv/,
      }),
    ).toHaveAttribute("aria-expanded", "true")
  })

  it("updates supported objective fields using the current version", async () => {
    asProfessional()
    const tree: Objective[] = structuredClone(objectiveTree)
    const captured: unknown[] = []
    server.use(
      ...educationPlanHandlers(plan, tree),
      http.put(
        `${api}/education-plans/objectives/${objectiveId}`,
        async ({ request }) => {
          const input = await request.json()
          captured.push(input)
          tree[0]!.children![0] = {
            ...tree[0]!.children![0]!,
            title: "Obiectiv actualizat fictiv",
            version: 2,
          }
          return HttpResponse.json(tree[0]!.children![0])
        },
      ),
    )
    const actor = userEvent.setup()
    renderPlans()
    await actor.click(await screen.findByRole("button", { name: "Detalii" }))
    const objectiveTitle = await screen.findByText("Obiectiv individual fictiv")
    const objectiveItem = objectiveTitle.closest("li")
    expect(objectiveItem).not.toBeNull()
    await actor.click(
      within(objectiveItem as HTMLElement).getByRole("button", {
        name: "Editează",
      }),
    )
    await actor.clear(screen.getByLabelText(/Titlul obiectivului/))
    await actor.type(
      screen.getByLabelText(/Titlul obiectivului/),
      "Obiectiv actualizat fictiv",
    )
    await actor.click(screen.getByRole("button", { name: "Salvează" }))

    await waitFor(() =>
      expect(captured).toEqual([
        {
          title: "Obiectiv actualizat fictiv",
          description: "Descrierea obiectivului.",
          displayOrder: 0,
          dueDate: "2026-05-01",
          version: 1,
        },
      ]),
    )
    expect(await screen.findByText("Obiectiv actualizat fictiv")).toBeVisible()
  })

  it("preserves objective edits on a stale version and refreshes before reopening", async () => {
    asProfessional()
    let version = 1
    let title = "Obiectiv individual fictiv"
    let putCount = 0
    let treeRequests = 0
    const captured: Array<{ version: number; title: string }> = []
    const currentTree = () => {
      const value = structuredClone(objectiveTree)
      value[0]!.children![0] = {
        ...value[0]!.children![0]!,
        title,
        version,
      }
      return value
    }
    server.use(
      http.get(`${api}/education-plans`, () => page([plan])),
      http.get(`${api}/education-plans/${planId}`, () =>
        HttpResponse.json(plan),
      ),
      http.get(`${api}/education-plans/${planId}/objectives`, () => {
        treeRequests += 1
        return HttpResponse.json(currentTree())
      }),
      http.put(
        `${api}/education-plans/objectives/${objectiveId}`,
        async ({ request }) => {
          const input = (await request.json()) as {
            title: string
            version: number
          }
          captured.push(input)
          putCount += 1
          if (putCount === 1) {
            version = 2
            return HttpResponse.json(
              { code: "CONCURRENT_UPDATE", detail: "safe conflict" },
              {
                status: 409,
                headers: { "Content-Type": "application/problem+json" },
              },
            )
          }
          title = input.title
          version = 3
          return HttpResponse.json(currentTree()[0]!.children![0])
        },
      ),
    )
    const actor = userEvent.setup()
    renderPlans()
    await actor.click(await screen.findByRole("button", { name: "Detalii" }))
    let objectiveTitle = await screen.findByText("Obiectiv individual fictiv")
    let objectiveItem = objectiveTitle.closest("li") as HTMLElement
    await actor.click(
      within(objectiveItem).getByRole("button", { name: "Editează" }),
    )
    const titleInput = screen.getByLabelText(/Titlul obiectivului/)
    await actor.clear(titleInput)
    await actor.type(titleInput, "Valoare păstrată după conflict")
    await actor.click(screen.getByRole("button", { name: "Salvează" }))

    expect(await screen.findByText(/a fost modificat între timp/)).toBeVisible()
    expect(screen.getByLabelText(/Titlul obiectivului/)).toHaveValue(
      "Valoare păstrată după conflict",
    )
    await actor.click(
      within(screen.getByRole("dialog")).getByRole("button", {
        name: "Anulează",
      }),
    )
    await actor.click(screen.getByRole("button", { name: "Înapoi" }))
    await actor.click(await screen.findByRole("button", { name: "Detalii" }))
    objectiveTitle = await screen.findByText("Obiectiv individual fictiv")
    await waitFor(() => expect(treeRequests).toBeGreaterThan(1))
    objectiveItem = objectiveTitle.closest("li") as HTMLElement
    await actor.click(
      within(objectiveItem).getByRole("button", { name: "Editează" }),
    )
    await actor.clear(screen.getByLabelText(/Titlul obiectivului/))
    await actor.type(
      screen.getByLabelText(/Titlul obiectivului/),
      "Actualizare după reîncărcare",
    )
    await actor.click(screen.getByRole("button", { name: "Salvează" }))

    await waitFor(() => expect(captured).toHaveLength(2))
    expect(captured[0]).toMatchObject({
      title: "Valoare păstrată după conflict",
      version: 1,
    })
    expect(captured[1]).toMatchObject({
      title: "Actualizare după reîncărcare",
      version: 2,
    })
  })

  it("keeps the user on the assigned plan but hides owner-only actions", async () => {
    asProfessional()
    const sharedPlan = {
      ...plan,
      responsibleSpecialistId: "00000000-0000-4000-8000-000000000012",
    }
    server.use(...educationPlanHandlers(sharedPlan))
    const actor = userEvent.setup()
    renderPlans()
    await actor.click(await screen.findByRole("button", { name: "Detalii" }))

    expect(await screen.findByText(sharedPlan.title)).toBeVisible()
    expect(screen.queryByRole("button", { name: "Editează" })).toBeNull()
    expect(
      screen.queryByRole("button", { name: "Trimite spre aprobare" }),
    ).toBeNull()
    expect(
      screen.queryByRole("button", { name: "Marchează ca finalizat" }),
    ).toBeNull()
    expect(screen.queryByRole("button", { name: "Arhivează" })).toBeNull()
  })

  it("supports keyboard disclosure for nested objectives", async () => {
    asProfessional()
    server.use(...educationPlanHandlers())
    const actor = userEvent.setup()
    renderPlans()
    await actor.click(await screen.findByRole("button", { name: "Detalii" }))

    const collapse = await screen.findByRole("button", {
      name: /Restrânge grupul Grup de obiective fictiv/,
    })
    collapse.focus()
    await actor.keyboard(" ")
    expect(collapse).toHaveAttribute("aria-expanded", "false")
    expect(screen.getByText("Obiectiv individual fictiv")).not.toBeVisible()

    await actor.keyboard(" ")
    expect(collapse).toHaveAttribute("aria-expanded", "true")
    expect(screen.getByText("Obiectiv individual fictiv")).toBeVisible()
  })

  it("completes and archives only after the server returns each lifecycle state", async () => {
    asProfessional()
    let current = { ...plan, status: "ACTIVE", version: 7 }
    const transitions: unknown[] = []
    server.use(
      http.get(`${api}/education-plans`, () => page([current])),
      http.get(`${api}/education-plans/${planId}`, () =>
        HttpResponse.json(current),
      ),
      http.get(`${api}/education-plans/${planId}/objectives`, () =>
        HttpResponse.json([]),
      ),
      http.post(
        `${api}/education-plans/${planId}/transitions`,
        async ({ request }) => {
          const input = (await request.json()) as {
            action: string
            version: number
          }
          transitions.push(input)
          current = {
            ...current,
            status: input.action === "COMPLETE" ? "COMPLETED" : "ARCHIVED",
            version: current.version + 1,
          }
          return HttpResponse.json(current)
        },
      ),
    )
    const actor = userEvent.setup()
    renderPlans()
    await actor.click(await screen.findByRole("button", { name: "Detalii" }))
    await actor.click(
      await screen.findByRole("button", { name: "Marchează ca finalizat" }),
    )
    await actor.click(
      within(screen.getByRole("alertdialog")).getByRole("button", {
        name: "Confirmă",
      }),
    )
    expect(
      await screen.findByRole("button", { name: "Arhivează" }),
    ).toBeVisible()

    await actor.click(screen.getByRole("button", { name: "Arhivează" }))
    await actor.click(
      within(screen.getByRole("alertdialog")).getByRole("button", {
        name: "Confirmă",
      }),
    )
    expect(await screen.findByText("Arhivat")).toBeVisible()
    expect(screen.queryByRole("button", { name: "Arhivează" })).toBeNull()
    expect(transitions).toEqual([
      { action: "COMPLETE", version: 7 },
      { action: "ARCHIVE", version: 8 },
    ])
  })

  it("keeps the lifecycle confirmation open and status unchanged on a stale version", async () => {
    asProfessional()
    const activePlan = { ...plan, status: "ACTIVE", version: 7 }
    server.use(
      ...educationPlanHandlers(activePlan),
      http.post(`${api}/education-plans/${planId}/transitions`, () =>
        HttpResponse.json(
          { code: "CONCURRENT_UPDATE", detail: "safe conflict" },
          {
            status: 409,
            headers: { "Content-Type": "application/problem+json" },
          },
        ),
      ),
    )
    const actor = userEvent.setup()
    renderPlans()
    await actor.click(await screen.findByRole("button", { name: "Detalii" }))
    await actor.click(
      await screen.findByRole("button", { name: "Marchează ca finalizat" }),
    )
    await actor.click(
      within(screen.getByRole("alertdialog")).getByRole("button", {
        name: "Confirmă",
      }),
    )

    const dialog = await screen.findByRole("alertdialog")
    expect(within(dialog).getByRole("alert")).toHaveTextContent(/versiune nouă/)
    expect(screen.getByText("Activ")).toBeVisible()
    expect(
      within(dialog).getByRole("button", { name: "Confirmă" }),
    ).toBeVisible()
  })

  it("records narrative progress only on an active plan and loads bounded chronological history", async () => {
    asProfessional()
    const activePlan = { ...plan, status: "ACTIVE" }
    const captured: unknown[] = []
    const progressResourceIds: string[] = []
    const historyRequests: URLSearchParams[] = []
    server.use(
      ...educationPlanHandlers(activePlan),
      http.get(
        `${api}/education-plans/objectives/:objectiveId/progress`,
        ({ request, params }) => {
          historyRequests.push(new URL(request.url).searchParams)
          progressResourceIds.push(String(params.objectiveId))
          return page([
            {
              id: "00000000-0000-4000-8000-000000000094",
              educationPlanId: planId,
              objectiveId,
              authorUserId: ownerId,
              observedOn: "2026-02-15",
              observation: "Observație fictivă și confidențială.",
              evidenceDescription: "Exemplu fictiv",
              recordedAt: "2026-02-15T10:00:00Z",
            },
          ])
        },
      ),
      http.post(
        `${api}/education-plans/objectives/:objectiveId/progress`,
        async ({ request, params }) => {
          progressResourceIds.push(String(params.objectiveId))
          captured.push(await request.json())
          return HttpResponse.json(
            {
              id: "00000000-0000-4000-8000-000000000095",
              educationPlanId: planId,
              objectiveId,
              authorUserId: ownerId,
              observedOn: "2026-02-15",
              observation: "Observație nouă fictivă.",
              recordedAt: "2026-02-15T11:00:00Z",
            },
            { status: 201 },
          )
        },
      ),
    )
    const actor = userEvent.setup()
    renderPlans()
    await actor.click(await screen.findByRole("button", { name: "Detalii" }))
    await actor.click(
      (
        await screen.findAllByRole("button", { name: "Înregistrează progres" })
      )[1]!,
    )
    await actor.type(screen.getByLabelText(/Data observației/), "2026-02-15")
    await actor.type(
      screen.getByLabelText(/Observație profesională/),
      "Observație nouă fictivă.",
    )
    await actor.type(
      screen.getByLabelText("Descrierea dovezii"),
      "Notiță suport fictivă",
    )
    await actor.click(screen.getByRole("button", { name: "Salvează" }))
    await waitFor(() => expect(captured).toHaveLength(1))
    expect(captured[0]).toEqual({
      observedOn: "2026-02-15",
      observation: "Observație nouă fictivă.",
      evidenceDescription: "Notiță suport fictivă",
    })
    expect(progressResourceIds[0]).toMatch(
      new RegExp(`^${groupId}$|^${objectiveId}$`),
    )

    await actor.click(
      screen.getAllByRole("button", { name: "Istoricul progresului" })[1]!,
    )
    expect(
      await screen.findByText("Observație fictivă și confidențială."),
    ).toBeVisible()
    await waitFor(() => {
      expect(historyRequests[0]?.get("page")).toBe("0")
      expect(historyRequests[0]?.get("size")).toBe("10")
    })
    expect(screen.queryByText(/\b[0-9]{1,3}%\b/)).toBeNull()
  })

  it("hides plan data from administrators and never issues the protected request", async () => {
    let requestedPlans = false
    server.use(
      http.get(`${api}/users/me`, () =>
        HttpResponse.json({ ...professional, role: "ADMIN" }),
      ),
      http.get(`${api}/education-plans`, () => {
        requestedPlans = true
        return page([plan])
      }),
    )
    renderPlans()
    expect(
      await screen.findByRole("heading", { name: "Acces interzis" }),
    ).toBeVisible()
    expect(requestedPlans).toBe(false)
  })

  it("preserves draft edits when the backend detects a stale version", async () => {
    asProfessional()
    server.use(
      ...educationPlanHandlers(),
      http.put(`${api}/education-plans/${planId}`, () =>
        HttpResponse.json(
          { code: "CONCURRENT_UPDATE", detail: "safe conflict" },
          {
            status: 409,
            headers: { "Content-Type": "application/problem+json" },
          },
        ),
      ),
    )
    const actor = userEvent.setup()
    renderPlans()
    await actor.click(await screen.findByRole("button", { name: "Detalii" }))
    await actor.click(
      (await screen.findAllByRole("button", { name: "Editează" }))[0]!,
    )
    const title = screen.getByLabelText(/Titlu/)
    await actor.clear(title)
    await actor.type(title, "Păstrează acest titlu după conflict")
    await actor.click(screen.getByRole("button", { name: "Salvează" }))

    expect(await screen.findByText(/a fost modificat între timp/)).toBeVisible()
    expect(screen.getByLabelText(/Titlu/)).toHaveValue(
      "Păstrează acest titlu după conflict",
    )
  })

  it("leaves no protected data after a draft mutation becomes inaccessible", async () => {
    asProfessional()
    server.use(
      ...educationPlanHandlers(),
      http.put(`${api}/education-plans/${planId}`, () =>
        hiddenResourceResponse(),
      ),
    )
    const actor = userEvent.setup()
    renderPlans()
    await actor.click(await screen.findByRole("button", { name: "Detalii" }))
    await actor.click(
      (await screen.findAllByRole("button", { name: "Editează" }))[0]!,
    )
    const title = screen.getByLabelText(/Titlu/)
    await actor.clear(title)
    await actor.type(title, "Modificare fictivă")
    await actor.click(screen.getByRole("button", { name: "Salvează" }))

    expect(
      await screen.findByRole("heading", { name: "Pagina nu a fost găsită" }),
    ).toBeVisible()
    expect(screen.queryByText(plan.title)).toBeNull()
    await waitFor(() => {
      expect(
        queryClient.getQueryCache().findAll({
          queryKey: educationPlanKeys.all,
        }),
      ).toHaveLength(0)
    })
  })

  it("keeps objective input and reports backend rejection of an invalid parent", async () => {
    asProfessional()
    server.use(
      ...educationPlanHandlers(),
      http.post(`${api}/education-plans/${planId}/objectives`, () =>
        HttpResponse.json(
          {
            type: "about:blank",
            title: "Bad Request",
            status: 400,
            detail: "Invalid objective parent",
            code: "INVALID_OBJECTIVE_PARENT",
          },
          {
            status: 400,
            headers: { "Content-Type": "application/problem+json" },
          },
        ),
      ),
    )
    const actor = userEvent.setup()
    renderPlans()
    await actor.click(await screen.findByRole("button", { name: "Detalii" }))
    expect(await screen.findByText("Obiectiv individual fictiv")).toBeVisible()
    await actor.click(
      screen.getByRole("button", { name: "Adaugă subobiectiv" }),
    )
    await actor.selectOptions(
      screen.getByLabelText(/Tipul obiectivului/),
      "INDIVIDUAL",
    )
    await actor.type(
      screen.getByLabelText(/Titlul obiectivului/),
      "Obiectiv păstrat la eroarea părintelui",
    )
    await actor.click(screen.getByRole("button", { name: "Salvează" }))

    expect(
      await screen.findByText(
        "Verificați titlul, ordinea și termenul obiectivului.",
      ),
    ).toBeVisible()
    expect(screen.getByLabelText(/Titlul obiectivului/)).toHaveValue(
      "Obiectiv păstrat la eroarea părintelui",
    )
    expect(screen.getByRole("dialog")).toBeVisible()
  })
})
