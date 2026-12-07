import { describe, expect, it } from "vitest"

import { validateBlogAttachment } from "@/features/blog/blogSchemas"

describe("blog attachment feedback", () => {
  it("accepts a supported PNG and rejects unsupported type and over-limit size", () => {
    expect(
      validateBlogAttachment(
        new File(["fictional"], "image.png", { type: "image/png" }),
      ),
    ).toBeUndefined()
    expect(
      validateBlogAttachment(
        new File(["fictional"], "image.html", { type: "text/html" }),
      ),
    ).toBe("type")
    expect(
      validateBlogAttachment(
        new File([new Uint8Array(5 * 1024 * 1024 + 1)], "large.png", {
          type: "image/png",
        }),
      ),
    ).toBe("size")
  })
})
