import { httpClient } from "@/shared/api/httpClient"
import { ApiError } from "@/shared/api/normalizeApiError"

export interface PrivateFileDownload {
  blob: Blob
  filename?: string
}

/** Sends browser-generated multipart data without setting a boundary manually. */
export async function uploadPrivateFile<TResponse>(
  endpoint: string,
  form: FormData,
  signal?: AbortSignal,
): Promise<TResponse> {
  const { data } = await httpClient.post<TResponse>(endpoint, form, { signal })
  return data
}

/** Downloads a private artifact into memory; callers must release the object URL. */
export async function downloadPrivateFile(
  endpoint: string,
  signal?: AbortSignal,
  accept = "application/pdf, application/octet-stream",
  expectedContentType?: string | readonly string[],
): Promise<PrivateFileDownload> {
  const { data, headers } = await httpClient.get<Blob>(endpoint, {
    signal,
    responseType: "blob",
    headers: { Accept: accept },
  })
  if (expectedContentType) {
    const rawContentType = headers["content-type"]
    const responseContentType =
      typeof rawContentType === "string"
        ? rawContentType.split(";", 1)[0]?.trim().toLowerCase()
        : undefined
    const expectedTypes =
      typeof expectedContentType === "string"
        ? [expectedContentType]
        : expectedContentType
    if (
      !responseContentType ||
      !expectedTypes.some((type) => type.toLowerCase() === responseContentType)
    ) {
      throw new ApiError(undefined, "UNEXPECTED_FILE_CONTENT_TYPE", "unknown")
    }
  }
  return {
    blob: data,
    filename: responseFilename(headers["content-disposition"]),
  }
}

/** Starts a browser download and releases the transient object URL. */
export function savePrivateFile(
  download: PrivateFileDownload,
  fallbackFilename: string,
) {
  const filename = safeFilename(download.filename ?? fallbackFilename)
  const objectUrl = URL.createObjectURL(download.blob)
  const anchor = window.document.createElement("a")
  anchor.href = objectUrl
  anchor.download = filename
  anchor.rel = "noopener"
  anchor.hidden = true
  window.document.body.append(anchor)
  try {
    anchor.click()
  } finally {
    anchor.remove()
    window.setTimeout(() => URL.revokeObjectURL(objectUrl), 0)
  }
}

function responseFilename(contentDisposition?: string): string | undefined {
  if (!contentDisposition) return undefined
  const encoded = contentDisposition.match(/filename\*=UTF-8''([^;]+)/i)?.[1]
  const plain = contentDisposition.match(/filename="?([^";]+)"?/i)?.[1]
  let candidate: string | undefined
  try {
    candidate = encoded ? decodeURIComponent(encoded) : plain
  } catch {
    candidate = plain
  }
  if (!candidate) return undefined
  candidate = replaceUnsafeFilenameCharacters(candidate).trim().slice(0, 255)
  return candidate || undefined
}

function safeFilename(value: string) {
  const filename = replaceUnsafeFilenameCharacters(value).trim().slice(0, 255)
  return filename || "download"
}

function replaceUnsafeFilenameCharacters(value: string) {
  return Array.from(value, (character) => {
    const code = character.charCodeAt(0)
    return character === "/" || character === "\\" || code < 32 || code === 127
      ? "_"
      : character
  }).join("")
}
