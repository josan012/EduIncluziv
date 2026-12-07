/** Converts the backend's sanitized HTML field to inert plain text for display/editing. */
export function blogHtmlToText(bodyHtml: string | undefined): string {
  if (!bodyHtml) return ""
  const template = document.createElement("template")
  template.innerHTML = bodyHtml
  template.content
    .querySelectorAll(
      "script, style, iframe, object, embed, img, picture, video, audio, source, track, svg, math, link, meta, base",
    )
    .forEach((element) => element.remove())
  return template.content.textContent?.replace(/\s+/g, " ").trim() ?? ""
}

/** Creates only escaped paragraph markup; formatting is intentionally plain text. */
export function plainTextToHtml(bodyText: string): string {
  return bodyText
    .trim()
    .split(/\n\s*\n/)
    .map(
      (paragraph) => `<p>${escapeHtml(paragraph).replace(/\n/g, "<br>")}</p>`,
    )
    .join("")
}

function escapeHtml(value: string): string {
  return value.replace(/[&<>"']/g, (character) => {
    switch (character) {
      case "&":
        return "&amp;"
      case "<":
        return "&lt;"
      case ">":
        return "&gt;"
      case '"':
        return "&quot;"
      default:
        return "&#39;"
    }
  })
}
