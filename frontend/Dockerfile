# The exact Node patch and Alpine release keep the build toolchain reproducible.
FROM node:24.23.0-alpine3.24 AS build

WORKDIR /app

COPY package.json package-lock.json ./
RUN npm ci

COPY . .

# Vite variables are public and are deliberately limited to non-secret UI
# configuration. API routing itself is configured at runtime by Nginx.
ARG VITE_API_BASE_URL=/api/v1
ARG VITE_INSTITUTIONAL_TIME_ZONE=Europe/Chisinau
ENV VITE_API_BASE_URL=${VITE_API_BASE_URL} \
    VITE_INSTITUTIONAL_TIME_ZONE=${VITE_INSTITUTIONAL_TIME_ZONE}

RUN npm run build \
    && if find dist -type f -name '*.map' -print -quit | grep -q .; then \
         echo 'Unexpected source map in production output' >&2; exit 1; \
       fi

# NGINX unprivileged listens on 8080 and runs as uid/gid 101.
FROM nginx/nginx-unprivileged:1.30.8-alpine3.24@sha256:00dd7b9d89a7683b2681184cbaa9535aa98d93d3a138ddd9ad323a16f000e35c AS runtime

ENV API_UPSTREAM=http://backend:8080 \
    FORWARDED_PROTO=https \
    FORWARDED_PORT=443 \
    NGINX_ENVSUBST_FILTER=^(API_UPSTREAM|FORWARDED_PROTO|FORWARDED_PORT)$

COPY --from=build --chown=101:101 /app/dist/ /usr/share/nginx/html/
COPY --chown=101:101 nginx/default.conf.template /etc/nginx/templates/default.conf.template
COPY --chown=101:101 nginx/security-headers.conf /etc/nginx/security-headers.conf
COPY --chown=101:101 nginx/50x.html /usr/share/nginx/html/50x.html

USER 101:101
EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=3s --start-period=5s --retries=3 \
  CMD curl --fail --silent --show-error http://127.0.0.1:8080/healthz || exit 1

STOPSIGNAL SIGQUIT
CMD ["nginx", "-g", "daemon off;"]
