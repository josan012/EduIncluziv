import { Languages, Moon, Sun } from "lucide-react"
import { useTranslation } from "react-i18next"

import { useTheme } from "@/app/useTheme"
import { setLanguage, supportedLanguages } from "@/locales/i18n"
import romanianFlag from "@/shared/images/ro.svg"
import russianFlag from "@/shared/images/ru.svg"
import englishFlag from "@/shared/images/us.svg"
import { Button } from "@/shared/ui/button"
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuLabel,
  DropdownMenuRadioGroup,
  DropdownMenuRadioItem,
  DropdownMenuTrigger,
} from "@/shared/ui/dropdown-menu"
export function LanguageControl() {
  const { t, i18n } = useTranslation("common")
  const labels = { ro: "Română", en: "English", ru: "Русский" }
  const flags = { ro: romanianFlag, en: englishFlag, ru: russianFlag }
  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button variant="ghost" size="icon" aria-label={t("controls.language")}>
          <Languages aria-hidden="true" className="size-4" />
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end">
        <DropdownMenuLabel>{t("controls.language")}</DropdownMenuLabel>
        <DropdownMenuRadioGroup
          value={i18n.language}
          onValueChange={(value) => {
            if (supportedLanguages.some((language) => language === value))
              void setLanguage(value as (typeof supportedLanguages)[number])
          }}
        >
          {supportedLanguages.map((language) => (
            <DropdownMenuRadioItem
              key={language}
              value={language}
              hideIndicator
            >
              <img
                src={flags[language]}
                alt=""
                aria-hidden="true"
                className="size-5 rounded-sm object-cover"
              />
              {labels[language]}
            </DropdownMenuRadioItem>
          ))}
        </DropdownMenuRadioGroup>
      </DropdownMenuContent>
    </DropdownMenu>
  )
}

export function ThemeControl() {
  const { t } = useTranslation("common")
  const { setTheme } = useTheme()
  const toggleTheme = () => {
    const isDark = document.documentElement.classList.contains("dark")
    setTheme(isDark ? "light" : "dark")
  }

  return (
    <Button
      type="button"
      variant="ghost"
      size="icon"
      aria-label={t("controls.theme")}
      title={t("controls.theme")}
      onClick={toggleTheme}
    >
      <Moon aria-hidden="true" className="size-4 dark:hidden" />
      <Sun aria-hidden="true" className="hidden size-4 dark:block" />
    </Button>
  )
}
