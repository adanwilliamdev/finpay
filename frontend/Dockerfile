# syntax=docker/dockerfile:1

# ---------- Build stage ----------
# Same Node version the CI tests with.
FROM node:20-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
# Reproducible install from the committed lockfile; the npm cache is reused between builds.
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
COPY . .
RUN npm run build

# ---------- Runtime stage ----------
# Unprivileged nginx: runs as a non-root user and listens on 8080 (ports below 1024 need root).
FROM nginxinc/nginx-unprivileged:alpine

# Pull in Alpine security fixes published after the base image was built
# (busybox / ssl_client flagged by Trivy). Needs root; the image drops back to UID 101 below.
USER root
RUN apk upgrade --no-cache
USER 101

COPY --from=build --chown=101:101 /app/build /usr/share/nginx/html
COPY --chown=101:101 nginx.conf /etc/nginx/conf.d/default.conf
COPY --chown=101:101 nginx/security-headers.conf /etc/nginx/snippets/security-headers.conf

EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=3s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/ >/dev/null || exit 1
CMD ["nginx", "-g", "daemon off;"]
