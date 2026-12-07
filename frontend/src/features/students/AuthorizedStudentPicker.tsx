import { useQueryClient } from "@tanstack/react-query"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { useNavigate } from "react-router"

import { assessmentKeys } from "@/features/assessments/assessmentQueries"
import { sessionKeys } from "@/features/sessions/sessionQueries"
import { useAuthorizedStudentOptions } from "@/features/students/studentQueries"
import { studentKeys } from "@/features/students/studentQueries"
import { ApiError } from "@/shared/api/normalizeApiError"
import { formatStudentName } from "@/shared/lib/personName"
import { Button } from "@/shared/ui/button"
import { Input } from "@/shared/ui/input"
import { Label } from "@/shared/ui/label"

export interface StudentOption {
  id: string
  label: string
}

function studentOptionLabel(student: {
  firstName?: string
  lastName?: string
  registrationCode?: string
}) {
  return [
    formatStudentName(student.lastName, student.firstName),
    student.registrationCode,
  ]
    .filter(Boolean)
    .join(" · ")
}

export function AuthorizedStudentPicker({
  selected,
  onChange,
  onForbidden,
  maxSelection = 1,
  assignedOnly = true,
  disabled = false,
  id = "authorized-student-picker",
  ariaDescribedBy,
}: {
  selected: StudentOption[]
  onChange: (students: StudentOption[]) => void
  onForbidden?: () => void
  maxSelection?: number
  assignedOnly?: boolean
  disabled?: boolean
  id?: string
  ariaDescribedBy?: string
}) {
  const { t } = useTranslation("common")
  const navigate = useNavigate()
  const client = useQueryClient()
  const [search, setSearch] = useState("")
  const [query, setQuery] = useState("")
  const options = useAuthorizedStudentOptions(query, assignedOnly)
  const searchLabel = assignedOnly
    ? "records.studentSearch"
    : "records.studentSearchAll"
  const searchHint = assignedOnly
    ? "records.studentSearchHint"
    : "records.studentSearchAllHint"
  const searchError = assignedOnly
    ? "records.studentSearchError"
    : "records.studentSearchAllError"
  const noResults = assignedOnly
    ? "records.noStudentResults"
    : "records.noStudentResultsAll"
  const resultsLabel = assignedOnly
    ? "records.studentResults"
    : "records.studentResultsAll"

  useEffect(() => {
    if (
      !(options.error instanceof ApiError) ||
      options.error.kind !== "forbidden"
    )
      return
    client.removeQueries({ queryKey: assessmentKeys.all })
    client.removeQueries({ queryKey: sessionKeys.all })
    client.removeQueries({ queryKey: studentKeys.all })
    if (onForbidden) onForbidden()
    else navigate("/forbidden", { replace: true })
  }, [client, navigate, onForbidden, options.error])

  useEffect(() => {
    const timer = window.setTimeout(() => setQuery(search.trim()), 250)
    return () => window.clearTimeout(timer)
  }, [search])

  const results =
    options.data?.pages.flatMap((page) => page.content ?? []) ?? []
  const selectableResults = results
  const selectedIds = new Set(selected.map((student) => student.id))
  const atLimit = selected.length >= maxSelection

  return (
    <div className="space-y-2">
      <Label htmlFor={id}>{t(searchLabel)}</Label>
      <Input
        id={id}
        aria-describedby={ariaDescribedBy}
        value={search}
        maxLength={100}
        autoComplete="off"
        disabled={disabled}
        onChange={(event) => setSearch(event.target.value)}
        placeholder={t(searchHint)}
      />
      {selected.length > 0 && (
        <ul
          aria-label={t("records.selectedStudents")}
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
                aria-label={t("records.removeStudent", {
                  student: student.label,
                })}
                disabled={disabled}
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
          {t(searchError)}
        </p>
      ) : query.length === 0 ? (
        <p className="text-muted-foreground text-sm">{t(searchHint)}</p>
      ) : options.isPending || options.isFetching ? (
        <p role="status" className="text-muted-foreground text-sm">
          {t("states.loading")}
        </p>
      ) : selectableResults.length === 0 ? (
        <p className="text-muted-foreground text-sm">{t(noResults)}</p>
      ) : (
        <ul
          aria-label={t(resultsLabel)}
          className="max-h-44 space-y-1 overflow-y-auto rounded-md border p-1"
        >
          {selectableResults.map((student) => {
            const option = {
              id: student.id ?? "",
              label: studentOptionLabel(student),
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
      {options.hasNextPage && !options.isError && (
        <Button
          type="button"
          size="sm"
          variant="link"
          disabled={disabled || options.isFetchingNextPage}
          onClick={() => void options.fetchNextPage()}
        >
          {t(
            options.isFetchingNextPage ? "states.loading" : "actions.loadMore",
          )}
        </Button>
      )}
    </div>
  )
}
