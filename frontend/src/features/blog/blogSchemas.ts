import { z } from "zod"

import { blogStatuses, blogVisibleRoles } from "@/features/blog/blogApi"
import { plainTextToHtml } from "@/features/blog/blogText"

export const blogPostFormSchema = z.object({
  title: z.string().trim().min(1).max(200),
  bodyText: z
    .string()
    .trim()
    .min(1)
    .refine((bodyText) => plainTextToHtml(bodyText).length <= 30_000),
  visibleRoles: z.array(z.enum(blogVisibleRoles)),
})

export const blogListFilterSchema = z.object({
  status: z.union([z.literal(""), z.enum(blogStatuses)]),
  authorId: z.union([z.literal(""), z.uuid()]),
  publishedFrom: z.string(),
  publishedTo: z.string(),
})

export const blogAttachmentUploadSchema = z.object({
  files: z
    .array(
      z.custom<File>(
        (file) => typeof File !== "undefined" && file instanceof File,
      ),
    )
    .optional(),
})

export type BlogPostFormValues = z.infer<typeof blogPostFormSchema>
export type BlogListFilterValues = z.infer<typeof blogListFilterSchema>

export function validateBlogAttachment(file: File): string | undefined {
  if (file.size <= 0 || file.size > 5 * 1024 * 1024) return "size"
  const lowerName = file.name.toLowerCase()
  const isPdf = lowerName.endsWith(".pdf")
  const isPng = lowerName.endsWith(".png")
  const isJpeg = lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg")
  if (!(
    (isPdf && (!file.type || file.type === "application/pdf")) ||
    (isPng && (!file.type || file.type === "image/png")) ||
    (isJpeg && (!file.type || file.type === "image/jpeg"))
  )) {
    return "type"
  }
  return undefined
}
