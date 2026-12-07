import { describe, expect, it } from "vitest"

import { getNavigationGroups } from "@/app/navigation"

describe("role-aware navigation model", () => {
  it("does not expose professional or administrative destinations before role resolution", () => {
    expect(getNavigationGroups()).toEqual([])
  })

  it("shows role-specific workflows and institutional content to active roles", () => {
    expect(
      getNavigationGroups("ADMIN").flatMap((group) =>
        group.items.map((item) => item.path),
      ),
    ).toEqual([
      "/admin/users",
      "/admin/classes",
      "/admin/assignments",
      "/admin/audit",
      "/content/blog",
      "/content/regulations",
      "/notifications",
    ])
    expect(
      getNavigationGroups("PSYCHOLOGIST").flatMap((group) =>
        group.items.map((item) => item.path),
      ),
    ).toEqual([
      "/students",
      "/assessments",
      "/sessions",
      "/calendar",
      "/education-plans",
      "/documents",
      "/reports",
      "/content/blog",
      "/content/regulations",
      "/notifications",
    ])
    expect(
      getNavigationGroups("SUPPORT_TEACHER").flatMap((group) =>
        group.items.map((item) => item.path),
      ),
    ).toEqual([
      "/students",
      "/assessments",
      "/sessions",
      "/calendar",
      "/education-plans",
      "/documents",
      "/reports",
      "/content/blog",
      "/content/regulations",
      "/notifications",
    ])
    expect(
      getNavigationGroups("NO_ROLE").flatMap((group) =>
        group.items.map((item) => item.path),
      ),
    ).toEqual(["/content/blog", "/content/regulations", "/notifications"])
  })
})
