import { zodResolver } from "@hookform/resolvers/zod"
import { QRCodeSVG } from "qrcode.react"
import { useMemo, useState } from "react"
import { useForm } from "react-hook-form"
import { useTranslation } from "react-i18next"
import { NavLink } from "react-router"
import { z } from "zod"

import { authApi } from "@/features/auth/authApi"
import { useAuth } from "@/features/auth/AuthProvider"
import { ApiError } from "@/shared/api/normalizeApiError"
import { PageContainer } from "@/shared/components/PageContainer"
import { PageHeader } from "@/shared/components/PageHeader"
import { PasswordInput } from "@/shared/components/PasswordInput"
import { Button } from "@/shared/ui/button"
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/shared/ui/card"
import { Input } from "@/shared/ui/input"

type MfaCodeValues = { code: string }
type MfaDisableValues = { currentPassword: string; code: string }
type ChangePasswordValues = {
  currentPassword: string
  newPassword: string
  confirmPassword: string
}

function validProvisioningUri(uri?: string): string | undefined {
  if (!uri) return undefined
  try {
    const parsed = new URL(uri)
    if (
      parsed.protocol !== "otpauth:" ||
      !["totp", "hotp"].includes(parsed.hostname) ||
      !parsed.searchParams.get("secret")
    )
      return undefined
    return uri
  } catch {
    return undefined
  }
}

export function SecuritySettingsPage() {
  const { t } = useTranslation("common")
  const auth = useAuth()
  const [setupProvisioningUri, setSetupProvisioningUri] = useState<string>()
  const [recoveryCodes, setRecoveryCodes] = useState<string[]>()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string>()
  const [success, setSuccess] = useState<string>()
  const [passwordError, setPasswordError] = useState<string>()
  const [passwordSuccess, setPasswordSuccess] = useState<string>()
  const confirmSchema = useMemo(
    () => z.object({ code: z.string().regex(/^\d{6}$/) }),
    [],
  )
  const disableSchema = useMemo(
    () =>
      z.object({
        currentPassword: z.string().min(1),
        code: z.string().min(1).max(64),
      }),
    [],
  )
  const confirmForm = useForm<MfaCodeValues>({
    resolver: zodResolver(confirmSchema),
    defaultValues: { code: "" },
  })
  const disableForm = useForm<MfaDisableValues>({
    resolver: zodResolver(disableSchema),
    defaultValues: { currentPassword: "", code: "" },
  })
  const passwordSchema = useMemo(
    () =>
      z
        .object({
          currentPassword: z.string().min(1).max(72),
          newPassword: z
            .string()
            .min(12, t("auth.validation.passwordMinimum"))
            .max(72, t("auth.validation.passwordTooLong"))
            .refine(
              (value) => new TextEncoder().encode(value).byteLength <= 72,
              t("auth.validation.passwordTooLong"),
            ),
          confirmPassword: z.string().min(1),
        })
        .refine((values) => values.newPassword === values.confirmPassword, {
          path: ["confirmPassword"],
          message: t("auth.validation.passwordMismatch"),
        }),
    [t],
  )
  const passwordForm = useForm<ChangePasswordValues>({
    resolver: zodResolver(passwordSchema),
    defaultValues: {
      currentPassword: "",
      newPassword: "",
      confirmPassword: "",
    },
  })

  async function changePassword(values: ChangePasswordValues) {
    setPasswordError(undefined)
    setPasswordSuccess(undefined)
    try {
      await authApi.changePassword({
        currentPassword: values.currentPassword,
        newPassword: values.newPassword,
      })
      passwordForm.reset()
      setPasswordSuccess(t("securitySettings.passwordChanged"))
    } catch (error) {
      passwordForm.reset()
      setPasswordError(
        error instanceof ApiError && error.code === "INVALID_CURRENT_PASSWORD"
          ? t("securitySettings.invalidCurrentPassword")
          : t("securitySettings.passwordChangeError"),
      )
    }
  }

  async function beginEnrollment() {
    setBusy(true)
    setError(undefined)
    setSuccess(undefined)
    try {
      const response = await authApi.beginMfaEnrollment()
      const provisioningUri = validProvisioningUri(response.provisioningUri)
      if (!provisioningUri)
        throw new Error("Invalid authenticator setup response")
      setSetupProvisioningUri(provisioningUri)
      setRecoveryCodes(undefined)
    } catch {
      setError(t("securitySettings.operationError"))
    } finally {
      setBusy(false)
    }
  }

  async function confirmEnrollment(values: MfaCodeValues) {
    setBusy(true)
    setError(undefined)
    setSuccess(undefined)
    try {
      const response = await authApi.confirmMfaEnrollment({ code: values.code })
      confirmForm.reset({ code: "" })
      setSetupProvisioningUri(undefined)
      setRecoveryCodes(response.recoveryCodes ?? [])
      setSuccess(t("securitySettings.mfaEnabled"))
      await auth.refresh()
    } catch (error) {
      confirmForm.reset({ code: "" })
      setError(
        error instanceof ApiError && error.code === "MFA_CODE_INVALID"
          ? t("securitySettings.invalidAuthenticatorCode")
          : t("securitySettings.operationError"),
      )
    } finally {
      setBusy(false)
    }
  }

  async function disableMfa(values: MfaDisableValues) {
    setBusy(true)
    setError(undefined)
    setSuccess(undefined)
    try {
      await authApi.disableMfa({
        currentPassword: values.currentPassword,
        code: values.code,
      })
      disableForm.reset({ currentPassword: "", code: "" })
      setRecoveryCodes(undefined)
      setSuccess(t("securitySettings.mfaDisabled"))
      await auth.refresh()
    } catch {
      disableForm.reset({ currentPassword: "", code: "" })
      setError(t("securitySettings.operationError"))
    } finally {
      setBusy(false)
    }
  }

  return (
    <PageContainer>
      <PageHeader
        title={t("securitySettings.title")}
        description={t("securitySettings.description")}
      />
      <div className="max-w-3xl space-y-6">
        <Card>
          <CardHeader>
            <CardTitle>{t("securitySettings.mfaTitle")}</CardTitle>
            <CardDescription>
              {t("securitySettings.mfaStatus", {
                status: auth.user?.mfaEnabled
                  ? t("admin.enabled")
                  : t("admin.disabled"),
              })}
            </CardDescription>
          </CardHeader>
          <CardContent className="space-y-5">
            {error && (
              <p role="alert" className="text-destructive text-sm">
                {error}
              </p>
            )}
            {success && (
              <p role="status" className="text-success text-sm">
                {success}
              </p>
            )}
            {recoveryCodes ? (
              <section
                className="space-y-3 rounded-md border p-4"
                aria-labelledby="recovery-codes-title"
              >
                <h3 id="recovery-codes-title" className="font-semibold">
                  {t("securitySettings.recoveryCodesTitle")}
                </h3>
                <p className="text-muted-foreground text-sm">
                  {t("securitySettings.recoveryCodesWarning")}
                </p>
                <ul className="grid gap-2 font-mono text-sm sm:grid-cols-2">
                  {recoveryCodes.map((code) => (
                    <li key={code} className="bg-muted rounded p-2">
                      {code}
                    </li>
                  ))}
                </ul>
                <Button
                  type="button"
                  variant="outline"
                  onClick={() => setRecoveryCodes(undefined)}
                >
                  {t("securitySettings.dismissRecoveryCodes")}
                </Button>
              </section>
            ) : null}
            {auth.user?.mfaEnabled ? (
              <form
                className="space-y-4 border-t pt-4"
                onSubmit={disableForm.handleSubmit(disableMfa)}
              >
                <p className="text-muted-foreground text-sm">
                  {t("securitySettings.disableDescription")}
                </p>
                <div className="grid gap-4 sm:grid-cols-2">
                  <div className="space-y-2">
                    <label
                      htmlFor="mfa-current-password"
                      className="text-sm font-medium"
                    >
                      {t("securitySettings.currentPassword")}
                    </label>
                    <PasswordInput
                      id="mfa-current-password"
                      autoComplete="current-password"
                      {...disableForm.register("currentPassword")}
                    />
                  </div>
                  <div className="space-y-2">
                    <label
                      htmlFor="mfa-disable-code"
                      className="text-sm font-medium"
                    >
                      {t("securitySettings.authenticatorOrRecoveryCode")}
                    </label>
                    <Input
                      id="mfa-disable-code"
                      autoComplete="one-time-code"
                      maxLength={64}
                      {...disableForm.register("code")}
                    />
                  </div>
                </div>
                <Button type="submit" variant="destructive" disabled={busy}>
                  {t("securitySettings.disableMfa")}
                </Button>
              </form>
            ) : setupProvisioningUri ? (
              <div className="space-y-4 border-t pt-4">
                <p className="text-muted-foreground text-sm">
                  {t("securitySettings.setupInstructions")}
                </p>
                <div className="flex justify-center rounded-md bg-white p-4">
                  <QRCodeSVG
                    value={setupProvisioningUri}
                    size={220}
                    level="M"
                    marginSize={2}
                    title={t("securitySettings.authenticatorQrCode")}
                  />
                </div>
                <p className="text-muted-foreground text-xs">
                  {t("securitySettings.secretMemoryOnly")}
                </p>
                <form
                  className="space-y-3"
                  onSubmit={confirmForm.handleSubmit(confirmEnrollment)}
                >
                  <div className="space-y-2">
                    <label
                      htmlFor="mfa-confirm-code"
                      className="text-sm font-medium"
                    >
                      {t("securitySettings.confirmCode")}
                    </label>
                    <Input
                      id="mfa-confirm-code"
                      inputMode="numeric"
                      autoComplete="one-time-code"
                      maxLength={6}
                      aria-invalid={Boolean(confirmForm.formState.errors.code)}
                      {...confirmForm.register("code")}
                    />
                    {confirmForm.formState.errors.code && (
                      <p role="alert" className="text-destructive text-sm">
                        {t("securitySettings.invalidCode")}
                      </p>
                    )}
                  </div>
                  <div className="flex flex-wrap gap-2">
                    <Button type="submit" disabled={busy}>
                      {t("securitySettings.activateMfa")}
                    </Button>
                    <Button
                      type="button"
                      variant="outline"
                      disabled={busy}
                      onClick={() => {
                        setSetupProvisioningUri(undefined)
                        confirmForm.reset()
                      }}
                    >
                      {t("securitySettings.hideSetup")}
                    </Button>
                  </div>
                </form>
                <p className="text-muted-foreground text-xs">
                  {t("securitySettings.pendingEnrollmentNote")}
                </p>
              </div>
            ) : (
              <div className="space-y-3">
                <p className="text-muted-foreground text-sm">
                  {t("securitySettings.setupDescription")}
                </p>
                <Button
                  type="button"
                  onClick={() => void beginEnrollment()}
                  disabled={busy}
                >
                  {t("securitySettings.setupMfa")}
                </Button>
              </div>
            )}
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>{t("securitySettings.sessionsTitle")}</CardTitle>
            <CardDescription>
              {t("securitySettings.sessionsDescription")}
            </CardDescription>
          </CardHeader>
          <CardContent>
            <Button variant="outline" asChild>
              <NavLink to="/account/sessions">{t("account.sessions")}</NavLink>
            </Button>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>{t("securitySettings.passwordTitle")}</CardTitle>
            <CardDescription>
              {t("securitySettings.passwordDescription")}
            </CardDescription>
          </CardHeader>
          <CardContent>
            <form
              className="space-y-4"
              onSubmit={passwordForm.handleSubmit(changePassword)}
            >
              {passwordError && (
                <p role="alert" className="text-destructive text-sm">
                  {passwordError}
                </p>
              )}
              {passwordSuccess && (
                <p role="status" className="text-success text-sm">
                  {passwordSuccess}
                </p>
              )}
              <div className="space-y-2">
                <label
                  htmlFor="change-current-password"
                  className="text-sm font-medium"
                >
                  {t("securitySettings.currentPassword")}
                </label>
                <PasswordInput
                  id="change-current-password"
                  autoComplete="current-password"
                  aria-invalid={Boolean(
                    passwordForm.formState.errors.currentPassword,
                  )}
                  {...passwordForm.register("currentPassword")}
                />
              </div>
              <div className="space-y-2">
                <label
                  htmlFor="change-new-password"
                  className="text-sm font-medium"
                >
                  {t("auth.fields.newPassword")}
                </label>
                <PasswordInput
                  id="change-new-password"
                  autoComplete="new-password"
                  aria-invalid={Boolean(
                    passwordForm.formState.errors.newPassword,
                  )}
                  {...passwordForm.register("newPassword")}
                />
                {passwordForm.formState.errors.newPassword && (
                  <p role="alert" className="text-destructive text-sm">
                    {passwordForm.formState.errors.newPassword.message}
                  </p>
                )}
              </div>
              <div className="space-y-2">
                <label
                  htmlFor="change-confirm-password"
                  className="text-sm font-medium"
                >
                  {t("auth.fields.confirmPassword")}
                </label>
                <PasswordInput
                  id="change-confirm-password"
                  autoComplete="new-password"
                  aria-invalid={Boolean(
                    passwordForm.formState.errors.confirmPassword,
                  )}
                  {...passwordForm.register("confirmPassword")}
                />
                {passwordForm.formState.errors.confirmPassword && (
                  <p role="alert" className="text-destructive text-sm">
                    {passwordForm.formState.errors.confirmPassword.message}
                  </p>
                )}
              </div>
              <Button
                type="submit"
                disabled={passwordForm.formState.isSubmitting}
              >
                {passwordForm.formState.isSubmitting
                  ? t("securitySettings.passwordSaving")
                  : t("securitySettings.changePassword")}
              </Button>
            </form>
            <p className="text-muted-foreground mt-4 text-sm">
              {t("securitySettings.accountDeletionUnavailable")}
            </p>
          </CardContent>
        </Card>
      </div>
    </PageContainer>
  )
}
