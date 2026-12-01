# Build from the repository root: docker build -f apps/web/Dockerfile --build-arg VITE_AUTH_URL=... .
FROM node:22.11.0-alpine AS build
WORKDIR /repo
RUN corepack enable
COPY package.json pnpm-lock.yaml pnpm-workspace.yaml turbo.json tsconfig.base.json ./
COPY packages ./packages
COPY apps/web ./apps/web
RUN pnpm install --frozen-lockfile --filter @crowdflow/web...
ARG VITE_AUTH_URL
ARG VITE_VENUE_URL
RUN pnpm --filter @crowdflow/web build

FROM nginx:1.27.3-alpine
COPY apps/web/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /repo/apps/web/dist /usr/share/nginx/html
EXPOSE 8080
