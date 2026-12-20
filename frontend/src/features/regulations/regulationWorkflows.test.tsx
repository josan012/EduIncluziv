import { render, screen, waitFor } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { http, HttpResponse } from "msw"
import { afterEach, describe, expect, it, vi } from "vitest"

import { App } from "@/app/App"
import { queryClient } from "@/app/queryClient"
import { createTestRouter } from "@/app/router"
import { regulationKeys } from "@/features/regulations/regulationQueries"
import { server } from "@/test/server"

const api = "http://localhost:3000/api/v1"
const adminId = "00000000-0000-4000-8000-000000000021"
const regulationId = "00000000-0000-4000-8000-000000000022"

const regulation = {
  id: regulationId,
  title: "Ghid fictiv de testare",
  description: "Document normativ fictiv.",
  category: "PROFESSIONAL_GUIDE",
  status: "ACTIVE",
  originalFilename: "ghid-fictiv.pdf",
  mediaType: "application/pdf",
  fileSize: 5,
  visibleRoles: ["PSYCHOLOGIST"],
  effectiveFrom: "2026-01-01",
  effectiveTo: null,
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
        id: role === "ADMIN" ? adminId : "00000000-0000-4000-8000-000000000023",
        email: "fictional.user@example.invalid",
        displayName: "Fictional User",
        role,
        status: "ACTIVE",
        emailVerifiedAt: "2026-01-01T00:00:00Z",
        mfaEnabled: true,
        createdAt: "2026-01-01T00:00:00Z",
      }),
    ),
  )
}

function emptyPage(page = 0) {
  return {
    content: [],
    totalElements: 0,
    totalPages: 0,
    number: page,
    size: 12,
  }
}

describe("regulation workflows", () => {
  it("sends only the supported server title and category filters", async () => {
    asRole()
    const requested: URLSearchParams[] = []
    server.use(
      http.get(`${api}/regulations`, ({ request }) => {
        const params = new URL(request.url).searchParams
        requested.push(params)
        return HttpResponse.json({
          ...emptyPage(Number(params.get("page") ?? 0)),
          content: [regulation],
          totalElements: 1,
          totalPages: 1,
        })
      }),
    )

    const user = userEvent.setup()
    render(<App router={createTestRouter(["/content/regulations"])} />)
    expect(await screen.findByText(regulation.title)).toBeVisible()
    expect(
      screen.queryByRole("button", { name: "Caută" }),
    ).not.toBeInTheDocument()
    await user.type(screen.getByLabelText("Caută după titlu"), "ghid")
    await user.click(screen.getByLabelText("Categorie"))
    await user.click(
      await screen.findByRole("option", { name: "Ghid profesional" }),
    )
    await waitFor(() =>
      expect(
        requested.some(
          (params) =>
            params.get("title") === "ghid" &&
            params.get("category") === "PROFESSIONAL_GUIDE" &&
            params.get("page") === "0" &&
            params.get("size") === "12" &&
            !params.has("role") &&
            !params.has("sort"),
        ),
      ).toBe(true),
    )
  })

  it("submits the source multipart contract for an administrator PDF upload", async () => {
    asRole("ADMIN")
    let submitted: FormData | undefined
    server.use(
      http.post(`${api}/regulations`, async ({ request }) => {
        submitted = await request.formData()
        return HttpResponse.json(regulation)
      }),
      http.get(`${api}/regulations/${regulationId}`, () =>
        HttpResponse.json(regulation),
      ),
    )

    const user = userEvent.setup()
    render(<App router={createTestRouter(["/content/regulations/new"])} />)
    await user.type(await screen.findByLabelText("Titlu"), regulation.title)
    await user.type(
      await screen.findByLabelText("Descriere"),
      regulation.description,
    )
    await user.upload(
      await screen.findByLabelText("Fișier PDF"),
      new File(["%PDF-fictiv"], "ghid-fictiv.pdf", { type: "application/pdf" }),
    )
    await user.click(screen.getByRole("button", { name: "Salvează" }))

    await waitFor(() => expect(submitted).toBeDefined())
    expect([...submitted!.keys()].sort()).toEqual([
      "category",
      "description",
      "file",
      "title",
    ])
    expect(submitted?.get("title")).toBe(regulation.title)
    expect(submitted?.get("description")).toBe(regulation.description)
    expect(submitted?.get("category")).toBe("REGULATION")
    expect(submitted?.get("file")).toMatchObject({ name: "ghid-fictiv.pdf" })
    expect(submitted?.get("visibleRoles")).toBeNull()
  })

  it("preserves regulation fields and selected file after an upload failure", async () => {
    asRole("ADMIN")
    server.use(
      http.post(`${api}/regulations`, () =>
        HttpResponse.json(
          {
            status: 500,
            code: "INTERNAL_ERROR",
            detail: "private server detail",
          },
          {
            status: 500,
            headers: { "Content-Type": "application/problem+json" },
          },
        ),
      ),
    )

    const user = userEvent.setup()
    render(<App router={createTestRouter(["/content/regulations/new"])} />)
    const title = await screen.findByLabelText("Titlu")
    const description = await screen.findByLabelText("Descriere")
    const fileInput = await screen.findByLabelText("Fișier PDF")
    await user.type(title, "Document fictiv păstrat")
    await user.type(description, "Descriere fictivă păstrată")
    await user.upload(
      fileInput,
      new File(["%PDF-fictiv"], "document-fictiv.pdf", {
        type: "application/pdf",
      }),
    )
    await user.click(screen.getByRole("button", { name: "Salvează" }))

    expect(
      await screen.findByText(
        "Documentul nu a putut fi salvat. Câmpurile introduse au fost păstrate.",
      ),
    ).toBeVisible()
    expect(title).toHaveValue("Document fictiv păstrat")
    expect(description).toHaveValue("Descriere fictivă păstrată")
    expect(fileInput).toHaveProperty("files.0.name", "document-fictiv.pdf")
    expect(screen.queryByText("private server detail")).not.toBeInTheDocument()
  })

  it("keeps administration hidden from professionals while using private authorized PDF downloads", async () => {
    asRole()
    let contentRequests = 0
    const createObjectUrl = vi
      .spyOn(URL, "createObjectURL")
      .mockReturnValue("blob:private-regulation")
    const revokeObjectUrl = vi
      .spyOn(URL, "revokeObjectURL")
      .mockImplementation(() => undefined)
    vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(
      () => undefined,
    )
    server.use(
      http.get(`${api}/regulations/${regulationId}`, () =>
        HttpResponse.json(regulation),
      ),
      http.get(`${api}/regulations/${regulationId}/content`, () => {
        contentRequests += 1
        return new HttpResponse("%PDF-fictiv", {
          headers: { "Content-Type": "application/pdf" },
        })
      }),
    )

    const user = userEvent.setup()
    render(
      <App
        router={createTestRouter([`/content/regulations/${regulationId}`])}
      />,
    )
    expect(await screen.findByText(regulation.description)).toBeVisible()
    expect(
      screen.queryByRole("link", { name: "Editează" }),
    ).not.toBeInTheDocument()
    expect(
      screen.queryByRole("button", { name: "Arhivează" }),
    ).not.toBeInTheDocument()
    await user.click(screen.getByRole("button", { name: "Descarcă PDF" }))
    await waitFor(() => expect(contentRequests).toBe(1))
    await waitFor(() => expect(createObjectUrl).toHaveBeenCalledOnce())
    await waitFor(() =>
      expect(revokeObjectUrl).toHaveBeenCalledWith("blob:private-regulation"),
    )
  })

  it("archives only after server confirmation and drops cached active library pages", async () => {
    asRole("ADMIN")
    let archived = false
    let archiveCalls = 0
    server.use(
      http.get(`${api}/regulations/${regulationId}`, () =>
        HttpResponse.json(regulation),
      ),
      http.get(`${api}/regulations`, () =>
        HttpResponse.json(
          archived
            ? emptyPage()
            : {
                ...emptyPage(),
                content: [regulation],
                totalElements: 1,
                totalPages: 1,
              },
        ),
      ),
      http.post(`${api}/regulations/${regulationId}/archive`, () => {
        archiveCalls += 1
        archived = true
        return new HttpResponse(null, { status: 200 })
      }),
    )
    queryClient.setQueryData(regulationKeys.list({ page: 0, size: 12 }), {
      ...emptyPage(),
      content: [regulation],
      totalElements: 1,
      totalPages: 1,
    })

    const user = userEvent.setup()
    render(
      <App
        router={createTestRouter([`/content/regulations/${regulationId}`])}
      />,
    )
    expect(await screen.findByText(regulation.description)).toBeVisible()
    await user.click(screen.getByRole("button", { name: "Arhivează" }))
    await user.click(await screen.findByRole("button", { name: "Confirmă" }))

    expect(await screen.findByText("Nu au fost găsite documente")).toBeVisible()
    expect(archiveCalls).toBe(1)
    expect(archived).toBe(true)
    expect(
      queryClient.getQueryData(regulationKeys.detail(regulationId)),
    ).toBeUndefined()
  })

  it("does not mount the administrator upload route for a professional", async () => {
    asRole()
    let regulationRequests = 0
    server.use(
      http.get(`${api}/regulations`, () => {
        regulationRequests += 1
        return HttpResponse.json(emptyPage())
      }),
    )

    render(<App router={createTestRouter(["/content/regulations/new"])} />)
    expect(
      await screen.findByText(
        "Nu ai permisiunea necesară pentru această pagină.",
      ),
    ).toBeVisible()
    expect(screen.queryByLabelText("Titlu")).not.toBeInTheDocument()
    expect(regulationRequests).toBe(0)
  })
})
