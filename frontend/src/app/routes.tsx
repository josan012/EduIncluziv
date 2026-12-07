import { lazy, type ReactNode, Suspense } from "react"
import type { RouteObject } from "react-router"

import {
  PermissionGuard,
  ProtectedRoute,
  PublicOnlyRoute,
} from "@/features/auth/RouteGuards"
import {
  LocationErrorPage,
  WaitingForRolePage,
} from "@/pages/PresentationPages"
import { LoadingState } from "@/shared/components/States"

/* eslint-disable react-refresh/only-export-components -- route module defines stable lazy page references, not Fast Refresh exports */
const ProfileSettingsPage = lazy(() =>
  import("@/features/account/ProfileSettingsPage").then((module) => ({
    default: module.ProfileSettingsPage,
  })),
)
const ApplicationLayout = lazy(() =>
  import("@/layouts/ApplicationLayout").then((module) => ({
    default: module.ApplicationLayout,
  })),
)
const SecuritySettingsPage = lazy(() =>
  import("@/features/account/SecuritySettingsPage").then((module) => ({
    default: module.SecuritySettingsPage,
  })),
)
const AssignmentAdministrationPage = lazy(() =>
  import("@/features/administration/AssignmentAdministrationPage").then(
    (module) => ({ default: module.AssignmentAdministrationPage }),
  ),
)
const ClassAdministrationPage = lazy(() =>
  import("@/features/administration/ClassAdministrationPage").then(
    (module) => ({ default: module.ClassAdministrationPage }),
  ),
)
const UserAdministrationPage = lazy(() =>
  import("@/features/administration/UserAdministrationPage").then((module) => ({
    default: module.UserAdministrationPage,
  })),
)
const CalendarPage = lazy(() =>
  import("@/features/appointments/CalendarPage").then((module) => ({
    default: module.CalendarPage,
  })),
)
const AssessmentManagementPage = lazy(() =>
  import("@/features/assessments/AssessmentManagementPage").then((module) => ({
    default: module.AssessmentManagementPage,
  })),
)
const AuditEventsPage = lazy(() =>
  import("@/features/audit/AuditEventsPage").then((module) => ({
    default: module.AuditEventsPage,
  })),
)
const AuthPage = lazy(() =>
  import("@/features/auth/AuthPages").then((module) => ({
    default: module.AuthPage,
  })),
)
const AccountSessionsPage = lazy(() =>
  import("@/features/auth/AccountSessionsPage").then((module) => ({
    default: module.AccountSessionsPage,
  })),
)
const BlogPostDetailPage = lazy(() =>
  import("@/features/blog/BlogPostDetailPage").then((module) => ({
    default: module.BlogPostDetailPage,
  })),
)
const BlogPostEditorPage = lazy(() =>
  import("@/features/blog/BlogPostEditorPage").then((module) => ({
    default: module.BlogPostEditorPage,
  })),
)
const BlogPostsPage = lazy(() =>
  import("@/features/blog/BlogPostsPage").then((module) => ({
    default: module.BlogPostsPage,
  })),
)
const DashboardPage = lazy(() =>
  import("@/features/dashboard/DashboardPage").then((module) => ({
    default: module.DashboardPage,
  })),
)
const DocumentManagementPage = lazy(() =>
  import("@/features/documents/DocumentManagementPage").then((module) => ({
    default: module.DocumentManagementPage,
  })),
)
const StudentDossierPage = lazy(() =>
  import("@/features/dossier/StudentDossierPage").then((module) => ({
    default: module.StudentDossierPage,
  })),
)
const EducationPlansPage = lazy(() =>
  import("@/features/education-plans/EducationPlansPage").then((module) => ({
    default: module.EducationPlansPage,
  })),
)
const NotificationsPage = lazy(() =>
  import("@/features/notifications/NotificationsPage").then((module) => ({
    default: module.NotificationsPage,
  })),
)
const RegulationDetailPage = lazy(() =>
  import("@/features/regulations/RegulationDetailPage").then((module) => ({
    default: module.RegulationDetailPage,
  })),
)
const RegulationEditorPage = lazy(() =>
  import("@/features/regulations/RegulationEditorPage").then((module) => ({
    default: module.RegulationEditorPage,
  })),
)
const RegulationsPage = lazy(() =>
  import("@/features/regulations/RegulationsPage").then((module) => ({
    default: module.RegulationsPage,
  })),
)
const ReportsPage = lazy(() =>
  import("@/features/reports/ReportsPage").then((module) => ({
    default: module.ReportsPage,
  })),
)
const SessionManagementPage = lazy(() =>
  import("@/features/sessions/SessionManagementPage").then((module) => ({
    default: module.SessionManagementPage,
  })),
)
const StudentManagementPage = lazy(() =>
  import("@/features/students/StudentManagementPage").then((module) => ({
    default: module.StudentManagementPage,
  })),
)

function lazyPage(page: ReactNode) {
  return <Suspense fallback={<LoadingState />}>{page}</Suspense>
}

export const routes: RouteObject[] = [
  {
    element: <ProtectedRoute />,
    children: [
      {
        element: lazyPage(<ApplicationLayout />),
        children: [
          {
            path: "/",
            element: (
              <PermissionGuard permission="dashboard">
                {lazyPage(<DashboardPage />)}
              </PermissionGuard>
            ),
          },
          {
            path: "/students",
            element: (
              <PermissionGuard permission="professionalRecords">
                {lazyPage(<StudentManagementPage />)}
              </PermissionGuard>
            ),
          },
          {
            path: "/assessments",
            element: (
              <PermissionGuard permission="professionalRecords">
                {lazyPage(<AssessmentManagementPage />)}
              </PermissionGuard>
            ),
          },
          {
            path: "/sessions",
            element: (
              <PermissionGuard permission="professionalRecords">
                {lazyPage(<SessionManagementPage />)}
              </PermissionGuard>
            ),
          },
          {
            path: "/calendar",
            element: (
              <PermissionGuard permission="professionalRecords">
                {lazyPage(<CalendarPage />)}
              </PermissionGuard>
            ),
          },
          {
            path: "/education-plans",
            element: (
              <PermissionGuard permission="professionalRecords">
                {lazyPage(<EducationPlansPage />)}
              </PermissionGuard>
            ),
          },
          {
            path: "/documents",
            element: (
              <PermissionGuard permission="professionalRecords">
                {lazyPage(<DocumentManagementPage />)}
              </PermissionGuard>
            ),
          },
          {
            path: "/dossier",
            element: (
              <PermissionGuard permission="professionalRecords">
                {lazyPage(<StudentDossierPage />)}
              </PermissionGuard>
            ),
          },
          {
            path: "/reports",
            element: (
              <PermissionGuard permission="professionalRecords">
                {lazyPage(<ReportsPage />)}
              </PermissionGuard>
            ),
          },
          {
            path: "/content/blog",
            element: (
              <PermissionGuard permission="institutionalContentRead">
                {lazyPage(<BlogPostsPage />)}
              </PermissionGuard>
            ),
          },
          {
            path: "/content/blog/new",
            element: (
              <PermissionGuard permission="blogWrite">
                {lazyPage(<BlogPostEditorPage />)}
              </PermissionGuard>
            ),
          },
          {
            path: "/content/blog/:postId/edit",
            element: (
              <PermissionGuard permission="blogWrite">
                {lazyPage(<BlogPostEditorPage />)}
              </PermissionGuard>
            ),
          },
          {
            path: "/content/blog/:postId",
            element: (
              <PermissionGuard permission="institutionalContentRead">
                {lazyPage(<BlogPostDetailPage />)}
              </PermissionGuard>
            ),
          },
          {
            path: "/content/regulations",
            element: (
              <PermissionGuard permission="institutionalContentRead">
                {lazyPage(<RegulationsPage />)}
              </PermissionGuard>
            ),
          },
          {
            path: "/content/regulations/new",
            element: (
              <PermissionGuard permission="userAdministration">
                {lazyPage(<RegulationEditorPage />)}
              </PermissionGuard>
            ),
          },
          {
            path: "/content/regulations/:regulationId/edit",
            element: (
              <PermissionGuard permission="userAdministration">
                {lazyPage(<RegulationEditorPage />)}
              </PermissionGuard>
            ),
          },
          {
            path: "/content/regulations/:regulationId",
            element: (
              <PermissionGuard permission="institutionalContentRead">
                {lazyPage(<RegulationDetailPage />)}
              </PermissionGuard>
            ),
          },
          {
            path: "/notifications",
            element: (
              <PermissionGuard permission="notifications">
                {lazyPage(<NotificationsPage />)}
              </PermissionGuard>
            ),
          },
          {
            path: "/account/profile",
            element: lazyPage(<ProfileSettingsPage />),
          },
          {
            path: "/account/security",
            element: lazyPage(<SecuritySettingsPage />),
          },
          {
            path: "/account/sessions",
            element: lazyPage(<AccountSessionsPage />),
          },
          {
            path: "/admin/audit",
            element: (
              <PermissionGuard permission="auditRead">
                {lazyPage(<AuditEventsPage />)}
              </PermissionGuard>
            ),
          },
          {
            path: "/admin/users",
            element: (
              <PermissionGuard permission="userAdministration">
                {lazyPage(<UserAdministrationPage />)}
              </PermissionGuard>
            ),
          },
          {
            path: "/admin/classes",
            element: (
              <PermissionGuard permission="userAdministration">
                {lazyPage(<ClassAdministrationPage />)}
              </PermissionGuard>
            ),
          },
          {
            path: "/admin/assignments",
            element: (
              <PermissionGuard permission="userAdministration">
                {lazyPage(<AssignmentAdministrationPage />)}
              </PermissionGuard>
            ),
          },
        ],
      },
      { path: "/waiting-for-role", element: <WaitingForRolePage /> },
    ],
  },
  {
    path: "/login",
    element: (
      <PublicOnlyRoute>{lazyPage(<AuthPage page="login" />)}</PublicOnlyRoute>
    ),
  },
  {
    path: "/register",
    element: (
      <PublicOnlyRoute>
        {lazyPage(<AuthPage page="register" />)}
      </PublicOnlyRoute>
    ),
  },
  {
    path: "/forgot-password",
    element: (
      <PublicOnlyRoute>
        {lazyPage(<AuthPage page="forgotPassword" />)}
      </PublicOnlyRoute>
    ),
  },
  {
    path: "/reset-password",
    element: lazyPage(<AuthPage page="resetPassword" />),
  },
  {
    path: "/verify-email",
    element: lazyPage(<AuthPage page="verifyEmail" />),
  },
  {
    path: "/account/verify",
    element: lazyPage(<AuthPage page="verifyEmail" />),
  },
  {
    path: "/account/password-reset",
    element: lazyPage(<AuthPage page="resetPassword" />),
  },
  {
    path: "/mfa",
    element: (
      <PublicOnlyRoute>{lazyPage(<AuthPage page="mfa" />)}</PublicOnlyRoute>
    ),
  },
  { path: "/forbidden", element: <LocationErrorPage /> },
  {
    path: "/unavailable",
    element: <LocationErrorPage />,
  },
  { path: "*", element: <LocationErrorPage /> },
]
