import { z } from "zod"

const publicEnvironmentSchema = z.object({
  VITE_API_BASE_URL: z
    .string()
    .default("/api/v1")
    .refine((value) => {
      if (value.startsWith("/") && !value.startsWith("//")) return true
      return (
        URL.canParse(value) &&
        ["http:", "https:"].includes(new URL(value).protocol)
      )
    }, "Use an HTTP(S) URL or a same-origin path starting with /")
    .transform((value) => value.replace(/\/$/, "")),
  VITE_INSTITUTIONAL_TIME_ZONE: z
    .string()
    .default("Europe/Chisinau")
    .refine((value) => {
      try {
        new Intl.DateTimeFormat("en", { timeZone: value })
        return true
      } catch {
        return false
      }
    }, "Use a valid IANA time zone"),
})

export function parsePublicEnvironment(source: Record<string, unknown>) {
  const result = publicEnvironmentSchema.safeParse(source)

  if (!result.success) {
    const invalidKeys = result.error.issues
      .map((issue) => issue.path.join("."))
      .join(", ")
    throw new Error(`Invalid public frontend configuration: ${invalidKeys}`)
  }

  return {
    apiBaseUrl: result.data.VITE_API_BASE_URL,
    institutionalTimeZone: result.data.VITE_INSTITUTIONAL_TIME_ZONE,
  } as const
}
