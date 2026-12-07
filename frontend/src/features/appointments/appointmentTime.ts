import { DateTime } from "luxon"

import { environment } from "@/shared/config/environment"

export const INSTITUTIONAL_ZONE = environment.institutionalTimeZone

export function isValidInstitutionalLocalTime(value: string): boolean {
  const parsed = DateTime.fromISO(value, { zone: INSTITUTIONAL_ZONE })
  if (!parsed.isValid) return false
  const format =
    value.length === 16 ? "yyyy-MM-dd'T'HH:mm" : "yyyy-MM-dd'T'HH:mm:ss"
  return parsed.toFormat(format) === value
}

/** Spring receives LocalDateTime; preserve the wall-clock value without an offset. */
export function toBackendLocalDateTime(value: string): string {
  return value.length === 16 ? `${value}:00` : value
}

export function fromBackendAppointmentTime(value?: string): string {
  if (!value) return ""
  const parsed = DateTime.fromISO(value, { setZone: true })
  return parsed.isValid ? parsed.toFormat("yyyy-MM-dd'T'HH:mm") : ""
}

/**
 * Appointment responses already carry the backend's resolved offset. Keep
 * their local fields when handing them to FullCalendar so a different client
 * tzdb version cannot shift an overlap time by an hour.
 */
export function toCalendarAppointmentTime(value?: string): string | undefined {
  if (!value) return undefined
  const parsed = DateTime.fromISO(value, { setZone: true })
  return parsed.isValid ? parsed.toFormat("yyyy-MM-dd'T'HH:mm:ss") : undefined
}
