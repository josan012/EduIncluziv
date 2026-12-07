# EduIncluziv frontend

The frontend is a React/TypeScript SPA built with Vite. Its current feature scope and known backend/policy limitations are tracked in [`docs/frontend/implementation-plan.md`](../docs/frontend/implementation-plan.md). Authorization remains a Spring Security responsibility; browser persistence is limited to non-sensitive language and theme preferences.

## Requirements and local development

- Node.js 22.13 or later (the container build currently uses Node 24.23.0).
- npm matching the committed lockfile format.
- Spring Boot API at `http://127.0.0.1:8080` for authenticated workflows.

```sh
cp .env.example .env
npm ci
npm run dev
```

Vite serves `http://localhost:5173` and proxies `/api/*` to `API_PROXY_TARGET` (default `http://127.0.0.1:8080`). `VITE_API_BASE_URL=/api/v1` and `VITE_INSTITUTIONAL_TIME_ZONE=Europe/Chisinau` are public browser configuration. Never place credentials, internal secrets, or student data in `VITE_*` values.

## Quality checks

```sh
npm run typecheck
npm run lint
npm run format:check
npm run test
npm run test:e2e
npm run build
npm run test:verify
npm run api:types:check
```

Vitest/MSW requests are controlled and fail on unhandled calls. `npm run test:e2e` builds the production artifact and exercises it through Vite preview with intercepted fictional API responses; it is not live-backend evidence. Browser installation may be needed with `npx playwright install chromium`.

## Container build and local proxy profile

The multi-stage Dockerfile runs `npm ci` in a pinned Node builder and serves only `dist/` from a pinned, non-root Nginx image. Nginx forwards same-origin `/api/` requests without rewriting `/api/v1`, preserves cookies and CSRF headers, disables API caching and compression, provides SPA history fallback, and serves only hashed Vite assets with immutable caching. The runtime proxy destination is server-side `API_UPSTREAM`; it is not included in browser JavaScript. Vite source maps are disabled in the production artifact.

The repository Compose file can optionally run the frontend container while Spring Boot remains a host process:

```sh
# Copy the root .env.example to .env first, then set the local UI origin
# in FRONTEND_ORIGINS and PUBLIC_BASE_URL if testing mail links.
docker compose --profile frontend up --build -d frontend
docker compose --profile frontend ps
docker compose --profile frontend logs frontend
```

Open `http://localhost:8081`. The profile binds only to loopback. It is a local development proxy setup, not production HTTPS. For direct same-origin API checks, configure the backend's development profile to allow the active UI origin and use its documented non-production cookie setting; never disable Secure cookies outside `dev`/`test`. `PUBLIC_BASE_URL` must match the UI origin used for email links. Email action workflows remain unavailable in the UI pending the previously documented safe token handoff.

For production, build the image and run it on a private application network with `API_UPSTREAM=http://<internal-backend-service>:8080`, `FORWARDED_PROTO=https`, and `FORWARDED_PORT=443`. Terminate TLS at the approved HTTPS ingress, have that ingress overwrite forwarded headers, configure Spring to honor forwarded headers only behind the trusted proxy, use the public UI origin for `PUBLIC_BASE_URL`, and configure an exact HTTPS `FRONTEND_ORIGINS` allowlist. Do not expose the frontend proxy's backend network, PostgreSQL, SMTP, malware scanner, private file storage, actuator, or management endpoints to the public Internet. Production cookies remain HttpOnly, Secure, and SameSite=Lax. See [`docs/frontend/deployment.md`](../docs/frontend/deployment.md).

`VITE_*` values are build-time and public. `API_UPSTREAM`, `FORWARDED_PROTO`, and `FORWARDED_PORT` are runtime-only Nginx settings. Changing public UI configuration requires rebuilding the image; changing the server-side upstream requires restarting the container. No frontend environment variable is a secret store.
