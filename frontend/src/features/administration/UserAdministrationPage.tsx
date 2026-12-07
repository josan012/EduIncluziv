import type { ColumnDef } from "@tanstack/react-table"
import { Ellipsis } from "lucide-react"
import { useMemo, useState } from "react"
import { useTranslation } from "react-i18next"

import type { AdminUser, UserRole } from "@/features/administration/adminApi"
import {
  useAdminUser,
  useAdminUsers,
  useCreateUserMutation,
  useUserRoleMutation,
  useUserStatusMutation,
} from "@/features/administration/adminQueries"
import {
  AccountRoleBadge,
  AdminError,
} from "@/features/administration/adminShared"
import { useAuth } from "@/features/auth/AuthProvider"
import { PermissionGuard } from "@/features/auth/RouteGuards"
import { DataTable } from "@/shared/components/DataTable"
import { PageContainer } from "@/shared/components/PageContainer"
import { PageHeader } from "@/shared/components/PageHeader"
import { SearchInput } from "@/shared/components/SearchInput"
import { LoadingState } from "@/shared/components/States"
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/shared/ui/alert-dialog"
import { Button } from "@/shared/ui/button"
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/shared/ui/dialog"
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/shared/ui/dropdown-menu"
import { Label } from "@/shared/ui/label"
import { Input } from "@/shared/ui/input"
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/shared/ui/select"

const roles: UserRole[] = [
  "ADMIN",
  "PSYCHOLOGIST",
  "PSYCHOPEDAGOGUE",
  "SUPPORT_TEACHER",
  "NO_ROLE",
]

export function UserAdministrationPage() {
  const { t } = useTranslation("common")
  const auth = useAuth()
  const [query, setQuery] = useState("")
  const [page, setPage] = useState(0)
  const [selected, setSelected] = useState<AdminUser>()
  const [statusTarget, setStatusTarget] = useState<AdminUser>()
  const [role, setRole] = useState<UserRole>("NO_ROLE")
  const [roleTarget, setRoleTarget] = useState<AdminUser>()
  const [createOpen, setCreateOpen] = useState(false)
  const [newEmail, setNewEmail] = useState("")
  const [newName, setNewName] = useState("")
  const [newRole, setNewRole] = useState<UserRole>("NO_ROLE")
  const selectedUser = useAdminUser(selected?.id)
  const result = useAdminUsers({
    query: query.trim() || undefined,
    page,
    size: 25,
  })
  const roleMutation = useUserRoleMutation()
  const statusMutation = useUserStatusMutation()
  const createMutation = useCreateUserMutation()
  const columns = useMemo<ColumnDef<AdminUser>[]>(
    () => [
      {
        accessorKey: "displayName",
        header: t("admin.name"),
        enableSorting: false,
      },
      { accessorKey: "email", header: t("forms.email"), enableSorting: false },
      {
        accessorKey: "role",
        header: t("admin.role"),
        cell: ({ row }) => (
          <AccountRoleBadge
            value={row.original.role ?? "NO_ROLE"}
            kind="role"
          />
        ),
        enableSorting: false,
      },
      {
        accessorKey: "status",
        header: t("admin.accountStatus"),
        cell: ({ row }) => (
          <AccountRoleBadge
            value={row.original.status ?? "PENDING_VERIFICATION"}
            kind="status"
          />
        ),
        enableSorting: false,
      },
    ],
    [t],
  )
  if (result.isPending) return <LoadingState />
  if (result.isError)
    return (
      <AdminError error={result.error} onRetry={() => void result.refetch()} />
    )
  const users = result.data.content ?? []
  return (
    <PermissionGuard permission="userAdministration">
      <PageContainer>
        <PageHeader
          title={t("admin.usersTitle")}
          description={t("admin.usersDescription")}
          actions={
            <Button onClick={() => setCreateOpen(true)}>
              {t("admin.createUser")}
            </Button>
          }
        />
        <div className="mb-4">
          <SearchInput
            value={query}
            onChange={(value) => {
              setQuery(value)
              setPage(0)
            }}
            label={t("admin.searchUsers")}
          />
        </div>
        <DataTable
          columns={columns}
          data={users}
          rowCount={result.data.totalElements ?? users.length}
          pagination={{ pageIndex: page, pageSize: 25 }}
          onPaginationChange={(state) => setPage(state.pageIndex)}
          sorting={[]}
          onSortingChange={() => undefined}
          columnFilters={[]}
          onColumnFiltersChange={() => undefined}
          loading={result.isFetching}
          emptyTitle={t("admin.noUsers")}
          renderRowActions={(row) => (
            <DropdownMenu>
              <DropdownMenuTrigger asChild>
                <Button
                  variant="ghost"
                  size="icon"
                  aria-label={t("admin.actions")}
                >
                  <Ellipsis aria-hidden="true" />
                </Button>
              </DropdownMenuTrigger>
              <DropdownMenuContent align="end">
                <DropdownMenuItem onSelect={() => setSelected(row.original)}>
                  {t("admin.details")}
                </DropdownMenuItem>
                <DropdownMenuItem
                  onSelect={() => {
                    setRole(row.original.role ?? "NO_ROLE")
                    setRoleTarget(row.original)
                  }}
                >
                  {t("admin.changeRole")}
                </DropdownMenuItem>
                <DropdownMenuSeparator />
                <DropdownMenuItem
                  variant={
                    row.original.status === "SUSPENDED"
                      ? "default"
                      : "destructive"
                  }
                  onSelect={() => setStatusTarget(row.original)}
                >
                  {row.original.status === "SUSPENDED"
                    ? t("admin.reactivate")
                    : t("admin.suspend")}
                </DropdownMenuItem>
              </DropdownMenuContent>
            </DropdownMenu>
          )}
        />
        <AlertDialog
          open={Boolean(statusTarget)}
          onOpenChange={(open) => !open && setStatusTarget(undefined)}
        >
          <AlertDialogContent>
            <AlertDialogHeader>
              <AlertDialogTitle>
                {statusTarget?.status === "SUSPENDED"
                  ? t("admin.reactivateTitle")
                  : t("admin.suspendTitle")}
              </AlertDialogTitle>
              <AlertDialogDescription>
                {statusTarget?.status === "SUSPENDED"
                  ? t("admin.reactivateDescription")
                  : t("admin.suspendDescription")}
              </AlertDialogDescription>
              {statusMutation.isError && (
                <div role="alert">
                  <AdminError error={statusMutation.error} />
                </div>
              )}
            </AlertDialogHeader>
            <AlertDialogFooter>
              <AlertDialogCancel>{t("actions.cancel")}</AlertDialogCancel>
              <AlertDialogAction
                disabled={statusMutation.isPending}
                className={
                  statusTarget?.status === "SUSPENDED"
                    ? undefined
                    : "bg-destructive text-destructive-foreground hover:bg-destructive/90"
                }
                onClick={(event) => {
                  event.preventDefault()
                  if (!statusTarget?.id) return
                  statusMutation.mutate(
                    {
                      id: statusTarget.id,
                      action:
                        statusTarget.status === "SUSPENDED"
                          ? "reactivate"
                          : "suspend",
                    },
                    { onSuccess: () => setStatusTarget(undefined) },
                  )
                }}
              >
                {t("actions.confirm")}
              </AlertDialogAction>
            </AlertDialogFooter>
          </AlertDialogContent>
        </AlertDialog>
        <Dialog open={createOpen} onOpenChange={setCreateOpen}>
          <DialogContent>
            <DialogHeader>
              <DialogTitle>{t("admin.createUser")}</DialogTitle>
              <DialogDescription>
                {t("admin.inviteDescription")}
              </DialogDescription>
            </DialogHeader>
            <div className="grid gap-4">
              <Label>
                {t("admin.name")}
                <Input
                  value={newName}
                  onChange={(event) => setNewName(event.target.value)}
                />
              </Label>
              <Label>
                {t("forms.email")}
                <Input
                  type="email"
                  value={newEmail}
                  onChange={(event) => setNewEmail(event.target.value)}
                />
              </Label>
              <Label>
                {t("admin.role")}
                <Select
                  value={newRole}
                  onValueChange={(value) =>
                    roles.includes(value as UserRole) &&
                    setNewRole(value as UserRole)
                  }
                >
                  <SelectTrigger>
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    {roles.map((item) => (
                      <SelectItem key={item} value={item}>
                        {t(`admin.roles.${item}`)}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </Label>
              {createMutation.isError && (
                <div role="alert">
                  <AdminError error={createMutation.error} />
                </div>
              )}
            </div>
            <DialogFooter>
              <Button variant="outline" onClick={() => setCreateOpen(false)}>
                {t("actions.cancel")}
              </Button>
              <Button
                disabled={
                  createMutation.isPending ||
                  !newEmail.trim() ||
                  !newName.trim()
                }
                onClick={() =>
                  createMutation.mutate(
                    {
                      email: newEmail.trim(),
                      displayName: newName.trim(),
                      role: newRole,
                    },
                    {
                      onSuccess: () => {
                        setCreateOpen(false)
                        setNewEmail("")
                        setNewName("")
                      },
                    },
                  )
                }
              >
                {t("admin.sendInvitation")}
              </Button>
            </DialogFooter>
          </DialogContent>
        </Dialog>
        <Dialog
          open={Boolean(selected)}
          onOpenChange={(open) => !open && setSelected(undefined)}
        >
          <DialogContent>
            <DialogHeader>
              <DialogTitle>{t("admin.details")}</DialogTitle>
              <DialogDescription>
                {t("admin.userDetailsDescription")}
              </DialogDescription>
            </DialogHeader>
            {selected && selectedUser.isPending && <LoadingState />}
            {selected && selectedUser.isError && (
              <AdminError error={selectedUser.error} />
            )}
            {selectedUser.data && (
              <dl className="grid gap-3 text-sm">
                <div>
                  <dt className="font-medium">{t("admin.name")}</dt>
                  <dd>{selectedUser.data.displayName}</dd>
                </div>
                <div>
                  <dt className="font-medium">{t("forms.email")}</dt>
                  <dd>{selectedUser.data.email}</dd>
                </div>
                <div>
                  <dt className="font-medium">{t("admin.role")}</dt>
                  <dd>
                    <AccountRoleBadge
                      value={selectedUser.data.role ?? "NO_ROLE"}
                      kind="role"
                    />
                  </dd>
                </div>
                <div>
                  <dt className="font-medium">{t("admin.accountStatus")}</dt>
                  <dd>
                    <AccountRoleBadge
                      value={selectedUser.data.status ?? "PENDING_VERIFICATION"}
                      kind="status"
                    />
                  </dd>
                </div>
                <div>
                  <dt className="font-medium">MFA</dt>
                  <dd>
                    {selectedUser.data.mfaEnabled
                      ? t("admin.enabled")
                      : t("admin.disabled")}
                  </dd>
                </div>
                <div>
                  <dt className="font-medium">{t("admin.emailVerified")}</dt>
                  <dd>
                    {selectedUser.data.emailVerifiedAt ??
                      t("admin.notVerified")}
                  </dd>
                </div>
              </dl>
            )}
          </DialogContent>
        </Dialog>
        <Dialog
          open={Boolean(roleTarget)}
          onOpenChange={(open) => !open && setRoleTarget(undefined)}
        >
          <DialogContent>
            <DialogHeader>
              <DialogTitle>{t("admin.changeRole")}</DialogTitle>
              <DialogDescription>
                {t("admin.roleChangeWarning")}
              </DialogDescription>
            </DialogHeader>
            <Label>
              {t("admin.role")}
              <Select
                value={role}
                onValueChange={(value) => {
                  if (roles.includes(value as UserRole))
                    setRole(value as UserRole)
                }}
              >
                <SelectTrigger>
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  {roles.map((item) => (
                    <SelectItem key={item} value={item}>
                      {t(`admin.roles.${item}`)}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </Label>
            {roleMutation.isError && (
              <div role="alert">
                <AdminError error={roleMutation.error} />
              </div>
            )}
            <DialogFooter>
              <Button
                variant="outline"
                onClick={() => setRoleTarget(undefined)}
              >
                {t("actions.cancel")}
              </Button>
              <Button
                disabled={roleMutation.isPending || !roleTarget}
                onClick={() =>
                  roleTarget?.id &&
                  roleMutation.mutate(
                    { id: roleTarget.id, role },
                    {
                      onSuccess: (user) => {
                        setRoleTarget(undefined)
                        setSelected(user)
                        if (user.id === auth.user?.id) void auth.refresh()
                      },
                    },
                  )
                }
              >
                {t("actions.confirm")}
              </Button>
            </DialogFooter>
          </DialogContent>
        </Dialog>
      </PageContainer>
    </PermissionGuard>
  )
}
