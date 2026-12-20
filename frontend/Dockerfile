# syntax=docker/dockerfile:1

# Base images are pinned by digest (reproducible builds); Dependabot bumps tag and digest together.

# ---------- Build stage ----------
# Node 20 reached end of life in April 2026; 22 is the maintenance LTS the CI also uses.
FROM node:22-alpine@sha256:2dcba0c1231f6aeb65339ab6c76a46f4c1e5f697de5a48243abdcbf50edbc498 AS build
WORKDIR /app
COPY package.json package-lock.json ./
# Reproducible install from the committed lockfile; the npm cache is reused between builds.
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
COPY . .
RUN npm run build

# ---------- Runtime stage ----------
# Official nginx image (digest-pinned) made to run as the unprivileged "nginx" user. This is the
# same recipe nginxinc/nginx-unprivileged applies: no privileged port (8080), pid file (whatever
# path the base image declares: it changed from /var/run to /run) and temp
# dirs under /tmp, and the "user" directive removed (it only makes sense for a root master).
FROM nginx:alpine@sha256:15306c4d74667b1bc983f3683fd35331b2eceb1325c860df6905b568b3a0ebbb

# apk upgrade: pulls Alpine security fixes published after the base image was built
# (busybox / ssl_client flagged by Trivy).
RUN apk upgrade --no-cache \
    && sed -i '/^user /d' /etc/nginx/nginx.conf \
    && sed -i -E 's#^[[:space:]]*pid[[:space:]]+[^;]+;#pid /tmp/nginx.pid;#' /etc/nginx/nginx.conf \
    && grep -q '^pid /tmp/nginx.pid;' /etc/nginx/nginx.conf \
    && sed -i '/^http {/a \    client_body_temp_path /tmp/client_temp;\n    proxy_temp_path /tmp/proxy_temp;\n    fastcgi_temp_path /tmp/fastcgi_temp;\n    uwsgi_temp_path /tmp/uwsgi_temp;\n    scgi_temp_path /tmp/scgi_temp;' /etc/nginx/nginx.conf \
    && mkdir -p /etc/nginx/snippets \
    && chown -R nginx:nginx /var/cache/nginx /etc/nginx

COPY --from=build --chown=nginx:nginx /app/dist /usr/share/nginx/html
COPY --chown=nginx:nginx nginx.conf /etc/nginx/conf.d/default.conf
COPY --chown=nginx:nginx nginx/security-headers.conf /etc/nginx/snippets/security-headers.conf

USER nginx
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --start-period=10s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/ >/dev/null || exit 1
CMD ["nginx", "-g", "daemon off;"]
