import type { components } from "@/shared/api/generated/schema"
import { httpClient } from "@/shared/api/httpClient"
import { ApiError } from "@/shared/api/normalizeApiError"
import {
  downloadPrivateFile,
  type PrivateFileDownload,
} from "@/shared/api/privateFiles"

export type BlogPost = components["schemas"]["BlogPostResponse"]
export type BlogPostPage = components["schemas"]["PageBlogPostResponse"]
export type SaveBlogPostRequest = components["schemas"]["SaveBlogPostRequest"]
export type BlogPostStatus = NonNullable<BlogPost["status"]>
export type BlogAttachment = components["schemas"]["BlogAttachmentResponse"]
export type BlogAttachmentPage =
  components["schemas"]["PageBlogAttachmentResponse"]
export type EduRole = NonNullable<BlogPost["visibleRoles"]>[number]
export type BlogVisibleRole = Exclude<EduRole, "ADMIN">

export const blogStatuses: readonly BlogPostStatus[] = [
  "DRAFT",
  "PUBLISHED",
  "ARCHIVED",
]

export const blogVisibleRoles: readonly BlogVisibleRole[] = [
  "PSYCHOLOGIST",
  "PSYCHOPEDAGOGUE",
  "SUPPORT_TEACHER",
  "NO_ROLE",
]

export interface BlogListParams {
  status?: BlogPostStatus
  authorId?: string
  publishedFrom?: string
  publishedTo?: string
  page: number
  size: number
}

export const blogApi = {
  async list(params: BlogListParams, signal?: AbortSignal) {
    const { data } = await httpClient.get<BlogPostPage>("/blog-posts", {
      params,
      signal,
    })
    return data
  },

  async get(postId: string, signal?: AbortSignal) {
    const { data } = await httpClient.get<BlogPost>(
      `/blog-posts/${encodeURIComponent(postId)}`,
      { signal },
    )
    return data
  },

  async create(request: SaveBlogPostRequest) {
    const { data } = await httpClient.post<BlogPost>("/blog-posts", request)
    return data
  },

  async update(postId: string, request: SaveBlogPostRequest) {
    const { data } = await httpClient.put<BlogPost>(
      `/blog-posts/${encodeURIComponent(postId)}`,
      request,
    )
    return data
  },

  async publish(postId: string) {
    const { data } = await httpClient.post<BlogPost>(
      `/blog-posts/${encodeURIComponent(postId)}/publish`,
    )
    return data
  },

  async archive(postId: string) {
    await httpClient.post<void>(
      `/blog-posts/${encodeURIComponent(postId)}/archive`,
    )
  },

  async listAttachments(
    postId: string,
    page: number,
    size = 25,
    signal?: AbortSignal,
  ) {
    const { data } = await httpClient.get<BlogAttachmentPage>(
      `/blog-posts/${encodeURIComponent(postId)}/attachments`,
      { params: { page, size }, signal },
    )
    return data
  },

  async listAllAttachments(postId: string, signal?: AbortSignal) {
    const pageSize = 100
    const firstPage = await blogApi.listAttachments(postId, 0, pageSize, signal)
    const remainingPages = Array.from(
      { length: Math.max((firstPage.totalPages ?? 1) - 1, 0) },
      (_, index) => index + 1,
    )
    const pages = await Promise.all(
      remainingPages.map((page) =>
        blogApi.listAttachments(postId, page, pageSize, signal),
      ),
    )
    return [firstPage, ...pages].flatMap((page) => page.content ?? [])
  },

  async uploadAttachment(postId: string, file: File) {
    const form = new FormData()
    form.append("file", file, file.name)
    const { data } = await httpClient.post<BlogAttachment>(
      `/blog-posts/${encodeURIComponent(postId)}/attachments`,
      form,
    )
    return data
  },

  async deleteAttachment(postId: string, attachmentId: string) {
    await httpClient.delete<void>(
      `/blog-posts/${encodeURIComponent(postId)}/attachments/${encodeURIComponent(attachmentId)}`,
    )
  },

  async downloadAttachment(
    postId: string,
    attachment: BlogAttachment,
    signal?: AbortSignal,
  ): Promise<PrivateFileDownload> {
    const supported = ["image/png", "image/jpeg", "application/pdf"] as const
    if (
      !attachment.id ||
      !supported.some((mediaType) => mediaType === attachment.mediaType)
    ) {
      throw new ApiError(undefined, "UNSUPPORTED_ATTACHMENT_TYPE", "unknown")
    }
    return downloadPrivateFile(
      `/blog-posts/${encodeURIComponent(postId)}/attachments/${encodeURIComponent(attachment.id)}/content`,
      signal,
      "image/png, image/jpeg, application/pdf",
      supported,
    )
  },
}
