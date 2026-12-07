import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"

import type { BlogAttachment } from "@/features/blog/blogApi"
import { blogApi } from "@/features/blog/blogApi"

interface BlogAttachmentImageProps {
  postId: string
  attachment: BlogAttachment
  onError: (error: unknown) => void
}

export function BlogAttachmentImage({
  postId,
  attachment,
  onError,
}: BlogAttachmentImageProps) {
  const { t } = useTranslation("common")
  const [objectUrl, setObjectUrl] = useState<string>()
  const [hasError, setHasError] = useState(false)

  useEffect(() => {
    if (!attachment.id) return

    const controller = new AbortController()
    let activeObjectUrl: string | undefined

    void blogApi
      .downloadAttachment(postId, attachment, controller.signal)
      .then(({ blob }) => {
        if (controller.signal.aborted) return
        activeObjectUrl = URL.createObjectURL(blob)
        setObjectUrl(activeObjectUrl)
      })
      .catch((error: unknown) => {
        if (controller.signal.aborted) return
        setHasError(true)
        onError(error)
      })

    return () => {
      controller.abort()
      if (activeObjectUrl) URL.revokeObjectURL(activeObjectUrl)
    }
  }, [attachment, onError, postId])

  if (hasError || !attachment.id) {
    return (
      <p className="text-destructive text-sm" role="alert">
        {t("blog.imageError")}
      </p>
    )
  }

  if (!objectUrl) {
    return (
      <p className="text-muted-foreground text-sm" role="status">
        {t("blog.imageLoading")}
      </p>
    )
  }

  return (
    <img
      className="h-full w-full rounded-md object-contain"
      src={objectUrl}
      alt={attachment.originalFilename ?? t("blog.attachedImage")}
    />
  )
}
