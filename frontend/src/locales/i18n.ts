import i18next from "i18next"
import { initReactI18next } from "react-i18next"

import en from "@/locales/en/common.json"
import ro from "@/locales/ro/common.json"
import ru from "@/locales/ru/common.json"

export const supportedLanguages = ["ro", "en", "ru"] as const
export type SupportedLanguage = (typeof supportedLanguages)[number]

export const translationResources = {
  ro: { common: ro },
  en: { common: en },
  ru: { common: ru },
} as const

function getInitialLanguage(): SupportedLanguage {
  if (typeof window === "undefined") return "ro"

  try {
    const storedLanguage = window.localStorage.getItem("eduincluziv.language")
    return (
      supportedLanguages.find((language) => language === storedLanguage) ?? "ro"
    )
  } catch {
    return "ro"
  }
}

const i18n = i18next.createInstance()

await i18n.use(initReactI18next).init({
  resources: translationResources,
  lng: getInitialLanguage(),
  fallbackLng: "en",
  defaultNS: "common",
  ns: ["common"],
  interpolation: { escapeValue: false },
  react: { useSuspense: false },
})
if (typeof document !== "undefined")
  document.documentElement.lang = i18n.language

export async function setLanguage(language: SupportedLanguage): Promise<void> {
  await i18n.changeLanguage(language)
  document.documentElement.lang = language

  try {
    window.localStorage.setItem("eduincluziv.language", language)
  } catch {
    // Language remains active in memory when browser persistence is unavailable.
  }
}

export { i18n }
