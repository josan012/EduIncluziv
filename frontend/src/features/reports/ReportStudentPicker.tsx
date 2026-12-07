import { useQueryClient } from "@tanstack/react-query"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { useNavigate } from "react-router"

import type { ReportStudentOption } from "@/features/reports/reportApi"
import {
  reportKeys,
  useReportStudentOptions,
} from "@/features/reports/reportQueries"
import { ApiError } from "@/shared/api/normalizeApiError"
import { formatStudentName } from "@/shared/lib/personName"
import { Button } from "@/shared/ui/button"
import { Input } from "@/shared/ui/input"
import { Label } from "@/shared/ui/label"

export interface SelectedReportStudent {
  id: string
  label: string
}

function labelFor(student: ReportStudentOption) {
  return [
    formatStudentName(student.lastName, student.firstName),
    student.registrationCode,
  ]
    .filter(Boolean)
    .join(" · ")
}

export function ReportStudentPicker({
  selected,
  disabled,
  onChange,
}: {
  selected: SelectedReportStudent[]
  disabled?: boolean
  onChange: (students: SelectedReportStudent[]) => void
}) {
  const { t } = useTranslation("common")
  const navigate = useNavigate()
  const client = useQueryClient()
  const [search, setSearch] = useState("")
  const [query, setQuery] = useState("")
  const options = useReportStudentOptions(query)

  useEffect(() => {
    if (
      !(options.error instanceof ApiError) ||
      options.error.kind !== "forbidden"
    )
      return
    client.removeQueries({ queryKey: reportKeys.all })
    navigate("/forbidden", { replace: true })
  }, [client, navigate, options.error])

  useEffect(() => {
    const timer = window.setTimeout(() => setQuery(search.trim()), 250)
    return () => window.clearTimeout(timer)
  }, [search])

  const results =
    options.data?.pages.flatMap((page) => page.content ?? []) ?? []
  const selectedIds = new Set(selected.map((student) => student.id))
  const atLimit = selected.length >= 100

  return (
    <div className="space-y-2">
      <Label htmlFor="report-student-picker">
        {t("reports.studentSearch")}
      </Label>
      <Input
        id="report-student-picker"
        value={search}
        maxLength={100}
        autoComplete="off"
        disabled={disabled}
        onChange={(event) => setSearch(event.target.value)}
        placeholder={t("reports.studentSearchHint")}
      />
      <p className="text-muted-foreground text-sm" role="status">
        {t("reports.studentSelectionHint", { count: selected.length })}
      </p>
      {selected.length > 0 && (
        <ul
          aria-label={t("reports.selectedStudents")}
          className="flex flex-wrap gap-2"
        >
          {selected.map((student) => (
            <li
              key={student.id}
              className="bg-muted flex max-w-full items-center gap-2 rounded-md px-2 py-1 text-sm"
            >
              <span className="break-all">{student.label}</span>
              <Button
                type="button"
                size="sm"
                variant="ghost"
                disabled={disabled}
                aria-label={t("reports.removeStudent", {
                  student: student.label,
                })}
                onClick={() =>
                  onChange(selected.filter((item) => item.id !== student.id))
                }
              >
                {t("actions.remove")}
              </Button>
            </li>
          ))}
        </ul>
      )}
      {options.isError ? (
        <p role="alert" className="text-destructive text-sm">
          {t("reports.studentSearchError")}
        </p>
      ) : query.length === 0 ? null : options.isPending ||
        options.isFetching ? (
        <p role="status" className="text-muted-foreground text-sm">
          {t("states.loading")}
        </p>
      ) : results.length === 0 ? (
        <p className="text-muted-foreground text-sm">
          {t("reports.noStudents")}
        </p>
      ) : (
        <ul
          aria-label={t("reports.studentResults")}
          className="max-h-44 space-y-1 overflow-y-auto rounded-md border p-1"
        >
          {results.map((student) => {
            const option = {
              id: student.id ?? "",
              label: labelFor(student),
            }
            const alreadySelected = selectedIds.has(option.id)
            return (
              <li key={option.id}>
                <Button
                  type="button"
                  variant="ghost"
                  className="h-auto w-full justify-start text-left whitespace-normal"
                  disabled={
                    disabled || !option.id || alreadySelected || atLimit
                  }
                  onClick={() => onChange([...selected, option])}
                >
                  {option.label}
                </Button>
              </li>
            )
          })}
        </ul>
      )}
      {options.hasNextPage && (
        <Button
          type="button"
          variant="outline"
          size="sm"
          disabled={disabled || options.isFetchingNextPage}
          onClick={() => void options.fetchNextPage()}
        >
          {options.isFetchingNextPage
            ? t("states.loading")
            : t("actions.loadMore")}
        </Button>
      )}
    </div>
  )
}
