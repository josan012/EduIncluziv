import type { components } from "@/shared/api/generated/schema"
import { httpClient } from "@/shared/api/httpClient"

export type UserResponse = components["schemas"]["UserResponse"]
export type LoginRequest = components["schemas"]["LoginRequest"]
export type RegistrationRequest = components["schemas"]["RegistrationRequest"]
export type MfaCodeRequest = components["schemas"]["MfaCodeRequest"]
export type PasswordRecoveryRequest =
  components["schemas"]["PasswordRecoveryRequest"]
export type CompletePasswordRecoveryRequest =
  components["schemas"]["CompletePasswordRecoveryRequest"]
export type TokenRequest = components["schemas"]["TokenRequest"]
export type MessageResponse = components["schemas"]["MessageResponse"]
export type LoginResponse = components["schemas"]["LoginResponse"]
export type SessionSummary = components["schemas"]["SessionSummary"]
export type UpdateProfileRequest = components["schemas"]["UpdateProfileRequest"]
export type MfaEnrollmentResponse =
  components["schemas"]["MfaEnrollmentResponse"]
export type MfaConfirmationResponse =
  components["schemas"]["MfaConfirmationResponse"]
export type MfaDisableRequest = components["schemas"]["MfaDisableRequest"]
export type ChangePasswordRequest =
  components["schemas"]["ChangePasswordRequest"]

export const authApi = {
  async currentUser(signal?: AbortSignal): Promise<UserResponse> {
    const { data } = await httpClient.get<UserResponse>("/users/me", { signal })
    return data
  },
  async updateProfile(request: UpdateProfileRequest): Promise<UserResponse> {
    const { data } = await httpClient.patch<UserResponse>("/users/me", request)
    return data
  },
  async beginMfaEnrollment(): Promise<MfaEnrollmentResponse> {
    const { data } = await httpClient.post<MfaEnrollmentResponse>(
      "/auth/mfa/enrollments",
    )
    return data
  },
  async confirmMfaEnrollment(
    request: MfaCodeRequest,
  ): Promise<MfaConfirmationResponse> {
    const { data } = await httpClient.post<MfaConfirmationResponse>(
      "/auth/mfa/enrollments/confirmation",
      request,
    )
    return data
  },
  async disableMfa(request: MfaDisableRequest): Promise<void> {
    await httpClient.delete<void>("/auth/mfa", { data: request })
  },
  async changePassword(request: ChangePasswordRequest): Promise<void> {
    await httpClient.put<void>("/auth/password", request)
  },
  async login(request: LoginRequest): Promise<LoginResponse> {
    const { data } = await httpClient.post<LoginResponse>(
      "/auth/sessions",
      request,
    )
    return data
  },
  async completeMfa(request: MfaCodeRequest): Promise<LoginResponse> {
    const { data } = await httpClient.post<LoginResponse>(
      "/auth/sessions/mfa",
      request,
    )
    return data
  },
  async register(request: RegistrationRequest): Promise<MessageResponse> {
    const { data } = await httpClient.post<MessageResponse>(
      "/auth/registrations",
      request,
    )
    return data
  },
  async requestVerification(
    request: PasswordRecoveryRequest,
  ): Promise<MessageResponse> {
    const { data } = await httpClient.post<MessageResponse>(
      "/auth/email-verification/resend",
      request,
    )
    return data
  },
  async verifyEmail(request: TokenRequest): Promise<void> {
    await httpClient.post<void>("/auth/email-verification/complete", request)
  },
  async requestPasswordRecovery(
    request: PasswordRecoveryRequest,
  ): Promise<MessageResponse> {
    const { data } = await httpClient.post<MessageResponse>(
      "/auth/password-recovery",
      request,
    )
    return data
  },
  async completePasswordRecovery(
    request: CompletePasswordRecoveryRequest,
  ): Promise<void> {
    await httpClient.post<void>("/auth/password-recovery/complete", request)
  },
  async logout(): Promise<void> {
    await httpClient.delete<void>("/auth/sessions/current")
  },
  async sessions(signal?: AbortSignal): Promise<SessionSummary[]> {
    const { data } = await httpClient.get<SessionSummary[]>("/auth/sessions", {
      signal,
    })
    return data
  },
  async revokeSession(sessionReference: string): Promise<void> {
    await httpClient.delete<void>(
      `/auth/sessions/${encodeURIComponent(sessionReference)}`,
    )
  },
}
