export function formatStudentName(
  lastName?: string | null,
  firstName?: string | null,
): string {
  return [lastName, firstName]
    .map((part) => part?.trim())
    .filter((part): part is string => Boolean(part))
    .join(" ")
}
