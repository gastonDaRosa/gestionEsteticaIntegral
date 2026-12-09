// Parámetros del ambiente actual (canadacentral, Azure for Students).
// Los secretos NO van acá: se leen de variables de entorno al desplegar.
// Si una variable no existe, el despliegue falla antes de tocar nada.
using './main.bicep'

// --- Nombres (únicos globales: Postgres y Storage) ---------------------------
param postgresServerName = 'gestion-estetica-integral'
param storageAccountName = 'esteticafront'
param containerAppsEnvironmentName = 'estetica-env-std'
param backendAppName = 'estetica-backend'
param deployIdentityName = 'gh-estetica-deploy'
param logAnalyticsWorkspaceName = 'estetica-logs'

// --- PostgreSQL ---------------------------------------------------------------
param postgresAdminLogin = 'estetica_admin'
param postgresAdminPassword = readEnvironmentVariable('POSTGRES_ADMIN_PASSWORD')
param postgresAvailabilityZone = '1'
// IPs de cada integrante para conectarse con psql/DBeaver (cambian seguido)
param postgresClientIps = []

// --- Backend -----------------------------------------------------------------
// Pasar el tag que esté corriendo, o el workflow lo pisa en el próximo push a main
param backendImage = 'ghcr.io/pablogallardoort/estetica-backend:${readEnvironmentVariable('BACKEND_IMAGE_TAG', 'latest')}'
param ghcrUsername = 'pablogallardoORT'
param ghcrPassword = readEnvironmentVariable('GHCR_PASSWORD', '')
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

// --- Mercado Pago ------------------------------------------------------------
param mpAccessToken = readEnvironmentVariable('MP_ACCESS_TOKEN')
param mpWebhookSecret = readEnvironmentVariable('MP_WEBHOOK_SECRET')
param mpApplicationId = '4884953829031547'
param mpSellerUserId = '3823648265'
param mpCurrency = 'UYU'

// --- GitHub Actions (OIDC) ---------------------------------------------------
// Formato que Azure exportó (con IDs numéricos de owner y repo).
// Los workflows usan el environment "dev" de GitHub, así que el subject es
// ...:environment:dev. El de ref:refs/heads/dev queda mientras dev siga con los
// workflows viejos; se puede sacar después de mergear feature/deploy-produccion.
param githubOidcSubjects = [
  'repo:pablogallardoORT@227494442/gestion-estetica-integral@1430344194:ref:refs/heads/dev'
  'repo:pablogallardoORT@227494442/gestion-estetica-integral@1430344194:environment:dev'
]
// false porque en el ambiente actual los roles ya se asignaron a mano
param assignDeployRoles = false
