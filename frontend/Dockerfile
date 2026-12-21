# syntax=docker/dockerfile:1
# Gün 19: önyüz imajı, çok aşamalı.
#   1) build: Node ile `npm ci` + `npm run build` (tsc + vite) → dist/
#   2) runtime: nginx (root olmayan sürüm). Node, node_modules ve kaynak kod son imaja girmez.

FROM node:22-alpine AS build
WORKDIR /app
# Önce sadece manifest: kod değişince bağımlılık katmanı yeniden kurulmaz
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
COPY . .
RUN npm run build

# nginx-unprivileged: 8080'de dinler, uid 101 ile çalışır (root değil)
FROM nginxinc/nginx-unprivileged:1.27-alpine
# /etc/nginx/templates/*.template açılışta envsubst'ten geçip conf.d'ye yazılır (API_UPSTREAM)
COPY nginx/default.conf.template /etc/nginx/templates/default.conf.template
COPY nginx/security-headers.conf /etc/nginx/snippets/security-headers.conf
COPY --chmod=0755 nginx/40-app-config.sh /docker-entrypoint.d/40-app-config.sh
COPY --from=build --chown=101:101 /app/dist /usr/share/nginx/html
ENV API_UPSTREAM=http://api-gateway:8081 \
    APP_API_MODE=http \
    APP_API_BASE_URL=/api
EXPOSE 8080
