export const authQueryKeys = {
  all: ["auth"] as const,
  currentUser: () => [...authQueryKeys.all, "currentUser"] as const,
  sessions: () => [...authQueryKeys.all, "sessions"] as const,
}
