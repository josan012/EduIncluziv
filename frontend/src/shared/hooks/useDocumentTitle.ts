import { useEffect } from "react"

export function useDocumentTitle(title: string, applicationName: string) {
  useEffect(() => {
    const previousTitle = document.title
    document.title = `${title} | ${applicationName}`
    return () => {
      document.title = previousTitle
    }
  }, [applicationName, title])
}
