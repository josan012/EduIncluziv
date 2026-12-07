import { useQuery } from "@tanstack/react-query"
import { useState } from "react"
import { useTranslation } from "react-i18next"
import { z } from "zod"

import { adminApi } from "@/features/administration/adminApi"
import {
  adminKeys,
  useAssignSpecialistMutation,
  useRevokeAssignmentMutation,
  useStudentAssignments,
} from "@/features/administration/adminQueries"
import { AdminError } from "@/features/administration/adminShared"
import { PermissionGuard } from "@/features/auth/RouteGuards"
import { ConfirmationDialog } from "@/shared/components/ConfirmationDialog"
import { PageContainer } from "@/shared/components/PageContainer"
import { PageHeader } from "@/shared/components/PageHeader"
import { EmptyState, LoadingState } from "@/shared/components/States"
import { Button } from "@/shared/ui/button"
import { Card, CardContent } from "@/shared/ui/card"
import { Input } from "@/shared/ui/input"
import { Label } from "@/shared/ui/label"
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/shared/ui/select"

export function AssignmentAdministrationPage() {
  const { t } = useTranslation("common")
  const [studentId, setStudentId] = useState("")
  const [lookupId, setLookupId] = useState("")
  const [specialistQuery, setSpecialistQuery] = useState("")
  const assignments = useStudentAssignments(lookupId || undefined)
  const users = useQuery({
    queryKey: adminKeys.userList({
      query: specialistQuery.trim() || undefined,
      page: 0,
      size: 100,
    }),
    queryFn: ({ signal }) =>
      adminApi.users(
        { query: specialistQuery.trim() || undefined, page: 0, size: 100 },
        signal,
      ),
    enabled: Boolean(lookupId),
  })
  const [specialistId, setSpecialistId] = useState("")
  const assign = useAssignSpecialistMutation(lookupId)
  const revoke = useRevokeAssignmentMutation(lookupId)
  const specialists = (users.data?.content ?? []).filter(
    (user) =>
      user.status === "ACTIVE" &&
      ["PSYCHOLOGIST", "PSYCHOPEDAGOGUE", "SUPPORT_TEACHER"].includes(
        user.role ?? "",
      ),
  )
  return (
    <PermissionGuard permission="userAdministration">
      <PageContainer>
        <PageHeader
          title={t("admin.assignmentsTitle")}
          description={t("admin.assignmentsDescription")}
        />
        <Card>
          <CardContent className="grid gap-3 p-4 sm:grid-cols-[1fr_auto]">
            <div>
              <Label htmlFor="student-reference">
                {t("admin.studentReference")}
              </Label>
              <Input
                id="student-reference"
                value={studentId}
                onChange={(event) => {
                  setStudentId(event.target.value)
                  setLookupId("")
                  setSpecialistId("")
                }}
                placeholder={t("admin.studentReferenceHint")}
                autoComplete="off"
              />
            </div>
            <Button
              className="self-end"
              disabled={!z.string().uuid().safeParse(studentId.trim()).success}
              onClick={() => {
                setLookupId(studentId.trim())
                setSpecialistId("")
              }}
            >
              {t("admin.loadAssignments")}
            </Button>
          </CardContent>
        </Card>
        <p className="text-muted-foreground my-3 text-sm">
          {t("admin.assignmentPrivacyNote")}
        </p>
        {lookupId && (
          <>
            <p className="text-muted-foreground text-sm" aria-live="polite">
              {t("admin.loadedStudentReference", { reference: lookupId })}
            </p>
            {assignments.isPending && <LoadingState />}
            {assignments.isError && (
              <AdminError
                error={assignments.error}
                onRetry={() => void assignments.refetch()}
              />
            )}
            <Card className="my-4">
              <CardContent className="grid gap-3 p-4 sm:grid-cols-[1fr_auto]">
                <div>
                  <Label htmlFor="specialist-search">
                    {t("admin.searchSpecialist")}
                  </Label>
                  <Input
                    id="specialist-search"
                    value={specialistQuery}
                    onChange={(event) => {
                      setSpecialistQuery(event.target.value)
                      setSpecialistId("")
                    }}
                    autoComplete="off"
                  />
                  <Label htmlFor="specialist-user">
                    {t("admin.specialist")}
                  </Label>
                  <Select value={specialistId} onValueChange={setSpecialistId}>
                    <SelectTrigger id="specialist-user">
                      <SelectValue placeholder={t("admin.chooseSpecialist")} />
                    </SelectTrigger>
                    <SelectContent>
                      {specialists.map((user) => (
                        <SelectItem key={user.id} value={user.id ?? ""}>
                          {user.displayName} · {user.role}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                  {users.isError && (
                    <p role="alert" className="text-destructive text-sm">
                      {t("admin.specialistLoadError")}
                    </p>
                  )}
                </div>
                <Button
                  className="self-end"
                  disabled={!specialistId || assign.isPending}
                  onClick={() => assign.mutate(specialistId)}
                >
                  {t("admin.assignSpecialist")}
                </Button>
              </CardContent>
            </Card>
            {(assign.isError || revoke.isError) && (
              <div role="alert">
                <AdminError error={assign.error ?? revoke.error} />
              </div>
            )}
            {assignments.data?.length === 0 ? (
              <EmptyState title={t("admin.noAssignments")} />
            ) : (
              <div className="space-y-3">
                {assignments.data?.map((item) => (
                  <Card key={item.id}>
                    <CardContent className="flex flex-wrap items-center justify-between gap-3 p-4">
                      <div>
                        <p className="font-medium">{item.specialistUserId}</p>
                        <p className="text-muted-foreground text-sm">
                          {item.revokedAt
                            ? t("admin.assignmentRevoked")
                            : t("admin.assignmentActive")}{" "}
                          · {item.assignedAt}
                        </p>
                      </div>
                      {!item.revokedAt && (
                        <ConfirmationDialog
                          trigger={
                            <Button variant="destructive" size="sm">
                              {t("admin.revokeAssignment")}
                            </Button>
                          }
                          title={t("admin.revokeAssignmentTitle")}
                          description={t("admin.revokeAssignmentDescription")}
                          destructive
                          onConfirm={() => item.id && revoke.mutate(item.id)}
                        />
                      )}
                    </CardContent>
                  </Card>
                ))}
              </div>
            )}
          </>
        )}
      </PageContainer>
    </PermissionGuard>
  )
}
