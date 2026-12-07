import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query"

import {
  blogApi,
  type BlogListParams,
  type BlogPost,
} from "@/features/blog/blogApi"

export const blogKeys = {
  all: ["blog"] as const,
  lists: () => [...blogKeys.all, "list"] as const,
  list: (params: BlogListParams) => [...blogKeys.lists(), params] as const,
  details: () => [...blogKeys.all, "detail"] as const,
  detail: (postId: string) => [...blogKeys.details(), postId] as const,
  attachments: (postId: string) =>
    [...blogKeys.all, "attachments", postId] as const,
  attachmentPage: (postId: string, page: number, size: number) =>
    [...blogKeys.attachments(postId), page, size] as const,
  attachmentCatalog: (postId: string) =>
    [...blogKeys.attachments(postId), "catalog"] as const,
}

export function useBlogPosts(params: BlogListParams, enabled = true) {
  return useQuery({
    queryKey: blogKeys.list(params),
    queryFn: ({ signal }) => blogApi.list(params, signal),
    enabled,
    staleTime: 15_000,
  })
}

export function useBlogPost(postId: string, enabled = true) {
  return useQuery({
    queryKey: blogKeys.detail(postId),
    queryFn: ({ signal }) => blogApi.get(postId, signal),
    enabled: Boolean(postId) && enabled,
    staleTime: 15_000,
  })
}

export function useBlogAttachments(
  postId: string,
  page: number,
  size = 25,
  enabled = true,
) {
  return useQuery({
    queryKey: blogKeys.attachmentPage(postId, page, size),
    queryFn: ({ signal }) =>
      blogApi.listAttachments(postId, page, size, signal),
    enabled: Boolean(postId) && enabled,
    staleTime: 15_000,
  })
}

export function useBlogAttachmentCatalog(postId: string, enabled = true) {
  return useQuery({
    queryKey: blogKeys.attachmentCatalog(postId),
    queryFn: ({ signal }) => blogApi.listAllAttachments(postId, signal),
    enabled: Boolean(postId) && enabled,
    staleTime: 15_000,
  })
}

function updatePostCache(
  client: ReturnType<typeof useQueryClient>,
  post: BlogPost,
) {
  if (post.id) client.setQueryData(blogKeys.detail(post.id), post)
  void client.invalidateQueries({ queryKey: blogKeys.lists() })
}

export function useCreateBlogPost() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: blogApi.create,
    onSuccess: (post) => updatePostCache(client, post),
  })
}

export function useUpdateBlogPost() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({
      postId,
      request,
    }: {
      postId: string
      request: Parameters<typeof blogApi.update>[1]
    }) => blogApi.update(postId, request),
    onSuccess: (post) => updatePostCache(client, post),
  })
}

export function usePublishBlogPost() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: blogApi.publish,
    onSuccess: (post) => updatePostCache(client, post),
  })
}

export function useArchiveBlogPost() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: blogApi.archive,
    onSuccess: (_result, postId) => {
      client.removeQueries({ queryKey: blogKeys.detail(postId), exact: true })
      client.removeQueries({ queryKey: blogKeys.attachments(postId) })
      // Archive has no response body, so discard affected list snapshots and
      // fetch the server's authoritative membership and pagination on return.
      client.removeQueries({ queryKey: blogKeys.lists() })
    },
  })
}

export function useUploadBlogAttachment() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({ postId, file }: { postId: string; file: File }) =>
      blogApi.uploadAttachment(postId, file),
    onSuccess: (_attachment, input) =>
      client.invalidateQueries({
        queryKey: blogKeys.attachments(input.postId),
      }),
  })
}

export function useDeleteBlogAttachment() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({
      postId,
      attachmentId,
    }: {
      postId: string
      attachmentId: string
    }) => blogApi.deleteAttachment(postId, attachmentId),
    onSuccess: (_result, input) =>
      client.invalidateQueries({
        queryKey: blogKeys.attachments(input.postId),
      }),
  })
}
