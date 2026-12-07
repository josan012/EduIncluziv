import { z } from "zod"

import { reportPeriods, reportTypes } from "@/features/reports/reportApi"

export const reportCreateSchema = z.object({
  type: z.enum(reportTypes),
  period: z.enum(reportPeriods),
  referenceDate: z.iso.date(),
  studentIds: z.array(z.uuid()).max(100),
})

export type ReportCreateFormValues = z.infer<typeof reportCreateSchema>
