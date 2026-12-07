import type { ReactNode } from "react"
import { useTranslation } from "react-i18next"
export function FilterToolbar({ children }: { children: ReactNode }) {
  const { t } = useTranslation("common")
  return (
    <section
      aria-label={t("forms.filters")}
      className="bg-card flex flex-col gap-3 rounded-lg border p-3 sm:flex-row sm:flex-wrap sm:items-center"
    >
      {children}
    </section>
  )
}
