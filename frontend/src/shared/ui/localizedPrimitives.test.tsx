import { cleanup, render, screen } from "@testing-library/react"
import { I18nextProvider } from "react-i18next"
import { afterEach, expect, it } from "vitest"

import { i18n } from "@/locales/i18n"
import { Breadcrumb, BreadcrumbEllipsis } from "@/shared/ui/breadcrumb"
import {
  Pagination,
  PaginationNext,
  PaginationPrevious,
} from "@/shared/ui/pagination"

afterEach(async () => {
  cleanup()
  await i18n.changeLanguage("ro")
})

it("localizes pagination and breadcrumb names for the active language", async () => {
  const { rerender } = render(
    <I18nextProvider i18n={i18n}>
      <Pagination>
        <PaginationPrevious href="#previous" />
        <PaginationNext href="#next" />
      </Pagination>
      <Breadcrumb>
        <BreadcrumbEllipsis />
      </Breadcrumb>
    </I18nextProvider>,
  )

  expect(
    screen.getByRole("navigation", { name: "Paginare" }),
  ).toBeInTheDocument()
  expect(
    screen.getByRole("link", { name: "Pagina anterioară" }),
  ).toBeInTheDocument()
  expect(
    screen.getByRole("link", { name: "Pagina următoare" }),
  ).toBeInTheDocument()
  expect(
    screen.getByRole("navigation", { name: "Navigare de orientare" }),
  ).toBeInTheDocument()

  await i18n.changeLanguage("ru")
  rerender(
    <I18nextProvider i18n={i18n}>
      <Pagination>
        <PaginationPrevious href="#previous" />
        <PaginationNext href="#next" />
      </Pagination>
      <Breadcrumb>
        <BreadcrumbEllipsis />
      </Breadcrumb>
    </I18nextProvider>,
  )

  expect(
    screen.getByRole("navigation", { name: "Пагинация" }),
  ).toBeInTheDocument()
  expect(
    screen.getByRole("link", { name: "Предыдущая страница" }),
  ).toBeInTheDocument()
  expect(
    screen.getByRole("link", { name: "Следующая страница" }),
  ).toBeInTheDocument()
  expect(
    screen.getByRole("navigation", { name: "Навигационная цепочка" }),
  ).toBeInTheDocument()
})
