import type { components } from "@/shared/api/generated/schema"
import { httpClient } from "@/shared/api/httpClient"

type AdminDto = components["schemas"]["AdministratorDashboardResponse"]
type ProfessionalDto = components["schemas"]["ProfessionalDashboardResponse"]
const dashboardProfessionalRoles = [
  "PSYCHOLOGIST",
  "PSYCHOPEDAGOGUE",
  "SUPPORT_TEACHER",
] as const
const dashboardRoles = [
  "ADMIN",
  ...dashboardProfessionalRoles,
  "NO_ROLE",
] as const

function isCount(value: unknown): value is number {
  return typeof value === "number" && Number.isSafeInteger(value) && value >= 0
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null && !Array.isArray(value)
}

// The Spring discriminator is `administrator` / `professional`. Current OpenAPI
// generation incorrectly derives Java class names as discriminator literals.
export type DashboardResponse =
  | (Omit<AdminDto, "dashboardType"> & { dashboardType: "administrator" })
  | (Omit<ProfessionalDto, "dashboardType"> & {
      dashboardType: "professional"
    })

function isDashboardResponse(value: unknown): value is DashboardResponse {
  if (!isRecord(value)) return false
  const candidate = value
  if (candidate.dashboardType === "administrator") {
    const accountCounts = candidate.accountsByRole
    return (
      candidate.role === "ADMIN" &&
      isCount(candidate.registeredAccounts) &&
      isCount(candidate.awaitingRoleAssignment) &&
      isCount(candidate.suspendedAccounts) &&
      isRecord(accountCounts) &&
      dashboardRoles.every((role) => isCount(accountCounts[role]))
    )
  }
  if (candidate.dashboardType === "professional") {
    const students = candidate.students
    return (
      dashboardProfessionalRoles.some((role) => candidate.role === role) &&
      isRecord(students) &&
      isCount(students.assignedTotal) &&
      isCount(students.ces) &&
      isCount(students.atRisk) &&
      isCount(students.normal) &&
      Array.isArray(candidate.upcomingAppointments) &&
      candidate.upcomingAppointments.every(isRecord)
    )
  }
  return false
}

export const dashboardApi = {
  async get(signal?: AbortSignal): Promise<DashboardResponse> {
    const { data } = await httpClient.get<unknown>("/dashboard", { signal })
    if (!isDashboardResponse(data)) {
      throw new Error(
        "Dashboard response did not match the Spring API contract",
      )
    }
    return data
  },
}
