export type ProfessionalRole =
  "ADMIN" | "PSYCHOLOGIST" | "PSYCHOPEDAGOGUE" | "SUPPORT_TEACHER"
export type NavigationRole = ProfessionalRole | "NO_ROLE"
export interface NavigationItem {
  key: string
  path: string
  roles: readonly NavigationRole[]
}
export interface NavigationGroup {
  key: string
  items: NavigationItem[]
}
export function getNavigationGroups(role?: NavigationRole): NavigationGroup[] {
  let groups: NavigationGroup[] = []
  if (
    role === "PSYCHOLOGIST" ||
    role === "PSYCHOPEDAGOGUE" ||
    role === "SUPPORT_TEACHER"
  ) {
    groups = [
      {
        key: "professionals",
        items: [
          {
            key: "students",
            path: "/students",
            roles: ["PSYCHOLOGIST", "PSYCHOPEDAGOGUE", "SUPPORT_TEACHER"],
          },
          {
            key: "assessments",
            path: "/assessments",
            roles: ["PSYCHOLOGIST", "PSYCHOPEDAGOGUE", "SUPPORT_TEACHER"],
          },
          {
            key: "sessions",
            path: "/sessions",
            roles: ["PSYCHOLOGIST", "PSYCHOPEDAGOGUE", "SUPPORT_TEACHER"],
          },
          {
            key: "appointments",
            path: "/calendar",
            roles: ["PSYCHOLOGIST", "PSYCHOPEDAGOGUE", "SUPPORT_TEACHER"],
          },
          {
            key: "plans",
            path: "/education-plans",
            roles: ["PSYCHOLOGIST", "PSYCHOPEDAGOGUE", "SUPPORT_TEACHER"],
          },
          {
            key: "documents",
            path: "/documents",
            roles: ["PSYCHOLOGIST", "PSYCHOPEDAGOGUE", "SUPPORT_TEACHER"],
          },
          {
            key: "reports",
            path: "/reports",
            roles: ["PSYCHOLOGIST", "PSYCHOPEDAGOGUE", "SUPPORT_TEACHER"],
          },
        ],
      },
    ]
  } else if (role === "ADMIN") {
    groups = [
      {
        key: "administration",
        items: [
          { key: "users", path: "/admin/users", roles: ["ADMIN"] },
          { key: "classes", path: "/admin/classes", roles: ["ADMIN"] },
          { key: "assignments", path: "/admin/assignments", roles: ["ADMIN"] },
          { key: "audit", path: "/admin/audit", roles: ["ADMIN"] },
        ],
      },
    ]
  }
  if (!role) return groups
  return [
    ...groups,
    {
      key: "institutionalContent",
      items: [
        {
          key: "blog",
          path: "/content/blog",
          roles: [
            "ADMIN",
            "PSYCHOLOGIST",
            "PSYCHOPEDAGOGUE",
            "SUPPORT_TEACHER",
            "NO_ROLE",
          ],
        },
        {
          key: "regulations",
          path: "/content/regulations",
          roles: [
            "ADMIN",
            "PSYCHOLOGIST",
            "PSYCHOPEDAGOGUE",
            "SUPPORT_TEACHER",
            "NO_ROLE",
          ],
        },
        {
          key: "notifications",
          path: "/notifications",
          roles: [
            "ADMIN",
            "PSYCHOLOGIST",
            "PSYCHOPEDAGOGUE",
            "SUPPORT_TEACHER",
            "NO_ROLE",
          ],
        },
      ],
    },
  ]
}
