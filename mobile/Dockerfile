# syntax=docker/dockerfile:1.7

FROM node:20-bookworm-slim AS dev

ENV EXPO_NO_TELEMETRY=1 \
    NODE_ENV=development

WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends git curl ca-certificates \
    && rm -rf /var/lib/apt/lists/*

COPY package.json ./
RUN npm install --no-audit --no-fund

COPY . .

EXPOSE 8081 19000 19001 19002

CMD ["npx", "expo", "start", "--lan", "--port", "8081"]
