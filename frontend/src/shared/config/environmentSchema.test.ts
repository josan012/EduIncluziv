import { describe, expect, it } from "vitest"

import { parsePublicEnvironment } from "@/shared/config/environmentSchema"

describe("public environment configuration", () => {
  it("defaults the API base path and strips a trailing slash", () => {
    expect(parsePublicEnvironment({ VITE_API_BASE_URL: "/api/v1/" })).toEqual({
      apiBaseUrl: "/api/v1",
      institutionalTimeZone: "Europe/Chisinau",
    })
  })

  it("accepts and validates the public institutional time zone", () => {
    expect(
      parsePublicEnvironment({
        VITE_INSTITUTIONAL_TIME_ZONE: "Europe/Bucharest",
      }).institutionalTimeZone,
    ).toBe("Europe/Bucharest")
    expect(() =>
      parsePublicEnvironment({ VITE_INSTITUTIONAL_TIME_ZONE: "Not/AZone" }),
    ).toThrow("VITE_INSTITUTIONAL_TIME_ZONE")
  })

  it("rejects protocol-relative and non-HTTP API origins", () => {
    expect(() =>
      parsePublicEnvironment({ VITE_API_BASE_URL: "//external.invalid/api" }),
    ).toThrow("Invalid public frontend configuration: VITE_API_BASE_URL")
    expect(() =>
      parsePublicEnvironment({ VITE_API_BASE_URL: "javascript:alert(1)" }),
    ).toThrow("Invalid public frontend configuration: VITE_API_BASE_URL")
  })
})
