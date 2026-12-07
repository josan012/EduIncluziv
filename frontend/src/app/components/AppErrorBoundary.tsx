import type { ReactNode } from "react"
import { Component } from "react"
import type { WithTranslation } from "react-i18next"
import { withTranslation } from "react-i18next"

import { Button } from "@/shared/ui/button"

interface Props extends WithTranslation {
  children: ReactNode
}

interface State {
  hasError: boolean
}

class ErrorBoundary extends Component<Props, State> {
  override state: State = { hasError: false }

  static getDerivedStateFromError(): State {
    return { hasError: true }
  }

  override componentDidCatch(): void {
    // Deliberately avoid logging exception details that could contain private data.
  }

  private handleReload = (): void => {
    window.location.assign("/")
  }

  override render() {
    if (this.state.hasError) {
      return (
        <main className="mx-auto flex min-h-screen max-w-2xl flex-col items-center justify-center gap-4 px-6 text-center">
          <h1 className="text-2xl font-semibold">
            {this.props.t("errors.unexpectedTitle")}
          </h1>
          <p className="text-muted-foreground">
            {this.props.t("errors.unexpectedBody")}
          </p>
          <Button variant="outline" onClick={this.handleReload}>
            {this.props.t("actions.backHome")}
          </Button>
        </main>
      )
    }

    return this.props.children
  }
}

export const AppErrorBoundary = withTranslation()(ErrorBoundary)
