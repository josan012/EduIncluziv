import { describe, expect, it } from "vitest"

import {
  fromBackendAppointmentTime,
  isValidInstitutionalLocalTime,
  toBackendLocalDateTime,
  toCalendarAppointmentTime,
} from "@/features/appointments/appointmentTime"

describe("institutional appointment time conversion", () => {
  it("preserves local wall-clock requests without adding a server offset", () => {
    expect(toBackendLocalDateTime("2026-01-15T09:30")).toBe(
      "2026-01-15T09:30:00",
    )
  })

  it("rejects a local time inside the Chisinau daylight-saving gap", () => {
    const transitionCandidates = ["2026-03-29T02:30", "2026-03-29T03:30"]
    const invalidLocalTimes = transitionCandidates.filter(
      (value) => !isValidInstitutionalLocalTime(value),
    )

    expect(invalidLocalTimes).toHaveLength(1)
  })

  it("preserves the wall-clock fields in an offset-bearing backend response", () => {
    expect(fromBackendAppointmentTime("2026-01-15T09:30:00+02:00")).toBe(
      "2026-01-15T09:30",
    )
    expect(toCalendarAppointmentTime("2026-01-15T09:30:00+02:00")).toBe(
      "2026-01-15T09:30:00",
    )
  })

  it("renders offset-bearing appointments on both sides of the spring DST transition", () => {
    expect(fromBackendAppointmentTime("2026-03-29T01:30:00+02:00")).toBe(
      "2026-03-29T01:30",
    )
    expect(fromBackendAppointmentTime("2026-03-29T04:30:00+03:00")).toBe(
      "2026-03-29T04:30",
    )
  })

  it("preserves the local value during the Chisinau autumn overlap", () => {
    expect(isValidInstitutionalLocalTime("2026-10-25T03:30")).toBe(true)
    expect(toBackendLocalDateTime("2026-10-25T03:30")).toBe(
      "2026-10-25T03:30:00",
    )
    expect(fromBackendAppointmentTime("2026-10-25T03:30:00+03:00")).toBe(
      "2026-10-25T03:30",
    )
    expect(toCalendarAppointmentTime("2026-10-25T03:30:00+03:00")).toBe(
      "2026-10-25T03:30:00",
    )
  })
})
