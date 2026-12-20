import { render, screen, waitFor } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { http, HttpResponse } from "msw"
import { afterEach, describe, expect, it, vi } from "vitest"

import { App } from "@/app/App"
import { queryClient } from "@/app/queryClient"
import { createTestRouter } from "@/app/router"
import { blogKeys } from "@/features/blog/blogQueries"
import { server } from "@/test/server"

const api = "http://localhost:3000/api/v1"
const actorId = "00000000-0000-4000-8000-000000000011"
const otherAuthorId = "00000000-0000-4000-8000-000000000012"
const postId = "00000000-0000-4000-8000-000000000041"
const attachmentId = "00000000-0000-4000-8000-000000000051"

const post = {
  id: postId,
  authorId: actorId,
  title: "Noutăți fictive",
  bodyHtml: "<p>Conținut pentru test.</p>",
  status: "DRAFT",
  visibleRoles: [],
  createdAt: "2026-05-01T10:00:00Z",
  publishedAt: null,
  version: 0,
}

const attachment = {
  id: attachmentId,
  originalFilename: "imagine-test.png",
  mediaType: "image/png",
  fileSize: 8,
  createdAt: "2026-05-01T10:10:00Z",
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

describe("blog workflows", () => {
  it("uses server status, author, and published-date filters without injecting returned HTML", async () => {
    asRole()
    const queries: URLSearchParams[] = []
    server.use(
      http.get(`${api}/blog-posts`, ({ request }) => {
        const params = new URL(request.url).searchParams
        queries.push(params)
        return HttpResponse.json({
          content: [
            {
              ...post,
              status: "PUBLISHED",
              authorId: otherAuthorId,
              bodyHtml:
                '<h2>Safe text</h2><img src="x" onerror="window.blogXss=true"><script>window.blogXss=true</script>',
              publishedAt: "2026-05-03T10:00:00Z",
            },
          ],
          totalElements: 1,
          totalPages: 1,
          number: Number(params.get("page") ?? 0),
          size: Number(params.get("size") ?? 12),
        })
      }),
    )
    const user = userEvent.setup()
    const { container } = render(
      <App router={createTestRouter(["/content/blog"])} />,
    )
    expect(await screen.findByText("Safe text")).toBeVisible()
    expect(
      screen.queryByRole("button", { name: "Aplică filtrele" }),
    ).not.toBeInTheDocument()
    expect(container.querySelector("img, script")).toBeNull()
    expect((window as Window & { blogXss?: boolean }).blogXss).toBeUndefined()

    await user.click(screen.getByLabelText("Stare"))
    await user.click(await screen.findByRole("option", { name: "Publicat" }))
    await user.type(
      screen.getByRole("textbox", { name: "ID-ul autorului" }),
      otherAuthorId,
    )
    await user.type(screen.getByLabelText("Publicat de la"), "2026-05-01T10:00")
    await user.type(
      screen.getByLabelText("Publicat înainte de"),
      "2026-05-10T10:00",
    )
    await waitFor(() =>
      expect(
        queries.some(
          (params) =>
            params.get("status") === "PUBLISHED" &&
            params.get("authorId") === otherAuthorId &&
            params.has("publishedFrom") &&
            params.has("publishedTo") &&
            params.get("size") === "12",
        ),
      ).toBe(true),
    )
  })

  it("creates the actual HTML DTO from escaped plain text and does not accept raw markup", async () => {
    asRole()
    let body: unknown
    server.use(
      http.post(`${api}/blog-posts`, async ({ request }) => {
        body = await request.json()
        return HttpResponse.json(
          { ...post, bodyHtml: "<p>Update fictiv.</p>" },
          { status: 200 },
        )
      }),
      http.get(`${api}/blog-posts/${postId}`, () =>
        HttpResponse.json({ ...post, bodyHtml: "<p>Update fictiv.</p>" }),
      ),
      http.get(`${api}/blog-posts/${postId}/attachments`, () =>
        HttpResponse.json(emptyPage()),
      ),
    )
    const user = userEvent.setup()
    render(<App router={createTestRouter(["/content/blog/new"])} />)
    await user.type(
      await screen.findByLabelText("Titlul articolului"),
      "Test de conținut",
    )
    await user.type(
      await screen.findByLabelText("Textul articolului"),
      "Text sigur\n\n<script>alert(1)</script>",
    )
    await user.click(screen.getByRole("button", { name: "Salvează" }))

    await waitFor(() => expect(body).toBeDefined())
    expect(body).toEqual({
      title: "Test de conținut",
      bodyHtml: "<p>Text sigur</p><p>&lt;script&gt;alert(1)&lt;/script&gt;</p>",
      visibleRoles: [],
    })
    expect(await screen.findByText("Update fictiv.")).toBeVisible()
  })

  it("preserves blog editor values and uses a safe message after a server failure", async () => {
    asRole()
    server.use(
      http.post(`${api}/blog-posts`, () =>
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
    render(<App router={createTestRouter(["/content/blog/new"])} />)
    const title = await screen.findByLabelText("Titlul articolului")
    const body = await screen.findByLabelText("Textul articolului")
    await user.type(title, "Articol fictiv păstrat")
    await user.type(body, "Conținut fictiv păstrat")
    await user.click(screen.getByRole("button", { name: "Salvează" }))

    expect(
      await screen.findByText(
        "Articolul nu a putut fi salvat. Textul introdus a fost păstrat.",
      ),
    ).toBeVisible()
    expect(title).toHaveValue("Articol fictiv păstrat")
    expect(body).toHaveValue("Conținut fictiv păstrat")
    expect(screen.queryByText("private server detail")).not.toBeInTheDocument()
  })

  it("does not allow another author to edit a visible post", async () => {
    asRole()
    let updateRequests = 0
    server.use(
      http.get(`${api}/blog-posts/${postId}`, () =>
        HttpResponse.json({
          ...post,
          authorId: otherAuthorId,
          status: "PUBLISHED",
          visibleRoles: ["PSYCHOLOGIST"],
        }),
      ),
      http.put(`${api}/blog-posts/${postId}`, () => {
        updateRequests += 1
        return HttpResponse.json(post)
      }),
    )
    render(<App router={createTestRouter([`/content/blog/${postId}/edit`])} />)
    expect(
      await screen.findByText(
        "Nu ai permisiunea necesară pentru a deschide această secțiune.",
      ),
    ).toBeVisible()
    expect(
      screen.queryByLabelText("Titlul articolului"),
    ).not.toBeInTheDocument()
    expect(updateRequests).toBe(0)
  })

  it("keeps archived posts read-only on the direct edit route", async () => {
    asRole()
    server.use(
      http.get(`${api}/blog-posts/${postId}`, () =>
        HttpResponse.json({ ...post, status: "ARCHIVED" }),
      ),
    )

    render(<App router={createTestRouter([`/content/blog/${postId}/edit`])} />)
    expect(
      await screen.findByText("Articolele arhivate sunt doar pentru citire."),
    ).toBeVisible()
    expect(screen.getByLabelText("Titlul articolului")).toBeDisabled()
    expect(screen.getByRole("button", { name: "Salvează" })).toBeDisabled()
  })

  it("publishes drafts and archives posts only after the backend confirms each transition", async () => {
    asRole()
    let published = false
    let archived = false
    let publishCalls = 0
    let archiveCalls = 0
    server.use(
      http.get(`${api}/blog-posts/${postId}`, () =>
        HttpResponse.json({
          ...post,
          status: archived ? "ARCHIVED" : published ? "PUBLISHED" : "DRAFT",
        }),
      ),
      http.get(`${api}/blog-posts/${postId}/attachments`, () =>
        HttpResponse.json(emptyPage()),
      ),
      http.get(`${api}/blog-posts`, () =>
        HttpResponse.json(
          archived
            ? emptyPage()
            : {
                ...emptyPage(),
                content: [post],
                totalElements: 1,
                totalPages: 1,
              },
        ),
      ),
      http.post(`${api}/blog-posts/${postId}/publish`, () => {
        publishCalls += 1
        published = true
        return HttpResponse.json({
          ...post,
          status: "PUBLISHED",
          publishedAt: "2026-05-01T12:00:00Z",
        })
      }),
      http.post(`${api}/blog-posts/${postId}/archive`, () => {
        archiveCalls += 1
        archived = true
        return new HttpResponse(null, { status: 200 })
      }),
    )
    const user = userEvent.setup()
    render(<App router={createTestRouter([`/content/blog/${postId}`])} />)
    await user.click(await screen.findByRole("button", { name: "Publică" }))
    await user.click(await screen.findByRole("button", { name: "Confirmă" }))
    await waitFor(() => expect(publishCalls).toBe(1))
    expect(await screen.findByText("Publicat")).toBeVisible()

    queryClient.setQueryData(blogKeys.list({ page: 0, size: 12 }), {
      content: [post],
      totalElements: 1,
      totalPages: 1,
      number: 0,
      size: 12,
    })
    queryClient.setQueryData(blogKeys.attachmentPage(postId, 0, 25), {
      content: [attachment],
      totalElements: 1,
      totalPages: 1,
      number: 0,
      size: 25,
    })

    await user.click(screen.getByRole("button", { name: "Arhivează" }))
    await user.click(await screen.findByRole("button", { name: "Confirmă" }))
    expect(await screen.findByText("Nu au fost găsite articole")).toBeVisible()
    expect(archiveCalls).toBe(1)
    expect(queryClient.getQueryData(blogKeys.detail(postId))).toBeUndefined()
    expect(
      queryClient.getQueryData(blogKeys.attachmentPage(postId, 0, 25)),
    ).toBeUndefined()
  })

  it("uploads a supported multipart PDF and downloads its content privately", async () => {
    asRole()
    let multipart: FormData | undefined
    const pdfAttachment = {
      ...attachment,
      originalFilename: "new-document.pdf",
      mediaType: "application/pdf",
    }
    const createObjectUrl = vi
      .spyOn(URL, "createObjectURL")
      .mockReturnValue("blob:blog-attachment")
    const revokeObjectUrl = vi
      .spyOn(URL, "revokeObjectURL")
      .mockImplementation(() => undefined)
    vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(
      () => undefined,
    )
    server.use(
      http.get(`${api}/blog-posts/${postId}`, () => HttpResponse.json(post)),
      http.get(`${api}/blog-posts/${postId}/attachments`, () =>
        HttpResponse.json({
          ...emptyPage(),
          content: [pdfAttachment],
          totalElements: 1,
          totalPages: 1,
        }),
      ),
      http.post(
        `${api}/blog-posts/${postId}/attachments`,
        async ({ request }) => {
          multipart = await request.formData()
          return HttpResponse.json(pdfAttachment)
        },
      ),
      http.get(
        `${api}/blog-posts/${postId}/attachments/${attachmentId}/content`,
        ({ request }) => {
          expect(request.headers.get("accept")).toContain("application/pdf")
          return new HttpResponse(new TextEncoder().encode("%PDF-1.7"), {
            headers: {
              "Content-Type": "application/pdf",
              "Content-Disposition": 'attachment; filename="new-document.pdf"',
            },
          })
        },
      ),
    )
    const user = userEvent.setup()
    render(<App router={createTestRouter([`/content/blog/${postId}`])} />)
    const file = new File(
      [new TextEncoder().encode("%PDF-1.7")],
      "new-document.pdf",
      { type: "application/pdf" },
    )
    await user.upload(
      await screen.findByLabelText("Alegeți un fișier atașat"),
      file,
    )
    await user.click(screen.getByRole("button", { name: "Încarcă fișierele" }))
    await waitFor(() => expect(multipart).toBeDefined())
    expect(multipart?.get("file")).toMatchObject({ name: "new-document.pdf" })

    await user.click(
      await screen.findByRole("button", { name: "Descarcă fișierul" }),
    )
    await waitFor(() => expect(createObjectUrl).toHaveBeenCalledOnce())
    await waitFor(() =>
      expect(revokeObjectUrl).toHaveBeenCalledWith("blob:blog-attachment"),
    )
  })
})
