import axios from "axios"

export interface ApiFieldError {
  field: string
  code: string
}

export class ApiError extends Error {
  readonly kind:
    | "unauthenticated"
    | "forbidden"
    | "notFound"
    | "validation"
    | "conflict"
    | "rateLimited"
    | "unavailable"
    | "network"
    | "unknown"

  constructor(
    readonly status?: number,
    readonly code?: string,
    kind?: ApiError["kind"],
    readonly fieldErrors: readonly ApiFieldError[] = [],
  ) {
    super("API request failed")
    this.name = "ApiError"
    this.kind = kind ?? kindFor(status)
  }
}

function kindFor(status?: number): ApiError["kind"] {
  if (status === 401) return "unauthenticated"
  if (status === 403) return "forbidden"
  if (status === 404) return "notFound"
  if (status === 400 || status === 422) return "validation"
  if (status === 409) return "conflict"
  if (status === 429) return "rateLimited"
  if (status === 503 || (status !== undefined && status >= 500))
    return "unavailable"
  return status ? "unknown" : "network"
}

function safeProblemCode(data: unknown): string | undefined {
  if (typeof data !== "object" || data === null || !("code" in data))
    return undefined

  const code = Reflect.get(data, "code")
  return typeof code === "string" && /^[A-Z0-9_]{1,64}$/.test(code)
    ? code
    : undefined
}

function safeFieldErrors(data: unknown): ApiFieldError[] {
  if (typeof data !== "object" || data === null || !("fieldErrors" in data))
    return []
  const value = Reflect.get(data, "fieldErrors")
  if (!Array.isArray(value)) return []
  return value.flatMap((item): ApiFieldError[] => {
    if (typeof item !== "object" || item === null) return []
    const field = Reflect.get(item, "field")
    const code = Reflect.get(item, "code")
    if (
      typeof field !== "string" ||
      !/^[A-Za-z][A-Za-z0-9]{0,63}$/.test(field) ||
      typeof code !== "string" ||
      !/^[A-Za-z][A-Za-z0-9_]{0,63}$/.test(code)
    )
      return []
    return [{ field, code }]
  })
}

export function normalizeApiError(error: unknown): ApiError {
  if (error instanceof ApiError) return error
  if (!axios.isAxiosError(error))
    return new ApiError(undefined, undefined, "unknown")

  const status = error.response?.status
  return new ApiError(
    status,
    safeProblemCode(error.response?.data),
    undefined,
    safeFieldErrors(error.response?.data),
  )
}
