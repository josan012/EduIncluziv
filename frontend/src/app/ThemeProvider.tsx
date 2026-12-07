import type { ReactNode } from "react"
import { useEffect, useMemo, useState } from "react"

import { ThemeContext } from "@/app/ThemeContext"
import type { ThemePreference } from "@/app/themeTypes"

const STORAGE_KEY = "eduincluziv.theme"

function readTheme(): ThemePreference {
  try {
    const value = window.localStorage.getItem(STORAGE_KEY)
    return value === "light" || value === "dark" || value === "system"
      ? value
      : "system"
  } catch {
    return "system"
  }
}

export function ThemeProvider({ children }: { children: ReactNode }) {
  const [theme, setTheme] = useState<ThemePreference>(readTheme)
  useEffect(() => {
    const media =
      typeof window.matchMedia === "function"
        ? window.matchMedia("(prefers-color-scheme: dark)")
        : {
            matches: false,
            addEventListener: () => undefined,
            removeEventListener: () => undefined,
          }
    const apply = () => {
      const dark = theme === "dark" || (theme === "system" && media.matches)
      document.documentElement.classList.toggle("dark", dark)
      document.documentElement.style.colorScheme = dark ? "dark" : "light"
    }
    apply()
    if (theme === "system") media.addEventListener("change", apply)
    return () => media.removeEventListener("change", apply)
  }, [theme])
  const value = useMemo(
    () => ({
      theme,
      setTheme: (next: ThemePreference) => {
        setTheme(next)
        try {
          window.localStorage.setItem(STORAGE_KEY, next)
        } catch {
          /* Keep preference in memory. */
        }
      },
    }),
    [theme],
  )
  return <ThemeContext.Provider value={value}>{children}</ThemeContext.Provider>
}
