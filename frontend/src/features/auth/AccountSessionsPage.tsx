import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query"
import { useState } from "react"
import { useTranslation } from "react-i18next"
import { useNavigate } from "react-router"

import { authApi } from "@/features/auth/authApi"
import { useAuth } from "@/features/auth/AuthProvider"
import { authQueryKeys } from "@/features/auth/authQueryKeys"
import { ApiError } from "@/shared/api/normalizeApiError"
import { PageContainer, PageHeader } from "@/shared/components"
import { ConfirmationDialog } from "@/shared/components/ConfirmationDialog"
import { ErrorState, LoadingState } from "@/shared/components/States"
import { formatTimestamp } from "@/shared/lib/dateTime"
import { Button } from "@/shared/ui/button"

function errorKey(error: unknown): string {
  if (error instanceof ApiError && error.kind === "forbidden")
    return "forbidden"
  if (error instanceof ApiError && error.kind === "rateLimited")
    return "rateLimited"
  if (error instanceof ApiError && error.kind === "network") return "network"
  return "unavailable"
}

export function AccountSessionsPage() {
  const { t, i18n } = useTranslation("common")
  const queryClient = useQueryClient()
  const auth = useAuth()
  const navigate = useNavigate()
  const [failed, setFailed] = useState(false)
  const sessions = useQuery({
    queryKey: authQueryKeys.sessions(),
    queryFn: ({ signal }) => authApi.sessions(signal),
    staleTime: 15_000,
    gcTime: 0,
    retry: false,
  })
  const revoke = useMutation({
    mutationFn: (reference: string) => authApi.revokeSession(reference),
    onMutate: () => setFailed(false),
    onSuccess: async (_, reference) => {
      const current = sessions.data?.find(
        (session) => session.sessionReference === reference,
      )?.current
      if (current) {
        auth.clearSession()
        navigate("/login", { replace: true })
      } else {
        await queryClient.invalidateQueries({
          queryKey: authQueryKeys.sessions(),
        })
      }
    },
    onError: () => setFailed(true),
  })

  const formatDate = (value?: string) => {
    if (!value) return t("accountSessions.unknownDate")
    return (
      formatTimestamp(value, i18n.language) ?? t("accountSessions.unknownDate")
    )
  }

  return (
    <PageContainer>
      <PageHeader
        title={t("accountSessions.title")}
        description={t("accountSessions.description")}
      />
      {sessions.isPending ? (
        <LoadingState />
      ) : sessions.isError ? (
        <ErrorState
          description={t(`auth.errors.${errorKey(sessions.error)}`)}
          onRetry={() => void sessions.refetch()}
        />
      ) : (
        <section className="space-y-4" aria-label={t("accountSessions.title")}>
          {failed && <ErrorState description={t("auth.errors.generic")} />}
          {sessions.data.length === 0 ? (
            <p className="text-muted-foreground rounded-md border p-4 text-sm">
              {t("accountSessions.empty")}
            </p>
          ) : (
            <ul className="divide-y rounded-md border">
              {sessions.data.map((session) => (
                <li
                  key={session.sessionReference}
                  className="flex flex-wrap items-center justify-between gap-4 p-4"
                >
                  <div className="space-y-1">
                    <p className="font-medium">
                      {session.current
                        ? t("accountSessions.current")
                        : t("accountSessions.other")}
                    </p>
                    <p className="text-muted-foreground text-sm">
                      {t("accountSessions.created", {
                        date: formatDate(session.createdAt),
                      })}
                    </p>
                    <p className="text-muted-foreground text-sm">
                      {t("accountSessions.lastUsed", {
                        date: formatDate(session.lastAccessedAt),
                      })}
                    </p>
                  </div>
                  {session.sessionReference && (
                    <ConfirmationDialog
                      trigger={
                        <Button
                          variant="outline"
                          size="sm"
                          disabled={revoke.isPending}
                        >
                          {t(
                            session.current
                              ? "accountSessions.signOutCurrent"
                              : "accountSessions.revoke",
                          )}
                        </Button>
                      }
                      title={t("accountSessions.confirmTitle")}
                      description={t("accountSessions.confirmDescription")}
                      destructive
                      onConfirm={() => {
                        if (session.sessionReference)
                          revoke.mutate(session.sessionReference)
                      }}
                    />
                  )}
                </li>
              ))}
            </ul>
          )}
        </section>
      )}
    </PageContainer>
  )
}
