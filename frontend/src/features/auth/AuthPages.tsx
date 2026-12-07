import { zodResolver } from "@hookform/resolvers/zod"
import { type FormEvent, useLayoutEffect, useMemo, useState } from "react"
import { useForm } from "react-hook-form"
import { useTranslation } from "react-i18next"
import { Link, Navigate, useLocation, useNavigate } from "react-router"
import { z } from "zod"

import {
  clearEmailActionToken,
  readEmailActionToken,
} from "@/features/auth/actionLinkSafety"
import { authApi } from "@/features/auth/authApi"
import { useAuth } from "@/features/auth/AuthProvider"
import { safeInternalPath } from "@/features/auth/safeRedirect"
import { AuthLayout } from "@/layouts/AuthLayout"
import { ApiError } from "@/shared/api/normalizeApiError"
import { FormField } from "@/shared/components/FormField"
import { PasswordInput } from "@/shared/components/PasswordInput"
import { useDocumentTitle } from "@/shared/hooks/useDocumentTitle"
import { Button } from "@/shared/ui/button"
import { Input } from "@/shared/ui/input"

type AuthPage =
  | "login"
  | "register"
  | "forgotPassword"
  | "resetPassword"
  | "verifyEmail"
  | "mfa"
type InteractiveAuthPage = "login" | "mfa"
type BlockedAuthPage = Exclude<AuthPage, InteractiveAuthPage>
interface AuthFormValues {
  email?: string
  password?: string
  code?: string
}

function required(value: string | undefined): string {
  if (value === undefined)
    throw new Error("The validated form is missing a value")
  return value
}

function safeErrorKey(error: unknown, page: InteractiveAuthPage): string {
  if (!(error instanceof ApiError)) return "network"
  if (error.kind === "rateLimited") return "rateLimited"
  if (error.kind === "network" || error.kind === "unavailable")
    return "unavailable"
  if (
    error.code === "MFA_CODE_INVALID" ||
    (page === "mfa" && error.status === 401)
  )
    return "invalidCode"
  if (error.kind === "unauthenticated") return "credentials"
  return "generic"
}

function AuthMessage({
  error,
  page,
}: {
  error?: unknown
  page: InteractiveAuthPage
}) {
  const { t } = useTranslation("common")
  if (!error) return null
  return (
    <p
      className={
        error
          ? "border-destructive/40 bg-destructive/5 rounded-md border p-3 text-sm"
          : "border-information/30 bg-information/10 rounded-md border p-3 text-sm"
      }
      role="alert"
    >
      {t(`auth.errors.${safeErrorKey(error, page)}`)}
    </p>
  )
}

function AuthForm({ page }: { page: InteractiveAuthPage }) {
  const { t } = useTranslation("common")
  useDocumentTitle(t(`pages.${page}.title`), t("brand.name"))
  const navigate = useNavigate()
  const location = useLocation()
  const auth = useAuth()
  const [formError, setFormError] = useState<unknown>()
  const [useRecoveryCode, setUseRecoveryCode] = useState(false)
  const loginNotice =
    page === "login" &&
    typeof location.state === "object" &&
    location.state !== null &&
    "notice" in location.state &&
    typeof location.state.notice === "string"
      ? location.state.notice
      : undefined

  const schema = useMemo(
    () =>
      z
        .object({
          email: z.string().optional(),
          password: z.string().optional(),
          code: z.string().optional(),
        })
        .superRefine((values, context) => {
          const issue = (path: keyof AuthFormValues, message: string) =>
            context.addIssue({ code: "custom", path: [path], message })
          const validateEmail = () => {
            const email = values.email?.trim() ?? ""
            if (!email) issue("email", t("auth.validation.emailRequired"))
            else if (!z.email().safeParse(email).success || email.length > 320)
              issue("email", t("auth.validation.emailInvalid"))
          }
          const validatePassword = (minimum: number) => {
            const password = values.password ?? ""
            if (!password.trim())
              issue("password", t("auth.validation.passwordRequired"))
            else if (password.length < minimum)
              issue(
                "password",
                minimum === 12
                  ? t("auth.validation.passwordMinimum")
                  : t("auth.validation.passwordRequired"),
              )
            else if (
              password.length > 72 ||
              new TextEncoder().encode(password).byteLength > 72
            )
              issue("password", t("auth.validation.passwordTooLong"))
          }
          switch (page) {
            case "login":
              validateEmail()
              validatePassword(1)
              break
            case "mfa":
              if (!values.code?.trim())
                issue("code", t("auth.validation.codeRequired"))
              else if (values.code.length > 64)
                issue("code", t("auth.validation.codeTooLong"))
              break
          }
        }),
    [page, t],
  )

  const form = useForm<AuthFormValues>({
    resolver: zodResolver(schema),
    mode: "onBlur",
  })
  const submit = form.handleSubmit(async (values) => {
    setFormError(undefined)
    try {
      let result:
        | { kind: "challenge" }
        | {
            kind: "signedIn"
            user: NonNullable<Awaited<ReturnType<typeof authApi.login>>["user"]>
          }
      switch (page) {
        case "login": {
          const response = await authApi.login({
            email: required(values.email).trim(),
            password: required(values.password),
          })
          if (response.mfaRequired) {
            result = { kind: "challenge" }
            break
          }
          if (!response.user)
            throw new Error(
              "Authentication response did not contain the account projection",
            )
          result = { kind: "signedIn", user: response.user }
          break
        }
        case "mfa": {
          const response = await authApi.completeMfa({
            code: required(values.code),
          })
          if (!response.user || response.mfaRequired)
            throw new Error(
              "MFA response did not establish an authenticated session",
            )
          result = { kind: "signedIn", user: response.user }
          break
        }
      }
      form.reset()
      if (result.kind === "challenge") {
        auth.beginMfaChallenge()
        navigate("/mfa", { replace: true })
      } else if (result.kind === "signedIn") {
        auth.acceptUser(result.user)
        const state = location.state
        const from =
          typeof state === "object" && state !== null && "from" in state
            ? state.from
            : undefined
        const destination = safeInternalPath(from, window.location.origin)
        navigate(
          result.user.role === "NO_ROLE" ? "/waiting-for-role" : destination,
          { replace: true },
        )
      }
    } catch (error) {
      if (page === "login") form.setValue("password", "")
      if (page === "mfa") form.setValue("code", "")
      if (error instanceof ApiError && error.fieldErrors.length > 0) {
        const fieldMap: Record<string, keyof AuthFormValues | undefined> = {
          email: "email",
          password: "password",
          code: "code",
        }
        const allowedFields: Partial<
          Record<InteractiveAuthPage, readonly string[]>
        > = {
          login: ["email", "password"],
          mfa: ["code"],
        }
        let mappedCount = 0
        for (const fieldError of error.fieldErrors) {
          const field = fieldMap[fieldError.field]
          if (!field || !allowedFields[page]?.includes(fieldError.field))
            continue
          form.setError(field, {
            type: "server",
            message: t("auth.errors.validation"),
          })
          mappedCount += 1
        }
        setFormError(mappedCount > 0 ? undefined : error)
      } else {
        setFormError(error)
      }
    }
  })

  const fields: Array<{
    name: keyof AuthFormValues
    type: string
    label: string
    autoComplete: string
  }> = (() => {
    switch (page) {
      case "login":
        return [
          {
            name: "email",
            type: "email",
            label: t("forms.email"),
            autoComplete: "username",
          },
          {
            name: "password",
            type: "password",
            label: t("forms.password"),
            autoComplete: "current-password",
          },
        ]
      case "mfa":
        return [
          {
            name: "code",
            type: "text",
            label: t(
              useRecoveryCode ? "auth.fields.recoveryCode" : "forms.mfaCode",
            ),
            autoComplete: "one-time-code",
          },
        ]
    }
  })()

  const mfaUnavailable = page === "mfa" && !auth.mfaChallenge
  if (mfaUnavailable) return <Navigate to="/login" replace />

  return (
    <AuthLayout>
      <div className="space-y-5">
        <header className="space-y-2">
          <h1 className="text-2xl font-semibold tracking-tight">
            {t(`pages.${page}.title`)}
          </h1>
          <p className="text-muted-foreground text-sm leading-6">
            {t(`pages.${page}.description`)}
          </p>
        </header>
        <form className="space-y-4" onSubmit={submit} noValidate>
          {loginNotice && (
            <p
              className="border-information/30 bg-information/10 rounded-md border p-3 text-sm"
              role="status"
            >
              {loginNotice}
            </p>
          )}
          <AuthMessage error={formError} page={page} />
          {fields.map((field) => (
            <FormField
              key={field.name}
              id={`auth-${field.name}`}
              label={field.label}
              required
              error={form.formState.errors[field.name]?.message}
            >
              {field.type === "password" ? (
                <PasswordInput
                  autoComplete={field.autoComplete}
                  disabled={form.formState.isSubmitting}
                  {...form.register(field.name)}
                />
              ) : (
                <Input
                  type={field.type}
                  autoComplete={field.autoComplete}
                  disabled={form.formState.isSubmitting}
                  {...form.register(field.name)}
                />
              )}
            </FormField>
          ))}
          {page === "mfa" && (
            <button
              type="button"
              className="text-primary text-sm underline-offset-4 hover:underline"
              onClick={() => setUseRecoveryCode(!useRecoveryCode)}
            >
              {t(
                useRecoveryCode
                  ? "auth.links.useAuthenticatorCode"
                  : "auth.links.useRecoveryCode",
              )}
            </button>
          )}
          <Button
            className="w-full"
            type="submit"
            disabled={form.formState.isSubmitting}
          >
            {form.formState.isSubmitting
              ? t("auth.actions.submitting")
              : t(`pages.${page}.action`)}
          </Button>
        </form>
        <nav
          className="flex flex-wrap justify-between gap-3 text-sm"
          aria-label={t("auth.links.navigation")}
        >
          {page === "login" && (
            <Link
              className="text-primary underline-offset-4 hover:underline"
              to="/forgot-password"
            >
              {t("auth.links.forgotPassword")}
            </Link>
          )}
          {page === "login" && (
            <Link
              className="text-primary underline-offset-4 hover:underline"
              to="/register"
            >
              {t("auth.links.register")}
            </Link>
          )}
        </nav>
      </div>
    </AuthLayout>
  )
}

export function AuthPage({ page }: { page: AuthPage }) {
  if (
    page === "register" ||
    page === "forgotPassword" ||
    page === "verifyEmail" ||
    page === "resetPassword"
  ) {
    return <ActionPage page={page} />
  }
  return <AuthForm key={page} page={page} />
}

function ActionPage({ page }: { page: BlockedAuthPage }) {
  const { t } = useTranslation("common")
  const location = useLocation()
  const navigate = useNavigate()
  const [message, setMessage] = useState<string>()
  const [error, setError] = useState(false)
  const [pending, setPending] = useState(false)
  const emailActionToken =
    page === "verifyEmail" || page === "resetPassword"
      ? readEmailActionToken(location.search, location.hash)
      : undefined
  useDocumentTitle(t(`pages.${page}.title`), t("brand.name"))

  useLayoutEffect(() => {
    if (page === "verifyEmail" || page === "resetPassword")
      clearEmailActionToken(window.location, window.history)
  }, [page])

  const fields: Array<{
    name: string
    label: string
    type: string
    autoComplete?: string
  }> =
    page === "register"
      ? [
          { name: "displayName", label: t("admin.name"), type: "text" },
          {
            name: "email",
            label: t("forms.email"),
            type: "email",
            autoComplete: "email",
          },
          {
            name: "password",
            label: t("forms.password"),
            type: "password",
            autoComplete: "new-password",
          },
          {
            name: "confirmPassword",
            label: t("auth.fields.confirmPassword"),
            type: "password",
            autoComplete: "new-password",
          },
        ]
      : page === "verifyEmail"
        ? []
        : page === "resetPassword"
          ? [
              {
                name: "newPassword",
                label: t("forms.password"),
                type: "password",
                autoComplete: "new-password",
              },
              {
                name: "confirmPassword",
                label: t("auth.fields.confirmPassword"),
                type: "password",
                autoComplete: "new-password",
              },
            ]
          : [
              {
                name: "email",
                label: t("forms.email"),
                type: "email",
                autoComplete: "email",
              },
            ]

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (
      (page === "verifyEmail" || page === "resetPassword") &&
      !emailActionToken
    ) {
      setError(true)
      setMessage(t("auth.actionLinkMissing"))
      return
    }
    const values = Object.fromEntries(
      new FormData(event.currentTarget).entries(),
    ) as Record<string, string>
    const submittedPassword =
      page === "register"
        ? values.password
        : page === "resetPassword"
          ? values.newPassword
          : undefined
    if (submittedPassword !== undefined) {
      const bytes = new TextEncoder().encode(submittedPassword).byteLength
      if (submittedPassword.length < 12) {
        setError(true)
        setMessage(t("auth.validation.passwordMinimum"))
        return
      }
      if (submittedPassword.length > 72 || bytes > 72) {
        setError(true)
        setMessage(t("auth.validation.passwordTooLong"))
        return
      }
    }
    if (
      (page === "register" && values.password !== values.confirmPassword) ||
      (page === "resetPassword" &&
        values.newPassword !== values.confirmPassword)
    ) {
      setError(true)
      setMessage(t("auth.validation.passwordMismatch"))
      return
    }
    setPending(true)
    setError(false)
    setMessage(undefined)
    try {
      let result: { message: string } | undefined
      if (page === "register") {
        const response = await authApi.register({
          email: required(values.email),
          displayName: required(values.displayName),
          password: required(values.password),
        })
        result = { message: response.message ?? t("auth.actionSubmitted") }
      } else if (page === "verifyEmail") {
        await authApi.verifyEmail({ token: required(emailActionToken) })
        navigate("/login", {
          replace: true,
          state: { notice: t("auth.actionVerified") },
        })
        return
      } else if (page === "forgotPassword") {
        const response = await authApi.requestPasswordRecovery({
          email: required(values.email),
        })
        result = { message: response.message ?? t("auth.actionSubmitted") }
      } else if (page === "resetPassword") {
        await authApi.completePasswordRecovery({
          token: required(emailActionToken),
          newPassword: required(values.newPassword),
        })
        navigate("/login", {
          replace: true,
          state: { notice: t("auth.actionPasswordReset") },
        })
        return
      }
      setMessage(result?.message)
    } catch {
      setError(true)
      setMessage(t("auth.errors.generic"))
    } finally {
      setPending(false)
    }
  }

  return (
    <AuthLayout>
      <div className="space-y-5">
        <header className="space-y-2">
          <h1 className="text-2xl font-semibold tracking-tight">
            {t(`pages.${page}.title`)}
          </h1>
          <p className="text-muted-foreground text-sm leading-6">
            {t(`pages.${page}.description`)}
          </p>
        </header>
        <form className="space-y-4" onSubmit={(event) => void submit(event)}>
          {(page === "verifyEmail" || page === "resetPassword") &&
            !emailActionToken && (
              <p role="alert" className="text-destructive text-sm">
                {t("auth.actionLinkMissing")}
              </p>
            )}
          {fields.map((field) => (
            <div className="grid gap-2 text-sm" key={field.name}>
              <label htmlFor={`action-${field.name}`}>{field.label}</label>
              {field.type === "password" ? (
                <PasswordInput
                  id={`action-${field.name}`}
                  name={field.name}
                  autoComplete={field.autoComplete}
                  minLength={
                    field.name === "password" ||
                    field.name === "newPassword" ||
                    field.name === "confirmPassword"
                      ? 12
                      : undefined
                  }
                  maxLength={
                    field.name === "password" ||
                    field.name === "newPassword" ||
                    field.name === "confirmPassword"
                      ? 72
                      : undefined
                  }
                  required
                />
              ) : (
                <Input
                  id={`action-${field.name}`}
                  name={field.name}
                  type={field.type}
                  autoComplete={field.autoComplete}
                  maxLength={field.name === "token" ? 64 : undefined}
                  required
                />
              )}
            </div>
          ))}
          {message && (
            <p
              className={error ? "text-destructive text-sm" : "text-sm"}
              role={error ? "alert" : "status"}
            >
              {message}
            </p>
          )}
          <Button className="w-full" type="submit" disabled={pending}>
            {pending ? t("auth.actions.submitting") : t(`pages.${page}.action`)}
          </Button>
        </form>
        <Link
          className="text-primary text-sm underline-offset-4 hover:underline"
          to="/login"
        >
          {t("pages.authBackToLogin")}
        </Link>
      </div>
    </AuthLayout>
  )
}
