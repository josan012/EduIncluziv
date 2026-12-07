import { ArrowLeft, CircleAlert } from "lucide-react"
import { useTranslation } from "react-i18next"
import { Link, useLocation } from "react-router"

import { useSignOut } from "@/features/auth/useSignOut"
import { AuthLayout } from "@/layouts/AuthLayout"
import { useDocumentTitle } from "@/shared/hooks/useDocumentTitle"
import { Button } from "@/shared/ui/button"

export function WaitingForRolePage() {
  const { t } = useTranslation("common")
  useDocumentTitle(t("pages.waitingRole.title"), t("brand.name"))
  const { signOut, failed: logoutFailed } = useSignOut()
  return (
    <AuthLayout>
      <div className="space-y-5">
        <h1 className="text-2xl font-semibold tracking-tight">
          {t("pages.waitingRole.title")}
        </h1>
        <p className="text-muted-foreground text-sm leading-6">
          {t("pages.waitingRole.description")}
        </p>
        <Link
          className="text-primary text-sm underline-offset-4 hover:underline"
          to="/"
        >
          {t("pages.waitingRole.accountOnly")}
        </Link>
        {logoutFailed && (
          <p className="text-destructive text-sm" role="alert">
            {t("auth.errors.logout")}
          </p>
        )}
        <Button
          className="w-full"
          variant="outline"
          onClick={() => void signOut()}
        >
          {t("account.signOut")}
        </Button>
      </div>
    </AuthLayout>
  )
}

export function LocationErrorPage() {
  const { t } = useTranslation("common")
  const location = useLocation()
  const key =
    location.pathname === "/forbidden"
      ? "forbidden"
      : location.pathname === "/unavailable"
        ? "unavailable"
        : "notFound"
  useDocumentTitle(t(`pages.${key}.title`), t("brand.name"))
  return (
    <main className="flex min-h-screen items-center justify-center px-4 py-12">
      <section className="bg-card shadow-panel w-full max-w-lg space-y-5 rounded-xl border p-6 text-center sm:p-10">
        <span className="bg-muted mx-auto grid size-11 place-items-center rounded-full">
          <CircleAlert
            aria-hidden="true"
            className="text-muted-foreground size-5"
          />
        </span>
        <div className="space-y-2">
          <h1 className="text-2xl font-semibold tracking-tight">
            {t(`pages.${key}.title`)}
          </h1>
          <p className="text-muted-foreground text-sm leading-6">
            {t(`pages.${key}.description`)}
          </p>
        </div>
        <Button variant="outline" asChild>
          <Link to="/">
            <ArrowLeft aria-hidden="true" />
            {t("actions.backHome")}
          </Link>
        </Button>
      </section>
    </main>
  )
}
