# Stage 1: Build static assets
FROM node:22-alpine AS build
WORKDIR /app
COPY package*.json ./
RUN --mount=type=cache,id=npm-cache,target=/root/.npm,sharing=locked \
    npm ci --prefer-offline --fetch-retries=5 --fetch-retry-mintimeout=10000
COPY . .
RUN npm run build

# Stage 2: Serve with Nginx and proxy /api/ to the Gateway
FROM nginx:alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
CMD ["nginx", "-g", "daemon off;"]
