import { parsePublicEnvironment } from "@/shared/config/environmentSchema"

export const environment = parsePublicEnvironment(import.meta.env)
