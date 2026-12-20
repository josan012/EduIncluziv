import { createContext } from "react"

import type { UserResponse } from "@/features/auth/authApi"

export type AuthenticationState =
  "bootstrapping" | "authenticated" | "unauthenticated" | "unavailable"

export interface AuthContextValue {
  state: AuthenticationState
  user: UserResponse | undefined
  mfaChallenge: boolean
  refresh(): Promise<void>
  acceptUser(user: UserResponse): void
  beginMfaChallenge(): void
  clearMfaChallenge(): void
  clearSession(): void
}

export const AuthContext = createContext<AuthContextValue | null>(null)
