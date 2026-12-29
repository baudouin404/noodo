# --- Etape 1 : build Angular de production ---
FROM node:22 AS build
WORKDIR /src
# Installe les dependances de maniere reproductible (package-lock.json).
COPY package*.json ./
RUN npm ci
COPY . .
# Genere le bundle production dans dist/noodo-web/browser.
RUN npm run build -- --configuration production

# --- Etape 2 : serveur nginx ---
FROM nginx:1.27-alpine
# Configuration nginx : en-tetes de securite, cache et proxy /api vers le service api:8088.
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /src/dist/noodo-web/browser /usr/share/nginx/html
EXPOSE 80
