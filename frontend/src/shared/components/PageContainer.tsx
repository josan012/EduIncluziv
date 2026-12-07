import type { HTMLAttributes } from "react"

export function PageContainer(props: HTMLAttributes<HTMLElement>) {
  return (
    <main
      id="main-content"
      className="mx-auto w-full max-w-screen-2xl px-4 py-6 sm:px-6 lg:px-8"
      {...props}
    />
  )
}
