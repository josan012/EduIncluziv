import { ChevronLeft, ChevronRight } from "lucide-react"
import { useState } from "react"
import { useTranslation } from "react-i18next"

import type { BlogAttachment } from "@/features/blog/blogApi"
import { BlogAttachmentImage } from "@/features/blog/BlogAttachmentImage"
import { Button } from "@/shared/ui/button"

interface BlogImageGalleryProps {
  postId: string
  images: BlogAttachment[]
  onError: (error: unknown) => void
}

const imageTileClassName =
  "bg-muted flex size-14 shrink-0 items-center justify-center overflow-hidden rounded-md p-1 sm:size-36 md:size-48 lg:size-64 xl:size-72"

export function BlogImageGallery({
  postId,
  images,
  onError,
}: BlogImageGalleryProps) {
  const { t } = useTranslation("common")
  const [index, setIndex] = useState(0)

  if (images.length === 0) return null

  if (images.length < 3) {
    return (
      <section className="mt-6 space-y-3" aria-labelledby="blog-images-heading">
        <h2 id="blog-images-heading" className="text-lg font-semibold">
          {t("blog.images")}
        </h2>
        <div className="flex flex-wrap justify-center gap-3">
          {images.map((image) => (
            <div key={image.id} className="flex flex-col items-center gap-2">
              <figure className={imageTileClassName}>
                <BlogAttachmentImage
                  postId={postId}
                  attachment={image}
                  onError={onError}
                />
              </figure>
            </div>
          ))}
        </div>
      </section>
    )
  }

  const currentIndex = index % images.length
  const currentImage = images[currentIndex]
  if (!currentImage) return null
  const previousImage =
    images[(currentIndex + images.length - 1) % images.length]
  const nextImage = images[(currentIndex + 1) % images.length]
  if (!previousImage || !nextImage) return null
  const visibleImages = [previousImage, currentImage, nextImage]

  return (
    <section className="mt-6 space-y-3" aria-labelledby="blog-images-heading">
      <h2 id="blog-images-heading" className="text-lg font-semibold">
        {t("blog.images")}
      </h2>
      <div
        className="space-y-3 rounded-md border p-4"
        role="region"
        aria-roledescription={t("blog.carousel")}
        aria-label={t("blog.imageGallery")}
      >
        <div className="flex items-center justify-center gap-2 sm:gap-3">
          <Button
            type="button"
            variant="outline"
            size="icon"
            aria-label={t("blog.previousImage")}
            onClick={() =>
              setIndex((value) => (value + images.length - 1) % images.length)
            }
          >
            <ChevronLeft aria-hidden="true" />
          </Button>
          <div className="flex min-w-0 items-center justify-center gap-2 p-2">
            {visibleImages.map((image, position) => (
              <div
                key={image.id ?? image.originalFilename}
                className="flex flex-col items-center gap-2"
              >
                <figure
                  className={`${imageTileClassName} ${position === 1 ? "ring-primary ring-offset-background ring-2 ring-offset-2" : ""}`}
                >
                  <BlogAttachmentImage
                    postId={postId}
                    attachment={image}
                    onError={onError}
                  />
                </figure>
              </div>
            ))}
          </div>
          <Button
            type="button"
            variant="outline"
            size="icon"
            aria-label={t("blog.nextImage")}
            onClick={() => setIndex((value) => (value + 1) % images.length)}
          >
            <ChevronRight aria-hidden="true" />
          </Button>
        </div>
        <div
          className="flex flex-wrap items-center justify-center gap-1.5"
          role="group"
          aria-label={t("blog.imageIndicators")}
        >
          {images.map((image, dotIndex) => {
            const isCurrent = dotIndex === currentIndex
            return (
              <button
                key={image.id ?? image.originalFilename}
                type="button"
                className="focus-visible:ring-ring flex size-5 items-center justify-center rounded-full focus-visible:ring-2 focus-visible:ring-offset-2 focus-visible:outline-none"
                aria-label={t("blog.showImage", { current: dotIndex + 1 })}
                aria-current={isCurrent ? "true" : undefined}
                onClick={() => setIndex(dotIndex)}
              >
                <span
                  className={`border-primary size-2.5 rounded-full border transition-[background-color,transform] duration-300 ease-out motion-reduce:transition-none ${isCurrent ? "bg-primary scale-125" : "bg-transparent"}`}
                  aria-hidden="true"
                />
              </button>
            )
          })}
        </div>
        <span className="sr-only" aria-live="polite" aria-atomic="true">
          {currentImage.originalFilename}
        </span>
      </div>
    </section>
  )
}
