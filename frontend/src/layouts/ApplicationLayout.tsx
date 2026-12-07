import {
  Bell,
  BookOpen,
  ChevronLeft,
  ChevronRight,
  Home,
  Menu,
  UserRound,
} from "lucide-react"
import { useState } from "react"
import { useTranslation } from "react-i18next"
import { NavLink, Outlet, useLocation } from "react-router"

import type { NavigationRole } from "@/app/navigation"
import { getNavigationGroups } from "@/app/navigation"
import { useAuth } from "@/features/auth/AuthProvider"
import { useSignOut } from "@/features/auth/useSignOut"
import { NotificationMenu } from "@/features/notifications/NotificationMenu"
import {
  LanguageControl,
  ThemeControl,
} from "@/shared/components/LayoutControls"
import { Button } from "@/shared/ui/button"
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/shared/ui/dropdown-menu"
import {
  Sheet,
  SheetContent,
  SheetHeader,
  SheetTitle,
  SheetTrigger,
} from "@/shared/ui/sheet"

const icons: Record<string, typeof Home> = {
  students: UserRound,
  assessments: BookOpen,
  sessions: BookOpen,
  appointments: BookOpen,
  plans: BookOpen,
  documents: BookOpen,
  reports: BookOpen,
  users: UserRound,
  classes: UserRound,
  blog: BookOpen,
  regulations: BookOpen,
  audit: BookOpen,
  notifications: Bell,
}
const routeLabels: Record<string, string> = {
  "/": "navigation.home",
  "/account/profile": "account.profile",
  "/account/security": "account.security",
  "/account/sessions": "account.sessions",
  "/students": "navigation.students",
  "/assessments": "navigation.assessments",
  "/sessions": "navigation.sessions",
  "/calendar": "navigation.appointments",
  "/education-plans": "navigation.plans",
  "/documents": "navigation.documents",
  "/dossier": "dossier.title",
  "/reports": "navigation.reports",
  "/notifications": "navigation.notifications",
  "/admin/users": "navigation.users",
  "/admin/classes": "navigation.classes",
  "/admin/assignments": "navigation.assignments",
  "/content/blog": "navigation.blog",
  "/content/regulations": "navigation.regulations",
  "/admin/audit": "navigation.audit",
}

function NavContents({
  collapsed = false,
  onNavigate,
}: {
  collapsed?: boolean
  onNavigate?: () => void
}) {
  const { t } = useTranslation("common")
  const { user } = useAuth()
  const groups = getNavigationGroups(user?.role)
  return (
    <nav aria-label={t("navigation.menu")} className="space-y-5">
      <NavLink
        to="/"
        aria-label={collapsed ? t("navigation.home") : undefined}
        onClick={onNavigate}
        className={({ isActive }) =>
          `flex items-center gap-3 rounded-md px-3 py-2 text-sm font-medium ${isActive ? "bg-accent text-accent-foreground" : "text-muted-foreground hover:bg-muted hover:text-foreground"}`
        }
      >
        <Home aria-hidden="true" className="size-4 shrink-0" />
        {!collapsed && t("navigation.home")}
      </NavLink>
      {groups.map((group) => (
        <section key={group.key} aria-label={t(`navigation.${group.key}`)}>
          <h2 className="text-muted-foreground mb-1 px-3 text-xs font-semibold tracking-wide uppercase">
            {!collapsed && t(`navigation.${group.key}`)}
          </h2>
          <ul className="space-y-1">
            {group.items.map((item) => {
              const Icon = icons[item.key] ?? BookOpen
              return (
                <li key={item.path}>
                  <NavLink
                    to={item.path}
                    aria-label={
                      collapsed ? t(`navigation.${item.key}`) : undefined
                    }
                    onClick={onNavigate}
                    className={({ isActive }) =>
                      `flex items-center gap-3 rounded-md px-3 py-2 text-sm ${isActive ? "bg-accent text-accent-foreground font-medium" : "text-muted-foreground hover:bg-muted hover:text-foreground"}`
                    }
                  >
                    <Icon aria-hidden="true" className="size-4 shrink-0" />
                    {!collapsed && t(`navigation.${item.key}`)}
                  </NavLink>
                </li>
              )
            })}
          </ul>
        </section>
      ))}
    </nav>
  )
}
function Breadcrumbs() {
  const { t } = useTranslation("common")
  const location = useLocation()
  const key = routeLabels[location.pathname]
  if (!key) return null
  return (
    <nav
      aria-label={t("layout.breadcrumbs")}
      className="text-muted-foreground hidden text-sm sm:block"
    >
      <ol className="flex items-center gap-2">
        <li>
          <NavLink to="/" className="hover:text-foreground">
            {t("navigation.home")}
          </NavLink>
        </li>
        <li aria-current="page">/ {t(key)}</li>
      </ol>
    </nav>
  )
}
export function ApplicationLayout() {
  const { t } = useTranslation("common")
  const auth = useAuth()
  const { signOut, failed: logoutError } = useSignOut()
  const role: NavigationRole | undefined = auth.user?.role
  const [collapsed, setCollapsed] = useState(false)
  const [mobileOpen, setMobileOpen] = useState(false)
  return (
    <div className="bg-background min-h-screen">
      <a
        href="#main-content"
        className="bg-background text-foreground sr-only z-50 rounded p-3 focus:not-sr-only focus:fixed focus:top-3 focus:left-3"
      >
        {t("layout.skipToContent")}
      </a>
      <aside
        id="desktop-sidebar"
        className={`bg-card fixed inset-y-0 left-0 z-30 hidden border-r transition-[width] lg:block ${collapsed ? "w-20" : "w-64"}`}
      >
        <div className="flex h-16 items-center gap-3 border-b px-5">
          <span className="bg-primary text-primary-foreground grid size-9 shrink-0 place-items-center rounded-md">
            <BookOpen aria-hidden="true" className="size-5" />
          </span>
          {!collapsed && (
            <div>
              <p className="font-semibold">EduIncluziv</p>
              <p className="text-muted-foreground text-xs">
                {t("brand.descriptor")}
              </p>
            </div>
          )}
        </div>
        <div className="flex h-[calc(100vh-4rem)] flex-col justify-between overflow-y-auto p-3">
          <NavContents collapsed={collapsed} />
          <Button
            variant="ghost"
            size="sm"
            aria-expanded={!collapsed}
            aria-controls="desktop-sidebar"
            aria-label={t(
              collapsed
                ? "controls.expandNavigation"
                : "controls.collapseNavigation",
            )}
            onClick={() => setCollapsed(!collapsed)}
          >
            {collapsed ? (
              <ChevronRight />
            ) : (
              <>
                <ChevronLeft aria-hidden="true" />
                <span>{t("controls.collapseNavigation")}</span>
              </>
            )}
          </Button>
        </div>
      </aside>
      <div
        className={`min-h-screen transition-[padding] ${collapsed ? "lg:pl-20" : "lg:pl-64"}`}
      >
        <header className="bg-background/95 sticky top-0 z-20 flex h-16 items-center justify-between border-b px-4 backdrop-blur sm:px-6">
          <div className="flex min-w-0 items-center gap-3">
            <Sheet open={mobileOpen} onOpenChange={setMobileOpen}>
              <SheetTrigger asChild>
                <Button
                  variant="ghost"
                  size="icon"
                  className="lg:hidden"
                  aria-label={t("controls.openNavigation")}
                >
                  <Menu aria-hidden="true" />
                </Button>
              </SheetTrigger>
              <SheetContent side="left" className="overflow-y-auto p-4">
                <SheetHeader className="px-0">
                  <SheetTitle>EduIncluziv</SheetTitle>
                </SheetHeader>
                <NavContents onNavigate={() => setMobileOpen(false)} />
              </SheetContent>
            </Sheet>
            <NavLink
              to="/"
              aria-label={t("brand.name")}
              className="flex shrink-0 items-center gap-2 lg:hidden"
            >
              <span className="bg-primary text-primary-foreground grid size-8 place-items-center rounded-md">
                <BookOpen aria-hidden="true" className="size-4" />
              </span>
              <span className="hidden text-sm font-semibold sm:inline">
                {t("brand.name")}
              </span>
            </NavLink>
            <Breadcrumbs />
          </div>
          <div className="flex items-center gap-1">
            <LanguageControl />
            <ThemeControl />
            <NotificationMenu />
            <DropdownMenu>
              <DropdownMenuTrigger asChild>
                <Button
                  variant="ghost"
                  size="icon"
                  aria-label={t("controls.account")}
                >
                  <UserRound aria-hidden="true" className="size-4" />
                </Button>
              </DropdownMenuTrigger>
              <DropdownMenuContent align="end">
                <DropdownMenuLabel>{t("account.menu")}</DropdownMenuLabel>
                <DropdownMenuSeparator />
                {auth.user ? (
                  <>
                    <DropdownMenuLabel className="max-w-56 truncate font-normal">
                      {auth.user.displayName ?? auth.user.email}
                    </DropdownMenuLabel>
                    <DropdownMenuItem asChild>
                      <NavLink to="/account/profile">
                        {t("account.profile")}
                      </NavLink>
                    </DropdownMenuItem>
                    <DropdownMenuItem asChild>
                      <NavLink to="/account/security">
                        {t("account.security")}
                      </NavLink>
                    </DropdownMenuItem>
                    <DropdownMenuItem asChild>
                      <NavLink to="/account/sessions">
                        {t("account.sessions")}
                      </NavLink>
                    </DropdownMenuItem>
                    {role === "NO_ROLE" && (
                      <DropdownMenuItem asChild>
                        <NavLink to="/waiting-for-role">
                          {t("account.pendingRole")}
                        </NavLink>
                      </DropdownMenuItem>
                    )}
                    <DropdownMenuSeparator />
                    <DropdownMenuItem onSelect={() => void signOut()}>
                      {t("account.signOut")}
                    </DropdownMenuItem>
                    {logoutError && (
                      <p
                        className="text-destructive max-w-56 px-2 py-1 text-xs"
                        role="alert"
                      >
                        {t("auth.errors.logout")}
                      </p>
                    )}
                  </>
                ) : (
                  <>
                    <DropdownMenuItem asChild>
                      <NavLink to="/login">{t("account.signIn")}</NavLink>
                    </DropdownMenuItem>
                    <DropdownMenuItem asChild>
                      <NavLink to="/register">{t("account.register")}</NavLink>
                    </DropdownMenuItem>
                  </>
                )}
              </DropdownMenuContent>
            </DropdownMenu>
          </div>
        </header>
        <Outlet />
      </div>
    </div>
  )
}
