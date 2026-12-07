import { zodResolver } from "@hookform/resolvers/zod"
import { useState } from "react"
import { useForm } from "react-hook-form"
import { useTranslation } from "react-i18next"
import { z } from "zod"

import type {
  Objective,
  ObjectiveKind,
} from "@/features/education-plans/educationPlanApi"
import {
  useCreateObjectiveMutation,
  useUpdateObjectiveMutation,
} from "@/features/education-plans/educationPlanQueries"
import { ApiError } from "@/shared/api/normalizeApiError"
import { FormField } from "@/shared/components/FormField"
import { Button } from "@/shared/ui/button"
import { DialogFooter } from "@/shared/ui/dialog"
import { Input } from "@/shared/ui/input"
import { Textarea } from "@/shared/ui/textarea"

const objectiveSchema = z.object({
  kind: z.enum(["GROUP", "INDIVIDUAL"]),
  title: z.string().trim().min(1).max(200),
  description: z.string().max(10_000).optional(),
  displayOrder: z.string().regex(/^\d+$/),
  dueDate: z.string().optional(),
})

type ObjectiveValues = z.infer<typeof objectiveSchema>

export function ObjectiveEditor({
  planId,
  objective,
  parentId,
  kind,
  onClose,
  onForbidden,
  onNotFound,
}: {
  planId: string
  objective?: Objective
  parentId?: string
  kind?: ObjectiveKind
  onClose: () => void
  onForbidden: () => void
  onNotFound: () => void
}) {
  const { t } = useTranslation("common")
  const create = useCreateObjectiveMutation()
  const update = useUpdateObjectiveMutation()
  const [requestError, setRequestError] = useState<string>()
  const form = useForm<ObjectiveValues>({
    resolver: zodResolver(objectiveSchema),
    defaultValues: {
      kind: objective?.kind ?? kind ?? "INDIVIDUAL",
      title: objective?.title ?? "",
      description: objective?.description ?? "",
      displayOrder: String(objective?.displayOrder ?? 0),
      dueDate: objective?.dueDate ?? "",
    },
  })

  const submit = form.handleSubmit((values) => {
    setRequestError(undefined)
    const displayOrder = Number(values.displayOrder)
    if (objective?.id) {
      if (objective.version == null) {
        setRequestError(t("educationPlans.missingVersion"))
        return
      }
      update.mutate(
        {
          planId,
          id: objective.id,
          input: {
            title: values.title,
            description: values.description || undefined,
            displayOrder,
            dueDate: values.dueDate || undefined,
            version: objective.version,
          },
        },
        { onSuccess: onClose, onError: showError },
      )
      return
    }
    create.mutate(
      {
        planId,
        input: {
          parentObjectiveId: parentId,
          kind: values.kind,
          title: values.title,
          description: values.description || undefined,
          displayOrder,
          dueDate: values.dueDate || undefined,
        },
      },
      { onSuccess: onClose, onError: showError },
    )
  })

  function showError(error: unknown) {
    if (!(error instanceof ApiError)) {
      setRequestError(t("educationPlans.networkError"))
      return
    }
    if (error.kind === "conflict") {
      setRequestError(
        error.code === "CONCURRENT_UPDATE"
          ? t("educationPlans.staleVersion")
          : t("educationPlans.objectiveConflict"),
      )
      return
    }
    if (error.kind === "forbidden") {
      onForbidden()
      return
    }
    if (error.kind === "notFound") {
      onNotFound()
      return
    }
    setRequestError(
      error.kind === "validation"
        ? t("educationPlans.objectiveValidationError")
        : t("educationPlans.saveError"),
    )
  }

  const saving = create.isPending || update.isPending
  const invalid = form.formState.errors

  return (
    <form onSubmit={submit} className="space-y-4" noValidate>
      {!objective && (
        <FormField
          id="objective-kind"
          label={t("educationPlans.objectiveKind")}
          required
        >
          <select
            id="objective-kind"
            className={selectClass}
            {...form.register("kind")}
          >
            <option value="GROUP">
              {t("educationPlans.objectiveKinds.GROUP")}
            </option>
            <option value="INDIVIDUAL">
              {t("educationPlans.objectiveKinds.INDIVIDUAL")}
            </option>
          </select>
        </FormField>
      )}
      <FormField
        id="objective-title"
        label={t("educationPlans.objectiveTitle")}
        error={invalid.title ? t("educationPlans.invalidField") : undefined}
        required
      >
        <Input
          id="objective-title"
          maxLength={200}
          aria-invalid={Boolean(invalid.title)}
          {...form.register("title")}
        />
      </FormField>
      <FormField
        id="objective-description"
        label={t("educationPlans.objectiveDescription")}
        error={
          invalid.description ? t("educationPlans.invalidField") : undefined
        }
      >
        <Textarea
          id="objective-description"
          maxLength={10_000}
          rows={4}
          aria-invalid={Boolean(invalid.description)}
          {...form.register("description")}
        />
      </FormField>
      <div className="grid gap-4 sm:grid-cols-2">
        <FormField
          id="objective-order"
          label={t("educationPlans.displayOrder")}
          error={
            invalid.displayOrder ? t("educationPlans.invalidField") : undefined
          }
          required
        >
          <Input
            id="objective-order"
            type="number"
            min={0}
            step={1}
            aria-invalid={Boolean(invalid.displayOrder)}
            {...form.register("displayOrder")}
          />
        </FormField>
        <FormField
          id="objective-due-date"
          label={t("educationPlans.dueDate")}
          error={invalid.dueDate ? t("educationPlans.invalidField") : undefined}
        >
          <Input
            id="objective-due-date"
            type="date"
            aria-invalid={Boolean(invalid.dueDate)}
            {...form.register("dueDate")}
          />
        </FormField>
      </div>
      {requestError && (
        <p role="alert" className="text-destructive text-sm">
          {requestError}
        </p>
      )}
      <DialogFooter>
        <Button
          type="button"
          variant="outline"
          onClick={onClose}
          disabled={saving}
        >
          {t("actions.cancel")}
        </Button>
        <Button type="submit" disabled={saving}>
          {saving ? t("states.loading") : t("actions.save")}
        </Button>
      </DialogFooter>
    </form>
  )
}

const selectClass =
  "border-input bg-background ring-offset-background focus-visible:ring-ring h-10 w-full rounded-md border px-3 text-sm focus-visible:ring-2 focus-visible:ring-offset-2 focus-visible:outline-none"
