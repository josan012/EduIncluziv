import { BookOpen } from "lucide-react"
import type { ReactNode } from "react"
import { useTranslation } from "react-i18next"
import { NavLink } from "react-router"

import { LanguageControl } from "@/shared/components/LayoutControls"
export function AuthLayout({ children }: { children: ReactNode }) {
  const { t } = useTranslation("common")
  return (
    <div className="bg-muted/40 flex min-h-screen flex-col">
      <a
        href="#auth-content"
        className="bg-background text-foreground sr-only z-50 rounded p-3 focus:not-sr-only focus:fixed focus:top-3 focus:left-3"
      >
        {t("layout.skipToContent")}
      </a>
      <header className="bg-background flex h-16 items-center justify-between border-b px-4 sm:px-8">
        <NavLink to="/" className="flex items-center gap-3">
          <span className="bg-primary text-primary-foreground grid size-9 place-items-center rounded-md">
            <BookOpen aria-hidden="true" className="size-5" />
          </span>
          <span>
            <span className="block font-semibold">EduIncluziv</span>
            <span className="text-muted-foreground hidden text-xs sm:block">
              {t("brand.descriptor")}
            </span>
          </span>
        </NavLink>
        <LanguageControl />
      </header>
      <main
        id="auth-content"
        className="flex flex-1 items-center justify-center px-4 py-10"
      >
        <div className="bg-card shadow-panel w-full max-w-md rounded-xl border p-6 sm:p-8">
          {children}
        </div>
      </main>
      <footer className="text-muted-foreground py-4 text-center text-xs">
        EduIncluziv
      </footer>
    </div>
  )
}
