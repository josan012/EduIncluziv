import type { ColumnDef } from "@tanstack/react-table"
import { render, screen } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { I18nextProvider } from "react-i18next"
import { describe, expect, it, vi } from "vitest"

import { i18n } from "@/locales/i18n"
import { DataTable } from "@/shared/components/DataTable"

interface Row {
  label: string
}
const columns: ColumnDef<Row>[] = [{ accessorKey: "label", header: "Label" }]

describe("DataTable", () => {
  it("delegates sorting and pagination to its server-state owner", async () => {
    const user = userEvent.setup()
    const onSortingChange = vi.fn()
    const onPaginationChange = vi.fn()
    render(
      <I18nextProvider i18n={i18n}>
        <DataTable<Row, unknown>
          columns={columns}
          data={[{ label: "Fictional row" }]}
          rowCount={30}
          pagination={{ pageIndex: 0, pageSize: 10 }}
          onPaginationChange={onPaginationChange}
          sorting={[]}
          onSortingChange={onSortingChange}
          columnFilters={[]}
          onColumnFiltersChange={vi.fn()}
          hasNextPage
        />
      </I18nextProvider>,
    )
    await user.click(screen.getByRole("button", { name: /Label/ }))
    expect(onSortingChange).toHaveBeenCalledWith([{ id: "label", desc: false }])
    await user.click(screen.getByRole("button", { name: "Pagina următoare" }))
    expect(onPaginationChange).toHaveBeenCalledWith({
      pageIndex: 1,
      pageSize: 10,
    })
  })
})
