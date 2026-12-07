import { useQuery, useQueryClient } from "@tanstack/react-query"
import {
  createContext,
  type ReactNode,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
} from "react"

import { authApi, type UserResponse } from "@/features/auth/authApi"
import { authQueryKeys } from "@/features/auth/authQueryKeys"
import { clearCsrfToken } from "@/shared/api/httpClient"
import { ApiError } from "@/shared/api/normalizeApiError"

export type AuthenticationState =
  "bootstrapping" | "authenticated" | "unauthenticated" | "unavailable"

interface AuthContextValue {
  state: AuthenticationState
  user: UserResponse | undefined
  mfaChallenge: boolean
  refresh(): Promise<void>
  acceptUser(user: UserResponse): void
  beginMfaChallenge(): void
  clearMfaChallenge(): void
  clearSession(): void
}

const AuthContext = createContext<AuthContextValue | null>(null)

function removePrincipalBoundQueries(
  queryClient: ReturnType<typeof useQueryClient>,
) {
  queryClient.removeQueries({
    predicate: (query) =>
      !(query.queryKey[0] === "auth" && query.queryKey[1] === "currentUser"),
  })
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient()
  const [invalidated, setInvalidated] = useState(false)
  const [mfaChallenge, setMfaChallenge] = useState(false)
  const previousPrincipal = useRef<string | undefined>(undefined)

  const currentUser = useQuery({
    queryKey: authQueryKeys.currentUser(),
    queryFn: async ({ signal }): Promise<UserResponse | null> => {
      try {
        const user = await authApi.currentUser(signal)
        return user.status === "ACTIVE" ? user : null
      } catch (error) {
        if (error instanceof ApiError && error.status === 401) return null
        throw error
      }
    },
    retry: false,
    staleTime: 30_000,
    gcTime: 0,
    refetchOnWindowFocus: true,
    refetchOnMount: "always",
  })

  const clearSession = useCallback(() => {
    clearCsrfToken()
    queryClient.clear()
    setInvalidated(true)
    setMfaChallenge(false)
  }, [queryClient])

  useEffect(() => {
    const onUnauthorized = () => clearSession()
    window.addEventListener("eduincluziv:unauthorized", onUnauthorized)
    return () =>
      window.removeEventListener("eduincluziv:unauthorized", onUnauthorized)
  }, [clearSession])

  useEffect(() => {
    const user = currentUser.data
    if (user === null) {
      removePrincipalBoundQueries(queryClient)
      previousPrincipal.current = undefined
      return
    }
    if (!user) return
    const principal = `${user.id ?? ""}:${user.role ?? ""}:${user.status ?? ""}`
    if (
      user.status !== "ACTIVE" ||
      !user.role ||
      (previousPrincipal.current && previousPrincipal.current !== principal)
    ) {
      removePrincipalBoundQueries(queryClient)
    }
    previousPrincipal.current = principal
  }, [currentUser.data, queryClient])

  const acceptUser = useCallback(
    (user: UserResponse) => {
      clearCsrfToken()
      removePrincipalBoundQueries(queryClient)
      queryClient.setQueryData(authQueryKeys.currentUser(), user)
      previousPrincipal.current = `${user.id ?? ""}:${user.role ?? ""}:${user.status ?? ""}`
      setInvalidated(false)
      setMfaChallenge(false)
    },
    [queryClient],
  )

  const refresh = useCallback(async () => {
    setInvalidated(false)
    await queryClient.invalidateQueries({
      queryKey: authQueryKeys.currentUser(),
      exact: true,
    })
  }, [queryClient])

  const state: AuthenticationState = invalidated
    ? "unauthenticated"
    : currentUser.isPending || !currentUser.isFetchedAfterMount
      ? "bootstrapping"
      : currentUser.isError
        ? "unavailable"
        : currentUser.data?.status === "ACTIVE" && currentUser.data.role
          ? "authenticated"
          : "unauthenticated"

  const value = useMemo<AuthContextValue>(
    () => ({
      state,
      user:
        state === "authenticated" ? (currentUser.data ?? undefined) : undefined,
      mfaChallenge,
      refresh,
      acceptUser,
      beginMfaChallenge: () => setMfaChallenge(true),
      clearMfaChallenge: () => setMfaChallenge(false),
      clearSession,
    }),
    [state, currentUser.data, mfaChallenge, refresh, acceptUser, clearSession],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthContextValue {
  const value = useContext(AuthContext)
  if (!value) throw new Error("useAuth must be used within AuthProvider")
  return value
}
