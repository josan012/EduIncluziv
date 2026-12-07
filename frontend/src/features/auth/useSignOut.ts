import { useState } from "react"
import { useNavigate } from "react-router"

import { authApi } from "@/features/auth/authApi"
import { useAuth } from "@/features/auth/AuthProvider"
import { ApiError } from "@/shared/api/normalizeApiError"

export function useSignOut() {
  const auth = useAuth()
  const navigate = useNavigate()
  const [failed, setFailed] = useState(false)

  const signOut = async () => {
    setFailed(false)
    try {
      await authApi.logout()
    } catch (error) {
      if (!(error instanceof ApiError && error.status === 401)) {
        setFailed(true)
        return
      }
    }
    auth.clearSession()
    navigate("/login", { replace: true })
  }

  return { signOut, failed }
}
