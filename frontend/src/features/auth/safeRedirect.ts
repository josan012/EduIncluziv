/** Accept only same-origin absolute paths; never forward credentials or origins. */
export function safeInternalPath(value: unknown, origin: string): string {
  if (
    typeof value !== "string" ||
    !value.startsWith("/") ||
    value.startsWith("//")
  )
    return "/"

  try {
    const parsed = new URL(value, origin)
    if (parsed.origin !== origin) return "/"
    return parsed.pathname
  } catch {
    return "/"
  }
}
