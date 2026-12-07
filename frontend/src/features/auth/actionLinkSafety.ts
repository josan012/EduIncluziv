const emailActionPaths = new Set([
  "/account/verify",
  "/verify-email",
  "/account/password-reset",
  "/reset-password",
])

export function readEmailActionToken(
  search: string,
  hash: string,
): string | undefined {
  const fragmentParameters = new URLSearchParams(hash.replace(/^#/, ""))
  const queryParameters = new URLSearchParams(search)
  const value = fragmentParameters.get("token") ?? queryParameters.get("token")
  return value && value.length <= 128 ? value : undefined
}

/** Remove a consumed action token from the visible address bar and history entry. */
export function clearEmailActionToken(
  location: Location,
  history: History,
): void {
  if (!emailActionPaths.has(location.pathname)) return

  const fragmentParameters = new URLSearchParams(
    location.hash.replace(/^#/, ""),
  )
  const queryParameters = new URLSearchParams(location.search)
  const hasToken =
    fragmentParameters.has("token") || queryParameters.has("token")
  if (!hasToken) return

  queryParameters.delete("token")
  const search = queryParameters.size ? `?${queryParameters.toString()}` : ""
  history.replaceState(history.state, "", `${location.pathname}${search}`)
}
