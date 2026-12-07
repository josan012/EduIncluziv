import { describe, expect, it } from "vitest"

import { validateRegulationFile } from "@/features/regulations/regulationSchemas"

describe("regulation PDF feedback", () => {
  it("accepts a PDF-named file and rejects unsupported type and oversized files", () => {
    expect(
      validateRegulationFile(
        new File(["fictional"], "guide.pdf", { type: "application/pdf" }),
      ),
    ).toBeUndefined()
    expect(
      validateRegulationFile(
        new File(["fictional"], "guide.html", { type: "text/html" }),
      ),
    ).toBe("type")
    expect(
      validateRegulationFile(
        new File([new Uint8Array(10 * 1024 * 1024 + 1)], "large.pdf", {
          type: "application/pdf",
        }),
      ),
    ).toBe("size")
  })
})
