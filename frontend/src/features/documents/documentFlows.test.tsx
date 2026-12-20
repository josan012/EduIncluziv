import { render, screen, waitFor, within } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import type { AxiosProgressEvent } from "axios"
import { http, HttpResponse } from "msw"
import { afterEach, describe, expect, it, vi } from "vitest"

import { App } from "@/app/App"
import { queryClient } from "@/app/queryClient"
import { createTestRouter } from "@/app/router"
import type { DocumentMetadata } from "@/features/documents/documentApi"
import {
  documentApi,
  savePrivateDocument,
} from "@/features/documents/documentApi"
import { PrivateFileUploadField } from "@/features/documents/PrivateFileUploadField"
import { httpClient } from "@/shared/api/httpClient"
import { server } from "@/test/server"

const api = "http://localhost:3000/api/v1"
const studentId = "00000000-0000-4000-8000-000000000031"
const secondStudentId = "00000000-0000-4000-8000-000000000032"
const actorId = "00000000-0000-4000-8000-000000000011"
const documentId = "00000000-0000-4000-8000-000000000041"
const professional = {
  id: actorId,
  email: "fictional.professional@example.invalid",
  displayName: "Fictional Professional",
  role: "PSYCHOLOGIST",
  status: "ACTIVE",
  emailVerifiedAt: "2026-01-01T00:00:00Z",
  mfaEnabled: true,
  createdAt: "2026-01-01T00:00:00Z",
}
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
const documentRecord: DocumentMetadata = {
  id: documentId,
  originalFilename: "document-fictiv.pdf",
  mediaType: "application/pdf",
  fileSize: 2048,
  category: "STUDENT_RECORD",
  studentId,
  uploadedByUserId: actorId,
  status: "QUARANTINED",
  scanStatus: "NOT_SCANNED",
  createdAt: "2026-02-01T10:00:00Z",
}

afterEach(() => {
  queryClient.clear()
  server.resetHandlers()
  vi.restoreAllMocks()
})

function asProfessional() {
  server.use(
    http.get(`${api}/users/me`, () => HttpResponse.json(professional)),
    http.get(`${api}/students`, () =>
      HttpResponse.json({
        content: [assignedStudent],
        totalElements: 1,
        totalPages: 1,
        number: 0,
        size: 25,
      }),
    ),
  )
}

async function selectAssignedStudent(user: ReturnType<typeof userEvent.setup>) {
  await user.type(
    await screen.findByRole("textbox", { name: "Caută elevi atribuiți" }),
    "FICTIONAL",
  )
  await user.click(
    await screen.findByRole("button", { name: /Fictiv.*FICTIONAL-001/ }),
  )
}

describe("private document workflows", () => {
  it("sends only the documented multipart file and query contract and keeps uploads quarantined", async () => {
    asProfessional()
    const listQueries: URLSearchParams[] = []
    let receivedFilename = ""
    let receivedFormFields: string[] = []
    server.use(
      http.get(`${api}/documents/students/${studentId}`, ({ request }) => {
        listQueries.push(new URL(request.url).searchParams)
        return HttpResponse.json({
          content: [documentRecord],
          totalElements: 1,
          totalPages: 1,
          number: Number(new URL(request.url).searchParams.get("page") ?? 0),
          size: 25,
        })
      }),
      http.post(`${api}/documents`, async ({ request }) => {
        const url = new URL(request.url)
        const form = await request.formData()
        receivedFilename = (form.get("file") as File | null)?.name ?? ""
        receivedFormFields = Array.from(form.keys())
        expect(url.searchParams.get("studentId")).toBe(studentId)
        expect(url.searchParams.get("category")).toBe("STUDENT_RECORD")
        return HttpResponse.json(documentRecord, { status: 201 })
      }),
    )
    const user = userEvent.setup({ applyAccept: false })
    render(<App router={createTestRouter(["/documents"])} />)
    await selectAssignedStudent(user)

    const picker = await screen.findByLabelText("Fișier")
    await user.upload(
      picker,
      new File(["fictional PDF bytes"], "document-fictiv.pdf", {
        type: "application/pdf",
      }),
    )
    await user.click(screen.getByRole("button", { name: "Încarcă" }))

    expect(
      await screen.findByText(
        "Încărcarea a fost confirmată. Fișierul este în carantină până când îl eliberezi manual.",
      ),
    ).toBeVisible()
    expect(await screen.findByText("Nescanat")).toBeVisible()
    expect(
      screen.getByText(/aplicația nu scanează fișierele antimalware/i),
    ).toBeVisible()
    expect(
      screen.queryByRole("button", { name: "Descarcă" }),
    ).not.toBeInTheDocument()
    expect(
      screen.queryByRole("button", { name: /scanare|eliberează|release/i }),
    ).not.toBeInTheDocument()
    await waitFor(() => expect(receivedFilename).toBe("document-fictiv.pdf"))
    expect(receivedFormFields).toEqual(["file"])
    await waitFor(() => expect(listQueries.length).toBeGreaterThan(0))
    expect(listQueries.every((params) => params.get("size") === "25")).toBe(
      true,
    )
    expect(
      listQueries.every((params) => params.has("category") === false),
    ).toBe(true)
  })

  it("clears a staged file before changing its associated student", async () => {
    asProfessional()
    const secondStudent = {
      ...assignedStudent,
      id: secondStudentId,
      registrationCode: "FICTIONAL-002",
      firstName: "Elevă",
      lastName: "Fictivă",
    }
    let uploadCount = 0
    server.use(
      http.get(`${api}/students`, () =>
        HttpResponse.json({
          content: [assignedStudent, secondStudent],
          totalElements: 2,
          totalPages: 1,
          number: 0,
          size: 10,
        }),
      ),
      http.get(`${api}/documents/students/${studentId}`, () =>
        HttpResponse.json({
          content: [],
          totalElements: 0,
          totalPages: 0,
          number: 0,
          size: 25,
        }),
      ),
      http.get(`${api}/documents/students/${secondStudentId}`, () =>
        HttpResponse.json({
          content: [],
          totalElements: 0,
          totalPages: 0,
          number: 0,
          size: 25,
        }),
      ),
      http.post(`${api}/documents`, () => {
        uploadCount += 1
        return HttpResponse.json(documentRecord, { status: 201 })
      }),
    )
    const user = userEvent.setup()
    render(<App router={createTestRouter(["/documents"])} />)
    await selectAssignedStudent(user)
    await user.upload(
      await screen.findByLabelText("Fișier"),
      new File(["fictional"], "student-one-private.pdf", {
        type: "application/pdf",
      }),
    )
    expect(screen.getByText("student-one-private.pdf · 1 KiB")).toBeVisible()

    await user.click(
      screen.getByRole("button", {
        name: /Elimină.*FICTIONAL-001/,
      }),
    )
    await user.click(
      await screen.findByRole("button", {
        name: /Fictivă Elevă.*FICTIONAL-002/,
      }),
    )

    expect(
      within(screen.getByRole("list", { name: "Elevi selectați" })).getByText(
        /FICTIONAL-002/,
      ),
    ).toBeVisible()
    expect(
      screen.queryByText("student-one-private.pdf · 1 KiB"),
    ).not.toBeInTheDocument()
    expect(screen.getByLabelText("Fișier")).toHaveProperty("files.length", 0)
    expect(screen.getByRole("button", { name: "Încarcă" })).toBeDisabled()
    expect(uploadCount).toBe(0)
  })

  it("prevents oversized and unsupported files before the server request", async () => {
    asProfessional()
    let uploadCount = 0
    server.use(
      http.get(`${api}/documents/students/${studentId}`, () =>
        HttpResponse.json({
          content: [],
          totalElements: 0,
          totalPages: 0,
          number: 0,
          size: 25,
        }),
      ),
      http.post(`${api}/documents`, () => {
        uploadCount += 1
        return HttpResponse.json(documentRecord, { status: 201 })
      }),
    )
    const user = userEvent.setup({ applyAccept: false })
    render(<App router={createTestRouter(["/documents"])} />)
    await selectAssignedStudent(user)
    const picker = await screen.findByLabelText("Fișier")
    const uploadButton = screen.getByRole("button", { name: "Încarcă" })

    await user.upload(
      picker,
      new File([new Uint8Array(10_485_761)], "too-large.pdf", {
        type: "application/pdf",
      }),
    )
    expect(
      await screen.findByText(
        "Fișierul trebuie să fie nevid și să nu depășească limita locală de 10 MiB; serverul poate impune o limită mai mică.",
      ),
    ).toBeVisible()
    expect(uploadButton).toBeDisabled()

    await user.upload(
      picker,
      new File(["not a supported document"], "unsupported.html", {
        type: "text/html",
      }),
    )
    expect(
      await screen.findByText(/acceptate numai fișiere PDF/i),
    ).toBeVisible()
    expect(uploadButton).toBeDisabled()
    expect(uploadCount).toBe(0)
  })

  it("preserves the selected file after server-side content validation rejects it", async () => {
    asProfessional()
    let uploadCount = 0
    server.use(
      http.get(`${api}/documents/students/${studentId}`, () =>
        HttpResponse.json({
          content: [],
          totalElements: 0,
          totalPages: 0,
          number: 0,
          size: 25,
        }),
      ),
      http.post(`${api}/documents`, () => {
        uploadCount += 1
        return HttpResponse.json(
          {
            type: "about:blank",
            title: "Invalid file",
            status: 400,
            code: "DOCUMENT_CONTENT_MISMATCH",
          },
          {
            status: 400,
            headers: { "Content-Type": "application/problem+json" },
          },
        )
      }),
    )
    const user = userEvent.setup()
    render(<App router={createTestRouter(["/documents"])} />)
    await selectAssignedStudent(user)
    await user.upload(
      await screen.findByLabelText("Fișier"),
      new File(["not actually a PDF"], "fictional.pdf", {
        type: "application/pdf",
      }),
    )
    await user.click(screen.getByRole("button", { name: "Încarcă" }))

    expect(await screen.findByText(/conținut potrivite/i)).toBeVisible()
    expect(screen.getByText("fictional.pdf · 1 KiB")).toBeVisible()
    expect(screen.getByRole("button", { name: "Încarcă" })).toBeEnabled()
    expect(uploadCount).toBe(1)
  })

  it("downloads only clean available documents and uses a transient object URL", async () => {
    const createObjectUrl = vi
      .spyOn(URL, "createObjectURL")
      .mockReturnValue("blob:temporary-document")
    const revokeObjectUrl = vi
      .spyOn(URL, "revokeObjectURL")
      .mockImplementation(() => undefined)
    const click = vi
      .spyOn(HTMLAnchorElement.prototype, "click")
      .mockImplementation(() => undefined)
    const anchor = document.createElement("a")
    document.body.append(anchor)
    savePrivateDocument(
      {
        blob: new Blob(["fictional"], { type: "application/pdf" }),
        filename: "../safe.pdf",
      },
      "fallback.pdf",
    )
    expect(createObjectUrl).toHaveBeenCalledOnce()
    expect(click).toHaveBeenCalledOnce()
    expect(revokeObjectUrl).not.toHaveBeenCalled()
    await waitFor(() =>
      expect(revokeObjectUrl).toHaveBeenCalledWith("blob:temporary-document"),
    )
    anchor.remove()
  })

  it("requests an authorized binary only when metadata is AVAILABLE and CLEAN", async () => {
    asProfessional()
    const createObjectUrl = vi
      .spyOn(URL, "createObjectURL")
      .mockReturnValue("blob:private-file")
    const revokeObjectUrl = vi
      .spyOn(URL, "revokeObjectURL")
      .mockImplementation(() => undefined)
    let contentRequest = 0
    let filename = ""
    vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(function (
      this: HTMLAnchorElement,
    ) {
      filename = this.download
    })
    server.use(
      http.get(`${api}/documents/students/${studentId}`, () =>
        HttpResponse.json({
          content: [
            { ...documentRecord, status: "AVAILABLE", scanStatus: "CLEAN" },
          ],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 25,
        }),
      ),
      http.get(`${api}/documents/${documentId}/content`, ({ request }) => {
        contentRequest += 1
        expect(request.headers.get("accept")).toContain("application/pdf")
        return new HttpResponse(new Blob(["fictional pdf"]), {
          headers: {
            "Content-Type": "application/pdf",
            "Content-Disposition": 'attachment; filename="safe.pdf"',
          },
        })
      }),
    )
    const user = userEvent.setup()
    render(<App router={createTestRouter(["/documents"])} />)
    await selectAssignedStudent(user)
    await user.click(await screen.findByRole("button", { name: "Descarcă" }))

    await waitFor(() => expect(contentRequest).toBe(1))
    await waitFor(() =>
      expect(revokeObjectUrl).toHaveBeenCalledWith("blob:private-file"),
    )
    expect(createObjectUrl).toHaveBeenCalledOnce()
    expect(filename).toBe("safe.pdf")
    expect(
      queryClient
        .getQueryCache()
        .getAll()
        .some((query) => query.state.data instanceof Blob),
    ).toBe(false)
  })

  it("does not create a file URL when the backend denies a download", async () => {
    asProfessional()
    const createObjectUrl = vi.spyOn(URL, "createObjectURL")
    server.use(
      http.get(`${api}/documents/students/${studentId}`, () =>
        HttpResponse.json({
          content: [
            { ...documentRecord, status: "AVAILABLE", scanStatus: "CLEAN" },
          ],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 25,
        }),
      ),
      http.get(`${api}/documents/${documentId}/content`, () =>
        HttpResponse.json(
          {
            type: "about:blank",
            title: "Forbidden",
            status: 403,
            code: "FORBIDDEN",
          },
          {
            status: 403,
            headers: { "Content-Type": "application/problem+json" },
          },
        ),
      ),
    )
    const user = userEvent.setup()
    render(<App router={createTestRouter(["/documents"])} />)
    await selectAssignedStudent(user)
    await user.click(await screen.findByRole("button", { name: "Descarcă" }))

    expect(await screen.findByText("Acces interzis")).toBeVisible()
    expect(createObjectUrl).not.toHaveBeenCalled()
    await waitFor(() => {
      expect(
        queryClient
          .getQueryCache()
          .findAll({ queryKey: ["documents"] })
          .map((query) => query.queryKey),
      ).toEqual([])
    })
  })

  it("renders upload progress with a labelled native progress indicator", () => {
    render(
      <PrivateFileUploadField onFileChange={() => undefined} progress={43} />,
    )
    expect(
      screen.getByRole("progressbar", { name: "Progresul încărcării" }),
    ).toHaveAttribute("value", "43")
    expect(screen.getByText("Încărcat 43%")).toBeVisible()
  })

  it("maps Axios upload byte progress from the request into the progress callback", async () => {
    const post = vi
      .spyOn(httpClient, "post")
      .mockResolvedValue({ data: documentRecord } as never)
    const progress: { loaded: number; total?: number; percent?: number }[] = []
    const file = new File(["fictional"], "document-fictiv.pdf", {
      type: "application/pdf",
    })

    await documentApi.upload(studentId, "STUDENT_RECORD", file, {
      onProgress: (event) => progress.push(event),
    })

    const config = post.mock.calls[0]?.[2]
    expect(config?.params).toEqual({
      studentId,
      category: "STUDENT_RECORD",
    })
    const form = post.mock.calls[0]?.[1]
    expect(form).toBeInstanceOf(FormData)
    expect(Array.from((form as FormData).keys())).toEqual(["file"])
    config?.onUploadProgress?.({
      loaded: 768,
      total: 1024,
      progress: 0.75,
      bytes: 768,
      rate: 768,
      estimated: 1,
      upload: true,
      download: false,
      event: new ProgressEvent("progress"),
      lengthComputable: true,
    } satisfies AxiosProgressEvent)
    expect(progress).toEqual([{ loaded: 768, total: 1024, percent: 75 }])
  })

  it("cancels an in-flight upload and retains the selected file for retry", async () => {
    asProfessional()
    let requestAborted = false
    server.use(
      http.get(`${api}/documents/students/${studentId}`, () =>
        HttpResponse.json({
          content: [],
          totalElements: 0,
          totalPages: 0,
          number: 0,
          size: 25,
        }),
      ),
      http.post(`${api}/documents`, async ({ request }) => {
        await new Promise<void>((resolve) => {
          if (request.signal.aborted) {
            requestAborted = true
            resolve()
            return
          }
          request.signal.addEventListener(
            "abort",
            () => {
              requestAborted = true
              resolve()
            },
            { once: true },
          )
        })
        return HttpResponse.json(documentRecord, { status: 201 })
      }),
    )
    const user = userEvent.setup()
    render(<App router={createTestRouter(["/documents"])} />)
    await selectAssignedStudent(user)
    await user.upload(
      await screen.findByLabelText("Fișier"),
      new File(["fictional"], "document-fictiv.pdf", {
        type: "application/pdf",
      }),
    )
    await user.click(screen.getByRole("button", { name: "Încarcă" }))
    await user.click(
      await screen.findByRole("button", { name: "Oprește încărcarea" }),
    )

    expect(
      await screen.findByText(/încărcarea a fost întreruptă/i),
    ).toBeVisible()
    expect(requestAborted).toBe(true)
    expect(screen.getByText("document-fictiv.pdf · 1 KiB")).toBeVisible()
    expect(screen.getByRole("button", { name: "Încarcă" })).toBeEnabled()
  })

  it("does not show archive controls for another uploader and never downloads quarantined records", async () => {
    asProfessional()
    server.use(
      http.get(`${api}/documents/students/${studentId}`, () =>
        HttpResponse.json({
          content: [
            {
              ...documentRecord,
              uploadedByUserId: "00000000-0000-4000-8000-000000000099",
            },
          ],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 25,
        }),
      ),
    )
    const user = userEvent.setup()
    render(<App router={createTestRouter(["/documents"])} />)
    await selectAssignedStudent(user)
    expect(await screen.findByText("document-fictiv.pdf")).toBeVisible()
    expect(
      screen.queryByRole("button", { name: "Arhivează" }),
    ).not.toBeInTheDocument()
    expect(
      screen.queryByRole("button", { name: "Descarcă" }),
    ).not.toBeInTheDocument()
    expect(
      within(screen.getByRole("table")).getByText("În carantină"),
    ).toBeVisible()
  })

  it("shows scan rejection independently from lifecycle and keeps the binary unavailable", async () => {
    asProfessional()
    server.use(
      http.get(`${api}/documents/students/${studentId}`, () =>
        HttpResponse.json({
          content: [
            { ...documentRecord, status: "AVAILABLE", scanStatus: "REJECTED" },
          ],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 25,
        }),
      ),
    )
    const user = userEvent.setup()
    render(<App router={createTestRouter(["/documents"])} />)
    await selectAssignedStudent(user)

    const row = await screen.findByRole("row", { name: /document-fictiv\.pdf/ })
    expect(within(row).getByText("Disponibil")).toBeVisible()
    expect(within(row).getByText("Respins la scanare")).toBeVisible()
    expect(
      within(row).queryByRole("button", { name: "Descarcă" }),
    ).not.toBeInTheDocument()
  })

  it("shows a recoverable listing error and retries the bounded metadata request", async () => {
    asProfessional()
    let requests = 0
    let allowSuccess = false
    server.use(
      http.get(`${api}/documents/students/${studentId}`, () => {
        requests += 1
        return !allowSuccess
          ? HttpResponse.json(
              { title: "Unavailable", status: 503, detail: "private failure" },
              { status: 503 },
            )
          : HttpResponse.json({
              content: [],
              totalElements: 0,
              totalPages: 0,
              number: 0,
              size: 25,
            })
      }),
    )
    const user = userEvent.setup()
    render(<App router={createTestRouter(["/documents"])} />)
    await selectAssignedStudent(user)
    await waitFor(() => expect(requests).toBeGreaterThanOrEqual(2), {
      timeout: 5_000,
    })

    expect(
      await screen.findByText(
        "Documentele nu au putut fi încărcate.",
        {},
        { timeout: 4_000 },
      ),
    ).toBeVisible()
    expect(screen.queryByText("private failure")).not.toBeInTheDocument()
    allowSuccess = true
    await user.click(screen.getByRole("button", { name: "Încearcă din nou" }))
    expect(
      await screen.findByText("Nu există documente pentru elevul selectat."),
    ).toBeVisible()
    expect(requests).toBeGreaterThan(2)
  })

  it("archives an uploader-owned available or quarantined record only after confirmation", async () => {
    asProfessional()
    let archived = false
    let archiveRequests = 0
    server.use(
      http.get(`${api}/documents/students/${studentId}`, () =>
        HttpResponse.json({
          content: archived ? [] : [documentRecord],
          totalElements: archived ? 0 : 1,
          totalPages: archived ? 0 : 1,
          number: 0,
          size: 25,
        }),
      ),
      http.post(`${api}/documents/${documentId}/archive`, () => {
        archiveRequests += 1
        archived = true
        return new HttpResponse(null, { status: 204 })
      }),
    )
    const user = userEvent.setup()
    render(<App router={createTestRouter(["/documents"])} />)
    await selectAssignedStudent(user)
    expect(await screen.findByText("document-fictiv.pdf")).toBeVisible()
    await user.click(screen.getByRole("button", { name: "Arhivează" }))
    expect(screen.getByRole("alertdialog")).toBeVisible()
    expect(archiveRequests).toBe(0)
    await user.click(screen.getByRole("button", { name: "Confirmă" }))
    await waitFor(() => expect(archiveRequests).toBe(1))
    expect(
      await screen.findByText("Nu există documente pentru elevul selectat."),
    ).toBeVisible()
  })
})
