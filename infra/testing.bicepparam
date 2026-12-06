// Parámetros del ambiente de TESTING (rama main), en el resource group
// gestion-estetica-integral-testing (canadacentral). Mismo template que dev.
// Los secretos NO van acá: se leen de variables de entorno al desplegar.
// Si una variable no existe, el despliegue falla antes de tocar nada.
using './main.bicep'

// --- Nombres (únicos globales: Postgres y Storage) ---------------------------
param postgresServerName = 'gestion-estetica-testing'
// 3 a 24 letras minúsculas/números; si está tomado, probar otro (ej. esteticatesting2)
param storageAccountName = 'esteticatesting'
param containerAppsEnvironmentName = 'estetica-env-testing'
param backendAppName = 'estetica-backend-testing'
param deployIdentityName = 'gh-estetica-deploy-testing'
param logAnalyticsWorkspaceName = 'estetica-logs-testing'
param webAppName = 'estetica-web-testing'

// --- PostgreSQL ---------------------------------------------------------------
param postgresAdminLogin = 'estetica_admin'
param postgresAdminPassword = readEnvironmentVariable('POSTGRES_ADMIN_PASSWORD')
param postgresAvailabilityZone = '1'
// IPs de cada integrante para conectarse con psql/DBeaver (cambian seguido)
param postgresClientIps = []

// --- Backend -----------------------------------------------------------------
// La primera vez, el sha de una imagen que ya exista en ghcr.io; después la pisa el workflow
param backendImage = 'ghcr.io/pablogallardoort/estetica-backend:${readEnvironmentVariable('BACKEND_IMAGE_TAG', 'latest')}'
param ghcrUsername = 'pablogallardoORT'
// La imagen es privada: en testing hace falta un PAT con read:packages
param ghcrPassword = readEnvironmentVariable('GHCR_PASSWORD')
param jwtSecret = readEnvironmentVariable('JWT_SECRET')
param googleClientId = '153310270605-62sqdq1aafogps55ureep9lnm2rhqlsi.apps.googleusercontent.com'
// Mail: Gmail con contraseña de aplicación. Sin SMTP_PASSWORD queda sin autenticación
// y los mails no salen (sirve para levantar el ambiente sin mail).
param smtpHost = 'smtp.gmail.com'
param smtpPort = 587
param smtpUsername = readEnvironmentVariable('SMTP_USERNAME', '')
param smtpPassword = readEnvironmentVariable('SMTP_PASSWORD', '')
param smtpStartTls = true
param activationFrom = readEnvironmentVariable('SMTP_USERNAME', 'no-reply@localhost')

// --- Front: nginx + WAF en contenedor, backend interno --------------------------
param frontendMode = 'container'
// Sin WEB_IMAGE_TAG se usa un nginx vacío; el workflow del front pone la imagen real
param webImage = empty(readEnvironmentVariable('WEB_IMAGE_TAG', ''))
  ? 'docker.io/nginxinc/nginx-unprivileged:1.29-alpine'
  : 'ghcr.io/pablogallardoort/estetica-web:${readEnvironmentVariable('WEB_IMAGE_TAG', '')}'
// Primero solo registra; cuando los logs no muestren falsos positivos, pasar a 'On'
param wafMode = 'DetectionOnly'
param backendActuatorProbes = true

// --- Costos y mantenimiento ---------------------------------------------------
// 0.2 GB por día ~ 6 GB por mes, cerca de la cuota gratis de Log Analytics
param logDailyQuotaGb = '0.2'
// Domingos 07:00 UTC = 04:00 en Uruguay
param postgresMaintenanceDay = 0
param postgresMaintenanceHourUtc = 7

// --- Mercado Pago ------------------------------------------------------------
// App de prueba propia de testing (cada app de MP tiene un solo webhook, el de dev
// apunta a dev). Para cobrar de verdad: credenciales de producción de la app de Leniza.
param mpAccessToken = readEnvironmentVariable('MP_ACCESS_TOKEN')
param mpWebhookSecret = readEnvironmentVariable('MP_WEBHOOK_SECRET')
param mpApplicationId = readEnvironmentVariable('MP_APPLICATION_ID')
param mpSellerUserId = readEnvironmentVariable('MP_SELLER_USER_ID')
param mpCurrency = 'UYU'

// --- GitHub Actions (OIDC) ---------------------------------------------------
// Solo el environment "testing" de GitHub puede desplegar acá
param githubOidcSubjects = [
  'repo:pablogallardoORT@227494442/gestion-estetica-integral@1430344194:environment:testing'
]
// Ambiente nuevo: el template le da los roles a la identity
param assignDeployRoles = true
