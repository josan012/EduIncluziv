import { z } from "zod"

import {
  regulationCategories,
  regulationVisibleRoles,
} from "@/features/regulations/regulationApi"

export const regulationFormSchema = z
  .object({
    title: z.string().trim().min(1).max(200),
    description: z.string().trim().min(1).max(2_000),
    category: z.enum(regulationCategories),
    effectiveFrom: z.union([z.literal(""), z.iso.date()]),
    effectiveTo: z.union([z.literal(""), z.iso.date()]),
    visibleRoles: z.array(z.enum(regulationVisibleRoles)),
  })
  .refine(
    ({ effectiveFrom, effectiveTo }) =>
      !effectiveFrom || !effectiveTo || effectiveTo >= effectiveFrom,
    { path: ["effectiveTo"], message: "invalidDateRange" },
  )

export type RegulationFormValues = z.infer<typeof regulationFormSchema>

export function validateRegulationFile(file: File): string | undefined {
  if (file.size <= 0 || file.size > 10 * 1024 * 1024) return "size"
  const hasPdfName = file.name.toLowerCase().endsWith(".pdf")
  if (!hasPdfName || (file.type && file.type !== "application/pdf")) {
    return "type"
  }
  return undefined
}
