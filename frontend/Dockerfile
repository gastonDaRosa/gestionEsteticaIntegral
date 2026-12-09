# ---------- Etapa 1: compilar el front ----------
FROM node:22-alpine AS build
WORKDIR /app

COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund

COPY . .
# El front llama a /api/v1 en su mismo dominio (nginx lo manda al backend),
# así que no hace falta VITE_API_BASE_URL. El client id de Google sí se hornea.
ARG VITE_GOOGLE_CLIENT_ID
ENV VITE_GOOGLE_CLIENT_ID=$VITE_GOOGLE_CLIENT_ID
RUN npm run build

# ---------- Etapa 2: nginx + WAF (ModSecurity + OWASP Core Rule Set) ----------
# Imagen oficial del proyecto OWASP CRS, nginx sin root (usuario nginx, puerto 8080)
FROM owasp/modsecurity-crs:4.31.0-nginx-alpine-202611300311

# Valores por defecto; en Azure se pasan como variables de entorno del container app
ENV MODSEC_RULE_ENGINE=DetectionOnly \
    BLOCKING_PARANOIA=1 \
    MAX_BODY_SIZE=12m \
    BACKEND=http://backend:8080 \
    BACKEND_HOST=backend \
    ACCESSLOG=/dev/stdout \
    ERRORLOG=/dev/stderr

# Reemplaza el sitio por defecto de la imagen por el nuestro
COPY nginx/default.conf.template /etc/nginx/templates/conf.d/default.conf.template
COPY nginx/estetica_backend.conf.template /etc/nginx/templates/includes/estetica_backend.conf.template

COPY --from=build /app/dist /usr/share/nginx/html

EXPOSE 8080
