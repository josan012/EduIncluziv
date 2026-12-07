import AxeBuilder from "@axe-core/playwright"
import type { Page } from "@playwright/test"
import { expect, test } from "@playwright/test"

const fictionalUser = {
  id: "00000000-0000-4000-8000-000000000001",
  email: "fictional.specialist@example.invalid",
  displayName: "Fictional Specialist",
  role: "PSYCHOLOGIST",
  status: "ACTIVE",
  mfaEnabled: false,
}
const responsiveViewports = [
  { width: 360, height: 800 },
  { width: 390, height: 844 },
  { width: 768, height: 900 },
  { width: 1024, height: 900 },
  { width: 1440, height: 900 },
  { width: 1920, height: 1080 },
] as const

async function mockApi(page: Page, authenticated = false) {
  await page.route("**/api/v1/**", async (route) => {
    const pathname = new URL(route.request().url()).pathname
    if (pathname.endsWith("/users/me")) {
      await route.fulfill(
        authenticated
          ? {
              status: 200,
              contentType: "application/json",
              body: JSON.stringify(fictionalUser),
            }
          : {
              status: 401,
              contentType: "application/problem+json",
              body: JSON.stringify({ status: 401, code: "UNAUTHENTICATED" }),
            },
      )
      return
    }
    if (pathname.endsWith("/dashboard")) {
      await route.fulfill({
        status: authenticated ? 200 : 401,
        contentType: authenticated
          ? "application/json"
          : "application/problem+json",
        body: JSON.stringify(
          authenticated
            ? {
                dashboardType: "professional",
                role: "PSYCHOLOGIST",
                heading: "Fictional dashboard",
                generatedAt: "2026-01-01T00:00:00Z",
                students: { assignedTotal: 0, ces: 0, atRisk: 0, normal: 0 },
                upcomingAppointments: [],
              }
            : { status: 401, code: "UNAUTHENTICATED" },
        ),
      })
      return
    }
    if (pathname.endsWith("/notifications/unread-count")) {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: "0",
      })
      return
    }
    if (pathname.endsWith("/notifications")) {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          content: [],
          totalElements: 0,
          totalPages: 0,
          number: 0,
          size: 25,
        }),
      })
      return
    }
    if (pathname.endsWith("/audit-events")) {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          content: [],
          totalElements: 0,
          totalPages: 0,
          number: 0,
          size: 5,
        }),
      })
      return
    }
    await route.fulfill({
      status: 501,
      contentType: "application/problem+json",
      body: JSON.stringify({ status: 501, code: "TEST_ENDPOINT_NOT_MOCKED" }),
    })
  })
}

test("anonymous startup waits for current-user bootstrap and opens login", async ({
  page,
}) => {
  await mockApi(page)
  const apiRequests: Array<{ url: string; method: string }> = []
  page.on("request", (request) => {
    if (new URL(request.url()).pathname.startsWith("/api/")) {
      apiRequests.push({
        url: new URL(request.url()).pathname,
        method: request.method(),
      })
    }
  })

  await page.goto("/")

  await expect(
    page.getByRole("heading", { name: "Autentificare" }),
  ).toBeVisible()
  await expect(page).toHaveTitle("Autentificare | EduIncluziv")
  expect(apiRequests).toEqual([{ url: "/api/v1/users/me", method: "GET" }])
})

test("feature pages load on demand and the calendar chunk is deferred", async ({
  page,
}) => {
  let authenticated = false
  await page.route("**/api/v1/**", async (route) => {
    const pathname = new URL(route.request().url()).pathname
    if (pathname.endsWith("/users/me")) {
      await route.fulfill(
        authenticated
          ? {
              status: 200,
              contentType: "application/json",
              body: JSON.stringify(fictionalUser),
            }
          : {
              status: 401,
              contentType: "application/problem+json",
              body: JSON.stringify({ status: 401, code: "UNAUTHENTICATED" }),
            },
      )
    } else if (pathname.endsWith("/notifications/unread-count")) {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: "0",
      })
    } else if (pathname.endsWith("/appointments")) {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          content: [],
          totalElements: 0,
          totalPages: 0,
          number: 0,
          size: 100,
        }),
      })
    } else {
      await route.fulfill({
        status: 501,
        contentType: "application/problem+json",
        body: JSON.stringify({ status: 501, code: "TEST_ENDPOINT_NOT_MOCKED" }),
      })
    }
  })

  const scriptRequests: string[] = []
  page.on("request", (request) => {
    if (request.resourceType() === "script") scriptRequests.push(request.url())
  })

  await page.goto("/verify-email")
  await expect(page.getByRole("heading")).toBeVisible()
  expect(scriptRequests.some((url) => url.includes("AuthPages"))).toBe(true)
  expect(
    scriptRequests.some((url) =>
      /DashboardPage|CalendarPage|StudentManagementPage|ApplicationLayout/.test(
        url,
      ),
    ),
  ).toBe(false)

  authenticated = true
  await page.goto("/calendar")
  await expect(page.getByRole("heading", { name: "Calendar" })).toBeVisible()
  expect(scriptRequests.some((url) => url.includes("CalendarPage"))).toBe(true)
  expect(scriptRequests.some((url) => url.includes("ApplicationLayout"))).toBe(
    true,
  )
})

test("professional record pages remain accessible and reflow across the supported viewport set", async ({
  page,
}) => {
  test.setTimeout(120_000)
  const pageResponse = {
    content: [],
    totalElements: 0,
    totalPages: 0,
    number: 0,
    size: 25,
  }
  await page.route("**/api/v1/**", async (route) => {
    const pathname = new URL(route.request().url()).pathname
    if (pathname.endsWith("/users/me")) {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify(fictionalUser),
      })
    } else if (pathname.endsWith("/notifications/unread-count")) {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: "0",
      })
    } else if (pathname.endsWith("/sessions/statistics")) {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          numberOfSessions: 0,
          numberOfIndividualSessions: 0,
          numberOfGroupSessions: 0,
          numberOfUniqueParticipants: 0,
          totalParticipantSessionAssociations: 0,
          averageSessionParticipationsPerBeneficiary: 0,
        }),
      })
    } else if (
      ["/assessments", "/sessions", "/education-plans", "/students"].some(
        (path) => pathname.endsWith(path),
      )
    ) {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify(pageResponse),
      })
    } else {
      await route.fulfill({
        status: 501,
        contentType: "application/problem+json",
        body: JSON.stringify({ status: 501, code: "TEST_ENDPOINT_NOT_MOCKED" }),
      })
    }
  })

  const routes = [
    "/assessments",
    "/sessions",
    "/education-plans",
    "/documents",
    "/dossier",
    "/reports",
  ]
  for (const viewport of responsiveViewports) {
    await page.setViewportSize(viewport)
    for (const route of routes) {
      await page.goto(route)
      await expect(
        page.getByRole("heading", { level: 1 }).first(),
      ).toBeVisible()
      expect(
        await page.evaluate(() => document.documentElement.scrollWidth),
      ).toBe(viewport.width)
      const results = await new AxeBuilder({ page })
        .withTags(["wcag2a", "wcag2aa", "wcag21aa"])
        .analyze()
      expect(results.violations).toEqual([])
    }
  }
})

test("unknown browser routes show a recoverable not-found page", async ({
  page,
}) => {
  await mockApi(page)
  await page.goto("/unknown")

  await expect(
    page.getByRole("heading", { name: "Pagina nu a fost găsită" }),
  ).toBeVisible()
  await page.getByRole("link", { name: "Înapoi la pagina principală" }).click()
  await expect(
    page.getByRole("heading", { name: "Autentificare" }),
  ).toBeVisible()
})

test("responsive shell keeps navigation usable and has no automated accessibility violations", async ({
  page,
}) => {
  await mockApi(page, true)
  for (const viewport of responsiveViewports) {
    await page.setViewportSize(viewport)
    await page.goto("/")
    await expect(
      page.getByRole("heading", { name: "Panou profesional" }),
    ).toBeVisible()
    if (viewport.width < 1024) {
      await expect(
        page.getByRole("link", { name: "EduIncluziv" }),
      ).toBeVisible()
    } else {
      await expect(page.getByText("EduIncluziv").first()).toBeVisible()
    }
    const results = await new AxeBuilder({ page })
      .withTags(["wcag2a", "wcag2aa", "wcag21aa"])
      .analyze()
    expect(results.violations).toEqual([])
  }
  await page.setViewportSize({ width: 1440, height: 900 })
  await page.goto("/")
  await page.getByRole("button", { name: "Schimbă tema" }).click()
  await page.getByRole("menuitemradio", { name: "Temă întunecată" }).click()
  await page.waitForTimeout(200)
  const darkResults = await new AxeBuilder({ page })
    .withTags(["wcag2a", "wcag2aa", "wcag21aa"])
    .analyze()
  expect(darkResults.violations).toEqual([])

  await page.setViewportSize({ width: 1440, height: 900 })
  await page.goto("/")
  const collapseButton = page.getByRole("button", {
    name: "Restrânge bara laterală",
  })
  await expect(collapseButton).toHaveAttribute("aria-expanded", "true")
  await collapseButton.focus()
  await collapseButton.press("Enter")
  await expect(
    page.getByRole("button", { name: "Extinde bara laterală" }),
  ).toHaveAttribute("aria-expanded", "false")
  await expect(
    page
      .getByRole("navigation", { name: "Meniu principal" })
      .getByRole("link", { name: "Acasă" }),
  ).toBeVisible()

  await page.setViewportSize({ width: 375, height: 812 })
  await page.goto("/")
  const menuTrigger = page.getByRole("button", {
    name: "Deschide meniul de navigare",
  })
  await menuTrigger.focus()
  await menuTrigger.press("Enter")
  await expect(
    page.getByRole("navigation", { name: "Meniu principal" }),
  ).toBeVisible()
})

test("authentication screens call only session bootstrap until the user submits", async ({
  page,
}) => {
  await mockApi(page)
  const requests: Array<{ path: string; method: string }> = []
  page.on("request", (request) => {
    if (new URL(request.url()).pathname.startsWith("/api/"))
      requests.push({
        path: new URL(request.url()).pathname,
        method: request.method(),
      })
  })
  for (const viewport of responsiveViewports) {
    await page.setViewportSize(viewport)
    await page.goto("/login")
    const results = await new AxeBuilder({ page })
      .withTags(["wcag2a", "wcag2aa", "wcag21aa"])
      .analyze()
    expect(results.violations).toEqual([])
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth),
    ).toBe(viewport.width)
  }
  await page.setViewportSize({ width: 1440, height: 900 })
  await page.goto("/login")
  await expect(
    page.getByRole("heading", { name: "Autentificare" }),
  ).toBeVisible()
  await page.evaluate(() => {
    if (document.activeElement instanceof HTMLElement) {
      document.activeElement.blur()
    }
  })
  await page.keyboard.press("Tab")
  await expect(
    page.getByRole("link", { name: "Sari la conținut" }),
  ).toBeFocused()
  await expect(
    page.getByRole("heading", { name: "Autentificare" }),
  ).toBeVisible()
  await expect(page.getByRole("button", { name: "Conectare" })).toBeEnabled()
  expect(
    requests.every(
      (request) =>
        request.path === "/api/v1/users/me" && request.method === "GET",
    ),
  ).toBe(true)
})

test("email action links discard fragments and keep blocked flows off the API", async ({
  page,
}) => {
  await mockApi(page)
  const apiRequests: Array<{ path: string; method: string }> = []
  page.on("request", (request) => {
    if (new URL(request.url()).pathname.startsWith("/api/"))
      apiRequests.push({
        path: new URL(request.url()).pathname,
        method: request.method(),
      })
  })

  await page.goto("/reset-password?source=email#token=fictional-one-time-token")
  await expect(page).toHaveURL(/\/reset-password\?source=email$/)
  await expect(page.locator("form")).toHaveCount(1)

  await page.goto("/register")
  await expect(page.locator("form")).toHaveCount(1)
  expect(
    apiRequests.filter((request) => request.path !== "/api/v1/users/me"),
  ).toEqual([])
})

test("student registry reflows at desktop, tablet, and mobile widths", async ({
  page,
}) => {
  const student = {
    id: "00000000-0000-4000-8000-000000000031",
    registrationCode: "FICTIONAL-001",
    firstName: "Elev",
    lastName: "Fictiv",
    dateOfBirth: "2014-03-10",
    status: "CES",
    schoolClassId: "00000000-0000-4000-8000-000000000021",
    schoolClassName: "Clasa 4A",
    academicYear: "2026-2027",
    createdAt: "2026-01-01T00:00:00Z",
  }
  await page.route("**/api/v1/**", async (route) => {
    const url = new URL(route.request().url())
    if (url.pathname.endsWith("/users/me")) {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify(fictionalUser),
      })
    } else if (url.pathname.endsWith("/students")) {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          content: [student],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 25,
        }),
      })
    } else if (url.pathname.endsWith("/classes")) {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          content: [],
          totalElements: 0,
          totalPages: 0,
          number: 0,
          size: 100,
        }),
      })
    } else {
      await route.fulfill({
        status: 501,
        contentType: "application/problem+json",
        body: JSON.stringify({ status: 501, code: "TEST_ENDPOINT_NOT_MOCKED" }),
      })
    }
  })
  for (const viewport of responsiveViewports) {
    await page.setViewportSize(viewport)
    await page.goto("/students")
    await expect(
      page.getByRole("heading", { name: "Registrul elevilor" }),
    ).toBeVisible()
    await expect(page.getByText("FICTIONAL-001")).toBeVisible()
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth),
    ).toBe(viewport.width)
    const results = await new AxeBuilder({ page })
      .withTags(["wcag2a", "wcag2aa", "wcag21aa"])
      .analyze()
    expect(results.violations).toEqual([])
  }
  await page.setViewportSize({ width: 375, height: 812 })
  await page.goto("/students")
  await expect(
    page.getByRole("heading", { name: "Registrul elevilor" }),
  ).toBeVisible()
  await page.keyboard.press("Tab")
  await expect(
    page.getByRole("link", { name: "Sari la conținut" }),
  ).toBeFocused()
  await page.keyboard.press("Tab")
  await expect(
    page.getByRole("button", { name: "Deschide meniul de navigare" }),
  ).toBeFocused()
})

test("locale and theme controls persist only non-sensitive preferences", async ({
  page,
}) => {
  await mockApi(page, true)
  await page.goto("/")
  await page.getByRole("button", { name: "Schimbă limba" }).click()
  await page.getByRole("menuitemradio", { name: "English" }).click()
  await expect(
    page.getByRole("heading", { name: "Professional dashboard" }),
  ).toBeVisible()
  await page.getByRole("button", { name: "Change theme" }).click()
  await page.getByRole("menuitemradio", { name: "Dark theme" }).click()
  await expect(page.locator("html")).toHaveClass(/dark/)
  expect(await page.evaluate(() => Object.keys(localStorage).sort())).toEqual([
    "eduincluziv.language",
    "eduincluziv.theme",
  ])
})

test("calendar remains usable without horizontal page overflow at desktop, tablet, and mobile widths", async ({
  page,
}) => {
  await page.route("**/api/v1/**", async (route) => {
    const url = new URL(route.request().url())
    if (url.pathname.endsWith("/users/me")) {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify(fictionalUser),
      })
    } else if (url.pathname.endsWith("/appointments")) {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          content: [],
          totalElements: 0,
          totalPages: 0,
          number: 0,
          size: 100,
        }),
      })
    } else {
      await route.fulfill({
        status: 501,
        contentType: "application/problem+json",
        body: JSON.stringify({ status: 501, code: "TEST_ENDPOINT_NOT_MOCKED" }),
      })
    }
  })
  for (const viewport of responsiveViewports) {
    await page.setViewportSize(viewport)
    await page.goto("/calendar")
    await expect(page.getByRole("heading", { name: "Calendar" })).toBeVisible()
    await expect(page.locator(".fc-toolbar")).toBeVisible()
    expect(
      await page.evaluate(
        () => document.documentElement.scrollWidth <= window.innerWidth,
      ),
    ).toBe(true)
  }
  const results = await new AxeBuilder({ page }).analyze()
  expect(
    results.violations.filter(
      ({ impact }) => impact === "critical" || impact === "serious",
    ),
  ).toEqual([])
})

test("institutional content pages reflow at desktop, tablet, and mobile widths", async ({
  page,
}) => {
  await page.route("**/api/v1/**", async (route) => {
    const url = new URL(route.request().url())
    const base = "/api/v1"
    if (url.pathname === `${base}/users/me`) {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify(fictionalUser),
      })
    } else if (url.pathname === `${base}/notifications/unread-count`) {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: "0",
      })
    } else if (url.pathname === `${base}/blog-posts`) {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          content: [
            {
              id: "00000000-0000-4000-8000-000000000041",
              authorId: fictionalUser.id,
              title: "Noutate instituțională fictivă",
              bodyHtml: "<p>Conținut demonstrativ.</p>",
              status: "PUBLISHED",
              visibleRoles: [],
              createdAt: "2026-05-01T10:00:00Z",
              publishedAt: "2026-05-02T10:00:00Z",
              version: 0,
            },
          ],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 12,
        }),
      })
    } else if (url.pathname === `${base}/regulations`) {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          content: [
            {
              id: "00000000-0000-4000-8000-000000000042",
              title: "Ghid profesional fictiv",
              description: "Descriere demonstrativă.",
              category: "PROFESSIONAL_GUIDE",
              status: "ACTIVE",
              originalFilename: "ghid-fictiv.pdf",
              mediaType: "application/pdf",
              fileSize: 16,
              visibleRoles: ["PSYCHOLOGIST"],
              effectiveFrom: "2026-01-01",
              effectiveTo: null,
            },
          ],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 12,
        }),
      })
    } else {
      await route.fulfill({
        status: 501,
        contentType: "application/problem+json",
        body: JSON.stringify({ status: 501, code: "TEST_ENDPOINT_NOT_MOCKED" }),
      })
    }
  })

  for (const viewport of responsiveViewports) {
    await page.setViewportSize(viewport)
    await page.goto("/content/blog")
    await expect(page.getByText("Noutate instituțională fictivă")).toBeVisible()
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth),
    ).toBe(viewport.width)
    let results = await new AxeBuilder({ page })
      .withTags(["wcag2a", "wcag2aa", "wcag21aa"])
      .analyze()
    expect(results.violations).toEqual([])

    await page.goto("/content/regulations")
    await expect(page.getByText("Ghid profesional fictiv")).toBeVisible()
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth),
    ).toBe(viewport.width)
    results = await new AxeBuilder({ page })
      .withTags(["wcag2a", "wcag2aa", "wcag21aa"])
      .analyze()
    expect(results.violations).toEqual([])
  }
})

test("administrator audit filters and paged table reflow without exposing resource IDs", async ({
  page,
}) => {
  const administrator = {
    ...fictionalUser,
    email: "fictional.admin@example.invalid",
    displayName: "Fictional Administrator",
    role: "ADMIN",
  }
  await page.route("**/api/v1/**", async (route) => {
    const pathname = new URL(route.request().url()).pathname
    if (pathname.endsWith("/users/me")) {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify(administrator),
      })
    } else if (pathname.endsWith("/notifications/unread-count")) {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: "0",
      })
    } else if (pathname.endsWith("/audit-events")) {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          content: [
            {
              id: "00000000-0000-4000-8000-000000000081",
              actorUserId: "00000000-0000-4000-8000-000000000082",
              action: "USER_SUSPENDED",
              resourceType: "USER",
              resourceId: "PRIVATE-RESOURCE-ID",
              outcome: "SUCCEEDED",
              occurredAt: "2026-12-01T10:00:00Z",
            },
          ],
          totalElements: 1,
          totalPages: 1,
          number: 0,
          size: 25,
        }),
      })
    } else {
      await route.fulfill({
        status: 501,
        contentType: "application/problem+json",
        body: JSON.stringify({ status: 501, code: "TEST_ENDPOINT_NOT_MOCKED" }),
      })
    }
  })

  for (const viewport of responsiveViewports) {
    await page.setViewportSize(viewport)
    await page.goto("/admin/audit")
    await expect(
      page.getByRole("heading", { name: "Jurnal de audit" }),
    ).toBeVisible()
    await expect(page.getByText("USER_SUSPENDED")).toBeVisible()
    await expect(page.getByText("PRIVATE-RESOURCE-ID")).toHaveCount(0)
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth),
    ).toBe(viewport.width)
    const results = await new AxeBuilder({ page })
      .withTags(["wcag2a", "wcag2aa", "wcag21aa"])
      .analyze()
    expect(results.violations).toEqual([])
  }
})
