import { useTranslation } from "react-i18next"

import { FormField } from "@/shared/components/FormField"
import { Input } from "@/shared/ui/input"

const acceptedExtensions = ".pdf,.jpg,.jpeg,.png"

export function PrivateFileUploadField({
  file,
  onFileChange,
  error,
  disabled,
  progress,
}: {
  file?: File
  onFileChange: (file?: File) => void
  error?: string
  disabled?: boolean
  progress?: number
}) {
  const { t } = useTranslation("common")
  const hint = t("documents.allowedFileTypes", { maxMiB: 10 })

  return (
    <div className="space-y-3">
      <FormField
        id="document-file"
        label={t("documents.file")}
        hint={hint}
        error={error}
        required
      >
        <Input
          type="file"
          accept={acceptedExtensions}
          disabled={disabled}
          onChange={(event) => onFileChange(event.currentTarget.files?.[0])}
          aria-label={t("documents.file")}
        />
      </FormField>
      {file && (
        <p className="text-muted-foreground text-sm break-all">
          {file.name} · {formatFileSize(file.size)}
        </p>
      )}
      {progress !== undefined && (
        <div className="space-y-1">
          <progress
            className="accent-primary h-2 w-full"
            max={100}
            value={progress}
            aria-label={t("documents.uploadProgress")}
          />
          <p className="text-muted-foreground text-sm" aria-live="polite">
            {t("documents.uploadPercent", { percent: progress })}
          </p>
        </div>
      )}
    </div>
  )
}

function formatFileSize(bytes: number) {
  if (bytes < 1_048_576) return `${Math.ceil(bytes / 1024)} KiB`
  return `${(bytes / 1_048_576).toFixed(1)} MiB`
}
