# Build from the repository root: docker build -f apps/web/Dockerfile .
# The image calls the API on its own origin: in AWS the same API Gateway serves the web and the API.
FROM node:22.11.0-alpine AS build
WORKDIR /repo
RUN npm install --global pnpm@9.15.4
COPY package.json pnpm-lock.yaml pnpm-workspace.yaml turbo.json tsconfig.base.json ./
COPY packages ./packages
COPY apps/web ./apps/web
RUN pnpm install --frozen-lockfile --filter @crowdflow/web...
RUN pnpm --filter @crowdflow/web build

FROM nginx:1.27.3-alpine
COPY apps/web/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /repo/apps/web/dist /usr/share/nginx/html
EXPOSE 8080
