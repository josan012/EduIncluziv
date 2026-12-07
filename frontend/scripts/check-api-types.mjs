import { execFileSync } from "node:child_process"
import { mkdtempSync, readFileSync, rmSync } from "node:fs"
import { tmpdir } from "node:os"
import { join, resolve } from "node:path"
import { fileURLToPath } from "node:url"

const frontendRoot = resolve(fileURLToPath(new URL("..", import.meta.url)))
const temporaryDirectory = mkdtempSync(join(tmpdir(), "eduincluziv-openapi-"))
const generatedFile = join(temporaryDirectory, "schema.d.ts")

try {
  execFileSync(
    process.execPath,
    [
      resolve(frontendRoot, "node_modules/openapi-typescript/bin/cli.js"),
      resolve(frontendRoot, "../docs/openapi.json"),
      "-o",
      generatedFile,
    ],
    { cwd: frontendRoot, stdio: "inherit" },
  )
  const checkedIn = readFileSync(
    resolve(frontendRoot, "src/shared/api/generated/schema.d.ts"),
    "utf8",
  )
  const generated = readFileSync(generatedFile, "utf8")
  if (checkedIn !== generated) {
    throw new Error(
      "Generated API types are stale. Run npm run api:types and review the diff.",
    )
  }
  process.stdout.write("Generated API types match docs/openapi.json.\n")
} finally {
  rmSync(temporaryDirectory, { recursive: true, force: true })
}
