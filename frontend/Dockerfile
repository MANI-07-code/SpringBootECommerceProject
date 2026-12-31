FROM node:24-alpine AS build
WORKDIR /web
COPY package*.json ./
RUN npm ci
COPY tsconfig.json index.html *.ts ./
COPY src src
COPY public public
RUN npm run build
FROM alpine:latest
RUN apk upgrade --no-cache && apk add --no-cache nginx
COPY nginx.conf /etc/nginx/nginx.conf
COPY --from=build /web/dist /srv
USER nginx
EXPOSE 8080
CMD ["nginx","-g","daemon off;"]
