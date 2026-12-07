import { zodResolver } from "@hookform/resolvers/zod"
import type { ColumnDef } from "@tanstack/react-table"
import { useMemo, useState } from "react"
import { useForm } from "react-hook-form"
import { useTranslation } from "react-i18next"
import { z } from "zod"

import type { SchoolClass } from "@/features/administration/adminApi"
import {
  useAdminClasses,
  useArchiveClassMutation,
  useSaveClassMutation,
} from "@/features/administration/adminQueries"
import { AdminError } from "@/features/administration/adminShared"
import { PermissionGuard } from "@/features/auth/RouteGuards"
import { ApiError } from "@/shared/api/normalizeApiError"
import { ConfirmationDialog } from "@/shared/components/ConfirmationDialog"
import { DataTable } from "@/shared/components/DataTable"
import { PageContainer } from "@/shared/components/PageContainer"
import { PageHeader } from "@/shared/components/PageHeader"
import { LoadingState } from "@/shared/components/States"
import { Button } from "@/shared/ui/button"
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/shared/ui/dialog"
import { Input } from "@/shared/ui/input"
import { Label } from "@/shared/ui/label"

const classSchema = z.object({
  name: z.string().trim().min(1).max(40),
  academicYear: z.string().trim().min(1).max(20),
})
type ClassValues = z.infer<typeof classSchema>

function ClassEditor({
  item,
  onClose,
}: {
  item?: SchoolClass
  onClose: () => void
}) {
  const { t } = useTranslation("common")
  const save = useSaveClassMutation()
  const form = useForm<ClassValues>({
    resolver: zodResolver(classSchema),
    defaultValues: {
      name: item?.name ?? "",
      academicYear: item?.academicYear ?? "",
    },
  })
  return (
    <form
      onSubmit={form.handleSubmit((input) =>
        save.mutate(
          { id: item?.id, input },
          {
            onSuccess: onClose,
            onError: (error) => {
              if (error instanceof ApiError && error.kind === "validation") {
                for (const field of error.fieldErrors) {
                  if (
                    field.field === "name" ||
                    field.field === "academicYear"
                  ) {
                    form.setError(field.field, {
                      type: "server",
                      message: t("admin.validation"),
                    })
                  }
                }
              }
            },
          },
        ),
      )}
      className="space-y-4"
    >
      <div>
        <Label htmlFor="class-name">{t("admin.className")}</Label>
        <Input
          id="class-name"
          maxLength={40}
          aria-invalid={Boolean(form.formState.errors.name)}
          {...form.register("name")}
        />
        {form.formState.errors.name && (
          <p role="alert" className="text-destructive text-sm">
            {t("admin.validation")}
          </p>
        )}
      </div>
      <div>
        <Label htmlFor="class-year">{t("admin.academicYear")}</Label>
        <Input
          id="class-year"
          maxLength={20}
          aria-invalid={Boolean(form.formState.errors.academicYear)}
          {...form.register("academicYear")}
        />
        {form.formState.errors.academicYear && (
          <p role="alert" className="text-destructive text-sm">
            {t("admin.validation")}
          </p>
        )}
      </div>
      {save.isError && (
        <div role="alert">
          <AdminError error={save.error} />
        </div>
      )}
      <DialogFooter>
        <Button type="button" variant="outline" onClick={onClose}>
          {t("actions.cancel")}
        </Button>
        <Button type="submit" disabled={save.isPending}>
          {t("actions.confirm")}
        </Button>
      </DialogFooter>
    </form>
  )
}

export function ClassAdministrationPage() {
  const { t } = useTranslation("common")
  const [year, setYear] = useState("")
  const [page, setPage] = useState(0)
  const [editor, setEditor] = useState<SchoolClass | "new" | undefined>()
  const result = useAdminClasses({
    academicYear: year.trim() || undefined,
    page,
    size: 100,
  })
  const archive = useArchiveClassMutation()
  const columns = useMemo<ColumnDef<SchoolClass>[]>(
    () => [
      {
        accessorKey: "name",
        header: t("admin.className"),
        enableSorting: false,
      },
      {
        accessorKey: "academicYear",
        header: t("admin.academicYear"),
        enableSorting: false,
      },
      {
        accessorKey: "createdAt",
        header: t("admin.createdAt"),
        enableSorting: false,
      },
    ],
    [t],
  )
  if (result.isPending) return <LoadingState />
  if (result.isError)
    return (
      <AdminError error={result.error} onRetry={() => void result.refetch()} />
    )
  const classes = result.data.content ?? []
  return (
    <PermissionGuard permission="userAdministration">
      <PageContainer>
        <PageHeader
          title={t("admin.classesTitle")}
          description={t("admin.classesDescription")}
          actions={
            <Button onClick={() => setEditor("new")}>
              {t("admin.createClass")}
            </Button>
          }
        />
        <div className="mb-4 max-w-sm">
          <Label htmlFor="class-filter">{t("admin.academicYear")}</Label>
          <Input
            id="class-filter"
            value={year}
            maxLength={20}
            onChange={(event) => {
              setYear(event.target.value)
              setPage(0)
            }}
          />
        </div>
        <DataTable
          columns={columns}
          data={classes}
          rowCount={result.data.totalElements ?? classes.length}
          pagination={{ pageIndex: page, pageSize: 100 }}
          onPaginationChange={(state) => setPage(state.pageIndex)}
          sorting={[]}
          onSortingChange={() => undefined}
          columnFilters={[]}
          onColumnFiltersChange={() => undefined}
          loading={result.isFetching}
          emptyTitle={t("admin.noClasses")}
          renderRowActions={(row) => (
            <div className="flex gap-2">
              <Button
                size="sm"
                variant="outline"
                onClick={() => setEditor(row.original)}
              >
                {t("admin.editClass")}
              </Button>
              <ConfirmationDialog
                trigger={
                  <Button size="sm" variant="destructive">
                    {t("admin.archiveClass")}
                  </Button>
                }
                title={t("admin.archiveClassTitle")}
                description={t("admin.archiveClassDescription")}
                destructive
                onConfirm={() =>
                  row.original.id && archive.mutate(row.original.id)
                }
              />
            </div>
          )}
        />
        {archive.isError && (
          <div role="alert" className="mt-4">
            <AdminError error={archive.error} />
          </div>
        )}
        <Dialog
          open={Boolean(editor)}
          onOpenChange={(open) => !open && setEditor(undefined)}
        >
          <DialogContent>
            <DialogHeader>
              <DialogTitle>
                {editor === "new"
                  ? t("admin.createClass")
                  : t("admin.editClass")}
              </DialogTitle>
              <DialogDescription>
                {t("admin.classFormDescription")}
              </DialogDescription>
            </DialogHeader>
            {editor && (
              <ClassEditor
                item={editor === "new" ? undefined : editor}
                onClose={() => setEditor(undefined)}
              />
            )}
          </DialogContent>
        </Dialog>
      </PageContainer>
    </PermissionGuard>
  )
}
