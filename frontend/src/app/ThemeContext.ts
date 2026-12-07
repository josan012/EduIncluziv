import { createContext } from "react"

import type { ThemePreference } from "@/app/themeTypes"

export const ThemeContext = createContext<{
  theme: ThemePreference
  setTheme: (theme: ThemePreference) => void
} | null>(null)
