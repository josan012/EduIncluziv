import axios, { CanceledError, type GenericAbortSignal } from "axios"

import type { paths } from "@/shared/api/generated/schema"
import { normalizeApiError } from "@/shared/api/normalizeApiError"
import { environment } from "@/shared/config/environment"

type CsrfTokenResponse =
  paths["/api/v1/auth/csrf"]["get"]["responses"][200]["content"]["*/*"]

export const httpClient = axios.create({
  baseURL: environment.apiBaseUrl,
  withCredentials: true,
  // Spring Security returns a masked CSRF token from /auth/csrf. Axios's
  // automatic XSRF handling would overwrite it with the raw cookie value.
  xsrfCookieName: "",
  timeout: 15_000,
  headers: { Accept: "application/json" },
})

const unsafeMethods = new Set(["POST", "PUT", "PATCH", "DELETE"])
let csrfVersion = 0
let csrfRequest: { version: number; promise: Promise<string> } | undefined

async function getCsrfToken(signal?: GenericAbortSignal): Promise<string> {
  const version = csrfVersion
  if (!csrfRequest || csrfRequest.version !== version) {
    const promise = httpClient
      .get<CsrfTokenResponse>("/auth/csrf")
      .then(({ data }) => {
        if (!data.token) throw new Error("CSRF token response was empty")
        return data.token
      })
    csrfRequest = { version, promise }
    void promise
      .finally(() => {
        if (csrfRequest?.promise === promise) csrfRequest = undefined
      })
      .catch(() => undefined)
  }
  const token = await csrfRequest.promise
  if (version !== csrfVersion) return getCsrfToken(signal)
  if (signal?.aborted)
    throw new CanceledError("Request canceled before it was sent")
  return token
}

export function clearCsrfToken(): void {
  csrfVersion += 1
  csrfRequest = undefined
}

function isPublicAuthenticationOperation(method: string, url = ""): boolean {
  if (method.toUpperCase() !== "POST") return false
  return /\/auth\/(sessions(?:\/mfa)?|registrations|password-recovery(?:\/complete)?|email-verification\/(?:resend|complete))\/?(?:\?.*)?$/.test(
    url,
  )
}

httpClient.interceptors.request.use(
  async (config) => {
    const method = (config.method ?? "get").toUpperCase()

    if (unsafeMethods.has(method)) {
      config.headers.set(
        "X-XSRF-TOKEN",
        await getCsrfToken(config.signal ?? undefined),
      )
    }

    return config
  },
  (error: unknown) => Promise.reject(normalizeApiError(error)),
)

httpClient.interceptors.response.use(
  (response) => response,
  (error: unknown) => {
    if (axios.isCancel(error)) return Promise.reject(error)
    const normalized = normalizeApiError(error)
    if (
      normalized.status === 401 &&
      normalized.code !== "MFA_CODE_INVALID" &&
      !(
        axios.isAxiosError(error) &&
        (isPublicAuthenticationOperation(
          error.config?.method ?? "GET",
          error.config?.url,
        ) ||
          error.config?.url?.endsWith("/users/me"))
      )
    ) {
      window.dispatchEvent(new Event("eduincluziv:unauthorized"))
    }
    return Promise.reject(normalized)
  },
)
