FROM node:24-alpine
WORKDIR /app
COPY package*.json ./
RUN npm ci --omit=dev --ignore-scripts --no-audit --no-fund
COPY web/server.mjs web/discovery.mjs web/
COPY target/web target/web
RUN mkdir -m 700 /app/rooms && chown node:node /app/rooms
USER node
ENV BIND=0.0.0.0 PORT=8080
EXPOSE 8080
CMD ["node","web/server.mjs"]
