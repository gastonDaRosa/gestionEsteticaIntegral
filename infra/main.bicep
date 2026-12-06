// =============================================================================
// Gestión Estética Integral - infraestructura en Azure
//
// Crea, dentro de un resource group existente:
//   - Log Analytics workspace (logs del Container Apps environment)
//   - Container Apps environment (perfil Consumption) + volumen Azure Files
//   - Container App del backend (Spring Boot, 1 réplica fija por @Scheduled)
//   - PostgreSQL Flexible Server (B1ms) + base de la app + firewall
//   - Storage Account: shares de comprobantes y fotos (+ sitio estático del
//     frontend en $web cuando frontendMode = 'storage')
//   - Con frontendMode = 'container': Container App "web" (nginx + WAF OWASP)
//     que sirve el front y manda /api al backend, que pasa a ser interno
//   - Managed identity para GitHub Actions (OIDC) + roles para desplegar
//
// Ningún secreto vive en este archivo: llegan como parámetros @secure().
// =============================================================================

targetScope = 'resourceGroup'

// ---------------------------------------------------------------------------
// Generales
// ---------------------------------------------------------------------------

@description('Región de todos los recursos. Por defecto, la del resource group (hoy canadacentral; documentarla por Ley 18.331).')
param location string = resourceGroup().location

@description('Etiquetas aplicadas a todos los recursos.')
param tags object = {
  proyecto: 'gestion-estetica-integral'
}

// ---------------------------------------------------------------------------
// Nombres
// ---------------------------------------------------------------------------

@description('Nombre del Log Analytics workspace.')
param logAnalyticsWorkspaceName string = 'estetica-logs'

@description('Nombre del Container Apps environment.')
param containerAppsEnvironmentName string = 'estetica-env-std'

@description('Nombre de la Container App del backend (también se usa como nombre del contenedor).')
param backendAppName string = 'estetica-backend'

@description('Nombre del PostgreSQL Flexible Server (único global: forma <nombre>.postgres.database.azure.com).')
param postgresServerName string

@description('Nombre de la Storage Account (único global, 3-24 minúsculas y números).')
@minLength(3)
@maxLength(24)
param storageAccountName string

@description('Nombre de la managed identity que usa GitHub Actions para desplegar.')
param deployIdentityName string = 'gh-estetica-deploy'

@description('Nombre de la Container App del front (solo con frontendMode = container).')
param webAppName string = 'estetica-web'

// ---------------------------------------------------------------------------
// Frontend
// ---------------------------------------------------------------------------

@description('storage: front en el static website del Storage y backend público (dev hoy). container: front en una Container App con nginx + WAF y backend interno.')
@allowed([
  'storage'
  'container'
])
param frontendMode string = 'storage'

@description('Imagen del front (frontendMode = container). La primera vez puede ser el placeholder: el workflow la reemplaza.')
param webImage string = 'docker.io/nginxinc/nginx-unprivileged:1.29-alpine'

@description('Modo del WAF: DetectionOnly solo registra, On bloquea, Off lo apaga.')
@allowed([
  'DetectionOnly'
  'On'
  'Off'
])
param wafMode string = 'DetectionOnly'

@description('Probes del backend contra Actuator en el puerto 8081 (requiere la imagen con management.server.port). false = probes TCP al 8080.')
param backendActuatorProbes bool = false

@description('Límite diario de ingesta de Log Analytics en GB (corta los logs al llegar). 0 = sin límite.')
param logDailyQuotaGb string = '0'

@description('Ventana de mantenimiento de Postgres: día (0 = domingo) y hora UTC de inicio. Hora < 0 = la elige Azure.')
param postgresMaintenanceDay int = 0
param postgresMaintenanceHourUtc int = -1

// ---------------------------------------------------------------------------
// PostgreSQL
// ---------------------------------------------------------------------------

@description('Usuario administrador de PostgreSQL (la app se conecta con este usuario).')
param postgresAdminLogin string = 'estetica_admin'

@secure()
@description('Contraseña del administrador de PostgreSQL. También se pasa al backend como secreto.')
param postgresAdminPassword string

@description('Versión mayor de PostgreSQL.')
param postgresVersion string = '18'

@description('Nombre de la base de datos de la aplicación.')
param postgresDatabaseName string = 'estetica_db'

@description('Zona de disponibilidad del servidor ("" = que Azure elija).')
param postgresAvailabilityZone string = ''

@description('Crea la regla 0.0.0.0 que permite conexiones desde servicios de Azure (necesaria para la Container App sin VNet).')
param postgresAllowAzureServices bool = true

@description('IPs públicas que pueden conectarse a PostgreSQL (por ejemplo, las de cada integrante para usar psql/DBeaver).')
param postgresClientIps array = []

// ---------------------------------------------------------------------------
// Backend (Container App)
// ---------------------------------------------------------------------------

@description('Imagen completa del backend. El workflow deploy-backend.yml la reemplaza en cada push a main; al re-desplegar este template, pasar el tag que esté corriendo.')
param backendImage string

@description('Usuario de ghcr.io. Solo se usa si ghcrPassword no está vacío.')
param ghcrUsername string = ''

@secure()
@description('Token (PAT con read:packages) para bajar la imagen de ghcr.io. Vacío = la imagen es pública y no se configura registry.')
param ghcrPassword string = ''

@secure()
@description('Clave para firmar los JWT del backend.')
param jwtSecret string

@description('Client ID de Google para el login con Google.')
param googleClientId string

@description('Servidor SMTP para mails de activación y recuperación de acceso (ej. smtp.gmail.com).')
param smtpHost string = 'localhost'

@description('Puerto SMTP. Gmail: 587 con STARTTLS.')
param smtpPort int = 587

@description('Usuario SMTP (para Gmail, la dirección completa de la cuenta). Vacío = sin autenticación.')
param smtpUsername string = ''

@secure()
@description('Contraseña SMTP (para Gmail, la contraseña de aplicación). Vacío = no se crea el secreto.')
param smtpPassword string = ''

@description('Activa STARTTLS en la conexión SMTP. Obligatorio para Gmail en el puerto 587.')
param smtpStartTls bool = true

@description('Remitente de los mails de activación y recuperación. Para Gmail, la misma cuenta de smtpUsername.')
param activationFrom string = 'no-reply@localhost'

@description('URL pública del frontend. Vacío = se usa el endpoint del sitio estático de la Storage Account.')
param frontendUrlOverride string = ''

@secure()
@description('Access token de Mercado Pago.')
param mpAccessToken string

@secure()
@description('Secreto para validar la firma de los webhooks de Mercado Pago.')
param mpWebhookSecret string

@description('Application ID de Mercado Pago.')
param mpApplicationId string

@description('User ID del vendedor en Mercado Pago.')
param mpSellerUserId string

@description('Moneda de los cobros en Mercado Pago.')
param mpCurrency string = 'UYU'

@description('URL base de la API de Mercado Pago.')
param mpApiBaseUrl string = 'https://api.mercadopago.com'

// ---------------------------------------------------------------------------
// Storage
// ---------------------------------------------------------------------------

@description('Nombre del file share donde el backend guarda los comprobantes de transferencia.')
param receiptsShareName string = 'comprobantes'

@description('Cuota del share de comprobantes, en GiB.')
param receiptsShareQuotaGb int = 5

@description('Nombre del file share con las fotos públicas de los servicios (separado de los comprobantes).')
param serviceImagesShareName string = 'fotos-servicios'

@description('Cuota del share de fotos de servicios, en GiB.')
param serviceImagesShareQuotaGb int = 2

// ---------------------------------------------------------------------------
// GitHub Actions (OIDC)
// ---------------------------------------------------------------------------

@description('Subjects de GitHub que pueden pedir token a la identity, uno por credencial federada. Ej: repo:<owner>/<repo>:ref:refs/heads/main')
param githubOidcSubjects array = []

@description('Asigna a la identity los roles que usan los workflows (Contributor en el RG y Storage Blob Data Contributor en la Storage Account). Poner false si ya existen asignaciones creadas a mano.')
param assignDeployRoles bool = true

// =============================================================================
// Recursos
// =============================================================================

// ---------------------------------------------------------------------------
// Logs
// ---------------------------------------------------------------------------

resource logAnalytics 'Microsoft.OperationalInsights/workspaces@2023-09-01' = {
  name: logAnalyticsWorkspaceName
  location: location
  tags: tags
  properties: {
    sku: {
      name: 'PerGB2018'
    }
    retentionInDays: 30
    workspaceCapping: {
      dailyQuotaGb: logDailyQuotaGb == '0' ? json('-1') : json(logDailyQuotaGb)
    }
  }
}

// ---------------------------------------------------------------------------
// Storage: frontend estático + comprobantes
// ---------------------------------------------------------------------------

resource storage 'Microsoft.Storage/storageAccounts@2026-06-01' = {
  name: storageAccountName
  location: location
  tags: tags
  kind: 'StorageV2'
  sku: {
    name: 'Standard_LRS'
  }
  properties: {
    accessTier: 'Hot'
    allowBlobPublicAccess: false
    allowCrossTenantReplication: false
    allowSharedKeyAccess: true // el volumen Azure Files de Container Apps usa la account key
    minimumTlsVersion: 'TLS1_2'
    publicNetworkAccess: 'Enabled'
    supportsHttpsTrafficOnly: true
    networkAcls: {
      bypass: 'AzureServices'
      defaultAction: 'Allow'
    }
    encryption: {
      keySource: 'Microsoft.Storage'
      services: {
        blob: {
          enabled: true
          keyType: 'Account'
        }
        file: {
          enabled: true
          keyType: 'Account'
        }
      }
    }
  }
}

resource blobService 'Microsoft.Storage/storageAccounts/blobServices@2026-06-01' = {
  parent: storage
  name: 'default'
  properties: {
    containerDeleteRetentionPolicy: {
      enabled: true
      days: 7
    }
    deleteRetentionPolicy: {
      enabled: true
      days: 7
    }
    // Solo con el front en el Storage. En modo container no se manda el bloque
    // (con enabled: false Azure igual intentaba configurarlo y fallaba).
    staticWebsite: frontendMode == 'storage'
      ? {
          enabled: true
          indexDocument: 'index.html'
          errorDocument404Path: 'index.html' // SPA: cualquier ruta cae en index.html
        }
      : null
  }
}

// $web solo existe con static website: crearlo sin él da "XML specified is not syntactically valid"
resource webContainer 'Microsoft.Storage/storageAccounts/blobServices/containers@2026-06-01' = if (frontendMode == 'storage') {
  parent: blobService
  name: '$web'
  properties: {
    publicAccess: 'None'
  }
}

resource fileService 'Microsoft.Storage/storageAccounts/fileServices@2026-06-01' = {
  parent: storage
  name: 'default'
  properties: {
    shareDeleteRetentionPolicy: {
      enabled: true
      days: 14
    }
  }
}

resource receiptsShare 'Microsoft.Storage/storageAccounts/fileServices/shares@2026-06-01' = {
  parent: fileService
  name: receiptsShareName
  properties: {
    accessTier: 'TransactionOptimized'
    enabledProtocols: 'SMB'
    shareQuota: receiptsShareQuotaGb
  }
}

// Fotos del catálogo: datos públicos, separados de los comprobantes (datos personales, Ley 18.331).
resource serviceImagesShare 'Microsoft.Storage/storageAccounts/fileServices/shares@2026-06-01' = {
  parent: fileService
  name: serviceImagesShareName
  properties: {
    accessTier: 'TransactionOptimized'
    enabledProtocols: 'SMB'
    shareQuota: serviceImagesShareQuotaGb
  }
}

// ---------------------------------------------------------------------------
// PostgreSQL Flexible Server
// ---------------------------------------------------------------------------

resource postgres 'Microsoft.DBforPostgreSQL/flexibleServers@2026-04-01-preview' = {
  name: postgresServerName
  location: location
  tags: tags
  sku: {
    name: 'Standard_B1ms'
    tier: 'Burstable'
  }
  properties: {
    version: postgresVersion
    administratorLogin: postgresAdminLogin
    administratorLoginPassword: postgresAdminPassword
    authConfig: {
      activeDirectoryAuth: 'Disabled'
      passwordAuth: 'Enabled'
    }
    availabilityZone: empty(postgresAvailabilityZone) ? null : postgresAvailabilityZone
    backup: {
      backupRetentionDays: 7
      geoRedundantBackup: 'Disabled'
    }
    highAvailability: {
      mode: 'Disabled'
    }
    maintenanceWindow: postgresMaintenanceHourUtc < 0
      ? {
          customWindow: 'Disabled'
        }
      : {
          customWindow: 'Enabled'
          dayOfWeek: postgresMaintenanceDay
          startHour: postgresMaintenanceHourUtc
          startMinute: 0
        }
    network: {
      publicNetworkAccess: 'Enabled'
    }
    storage: {
      autoGrow: 'Disabled'
      storageSizeGB: 32
      tier: 'P4'
      type: 'Premium_LRS'
    }
  }
}

// Único parámetro cambiado a mano en el servidor; el resto del export eran valores por defecto.
resource postgresTimeZone 'Microsoft.DBforPostgreSQL/flexibleServers/configurations@2026-04-01-preview' = {
  parent: postgres
  name: 'TimeZone'
  properties: {
    source: 'user-override'
    value: 'America/Montevideo'
  }
}

resource postgresDatabase 'Microsoft.DBforPostgreSQL/flexibleServers/databases@2026-04-01-preview' = {
  parent: postgres
  name: postgresDatabaseName
  properties: {
    charset: 'UTF8'
    collation: 'en_US.utf8'
  }
}

resource postgresAllowAzure 'Microsoft.DBforPostgreSQL/flexibleServers/firewallRules@2026-04-01-preview' = if (postgresAllowAzureServices) {
  parent: postgres
  name: 'AllowAllAzureServicesAndResourcesWithinAzureIps'
  properties: {
    startIpAddress: '0.0.0.0'
    endIpAddress: '0.0.0.0'
  }
}

// Las reglas de firewall de Postgres no se pueden crear en paralelo: @batchSize(1).
@batchSize(1)
resource postgresClientRules 'Microsoft.DBforPostgreSQL/flexibleServers/firewallRules@2026-04-01-preview' = [
  for (ip, i) in postgresClientIps: {
    parent: postgres
    name: 'client-${i}'
    properties: {
      startIpAddress: ip
      endIpAddress: ip
    }
    dependsOn: [
      postgresAllowAzure
    ]
  }
]

// ---------------------------------------------------------------------------
// Container Apps
// ---------------------------------------------------------------------------

// API preview porque es la única que expone environmentMode. Sin él, Azure hoy crea
// un environment "express", que no admite volúmenes de Azure Files.
resource containerAppsEnvironment 'Microsoft.App/managedEnvironments@2026-03-02-preview' = {
  name: containerAppsEnvironmentName
  location: location
  tags: tags
  properties: {
    environmentMode: 'WorkloadProfiles' // environment estándar (como estetica-env-std de dev)
    appLogsConfiguration: {
      destination: 'log-analytics'
      logAnalyticsConfiguration: {
        customerId: logAnalytics.properties.customerId
        sharedKey: logAnalytics.listKeys().primarySharedKey
      }
    }
    workloadProfiles: [
      {
        name: 'Consumption'
        workloadProfileType: 'Consumption'
      }
    ]
    zoneRedundant: false
  }
}

resource receiptsStorage 'Microsoft.App/managedEnvironments/storages@2026-01-01' = {
  parent: containerAppsEnvironment
  name: 'receipts'
  properties: {
    azureFile: {
      accountName: storage.name
      accountKey: storage.listKeys().keys[0].value
      shareName: receiptsShare.name
      accessMode: 'ReadWrite'
    }
  }
}

resource serviceImagesStorage 'Microsoft.App/managedEnvironments/storages@2026-01-01' = {
  parent: containerAppsEnvironment
  name: 'service-images'
  properties: {
    azureFile: {
      accountName: storage.name
      accountKey: storage.listKeys().keys[0].value
      shareName: serviceImagesShare.name
      accessMode: 'ReadWrite'
    }
  }
}

// URL del frontend: el endpoint web trae una zona (z9, z13...) que no se puede
// armar con environment().suffixes.storage, así que se lee del recurso.
var staticWebEndpoint = storage.properties.primaryEndpoints.web
var useWebApp = frontendMode == 'container'
// Los FQDN de las Container Apps se arman con el dominio del environment (y no
// leyendo las apps) para no crear una dependencia circular web <-> backend.
var envDomain = containerAppsEnvironment.properties.defaultDomain
var webFqdn = '${webAppName}.${envDomain}'
var backendInternalFqdn = '${backendAppName}.internal.${envDomain}'
var defaultFrontendUrl = useWebApp
  ? 'https://${webFqdn}'
  : (endsWith(staticWebEndpoint, '/') ? substring(staticWebEndpoint, 0, length(staticWebEndpoint) - 1) : staticWebEndpoint)
var frontendUrl = !empty(frontendUrlOverride) ? frontendUrlOverride : defaultFrontendUrl

var tcpProbes = [
  {
    type: 'Liveness'
    tcpSocket: { port: 8080 }
    periodSeconds: 10
    timeoutSeconds: 5
    failureThreshold: 3
  }
  {
    type: 'Readiness'
    tcpSocket: { port: 8080 }
    periodSeconds: 5
    timeoutSeconds: 5
    failureThreshold: 48
  }
  {
    // Spring Boot tarda en arrancar: hasta 240 s antes de darlo por caído
    type: 'Startup'
    tcpSocket: { port: 8080 }
    initialDelaySeconds: 1
    periodSeconds: 1
    timeoutSeconds: 3
    failureThreshold: 240
  }
]

// Actuator escucha en el 8081, que el ingress no publica
var actuatorProbes = [
  {
    type: 'Liveness'
    httpGet: { path: '/actuator/health/liveness', port: 8081 }
    periodSeconds: 10
    timeoutSeconds: 5
    failureThreshold: 3
  }
  {
    type: 'Readiness'
    httpGet: { path: '/actuator/health/readiness', port: 8081 }
    periodSeconds: 5
    timeoutSeconds: 5
    failureThreshold: 3
  }
  {
    type: 'Startup'
    httpGet: { path: '/actuator/health/liveness', port: 8081 }
    initialDelaySeconds: 5
    periodSeconds: 2
    timeoutSeconds: 3
    failureThreshold: 120
  }
]

var usePrivateRegistry = !empty(ghcrPassword)

// Con contraseña SMTP se guarda como secreto y se activa la autenticación.
// Sin contraseña no se crea el secreto: Container Apps no acepta secretos vacíos.
var useSmtpAuth = !empty(smtpPassword)

var smtpSecrets = useSmtpAuth
  ? [
      {
        name: 'smtp-password'
        value: smtpPassword
      }
    ]
  : []

var smtpEnv = concat(
  [
    { name: 'SMTP_HOST', value: smtpHost }
    { name: 'SMTP_PORT', value: string(smtpPort) }
    { name: 'SMTP_USERNAME', value: smtpUsername }
    { name: 'SMTP_AUTH', value: useSmtpAuth ? 'true' : 'false' }
    { name: 'SMTP_STARTTLS', value: smtpStartTls ? 'true' : 'false' }
  ],
  useSmtpAuth ? [{ name: 'SMTP_PASSWORD', secretRef: 'smtp-password' }] : []
)

var baseSecrets = [
  {
    name: 'jwt-secret'
    value: jwtSecret
  }
  {
    name: 'postgres-password'
    value: postgresAdminPassword
  }
  {
    name: 'mp-access-token'
    value: mpAccessToken
  }
  {
    name: 'mp-webhook-token'
    value: mpWebhookSecret
  }
]

var registrySecrets = usePrivateRegistry
  ? [
      {
        name: 'ghcr-password'
        value: ghcrPassword
      }
    ]
  : []

resource backend 'Microsoft.App/containerApps@2026-01-01' = {
  name: backendAppName
  location: location
  tags: tags
  properties: {
    managedEnvironmentId: containerAppsEnvironment.id
    workloadProfileName: 'Consumption'
    configuration: {
      activeRevisionsMode: 'Single'
      ingress: {
        // Con el front en contenedor, el backend solo se alcanza desde nginx
        external: !useWebApp
        targetPort: 8080
        transport: 'Auto'
        allowInsecure: false
        traffic: [
          {
            latestRevision: true
            weight: 100
          }
        ]
      }
      registries: usePrivateRegistry
        ? [
            {
              server: 'ghcr.io'
              username: ghcrUsername
              passwordSecretRef: 'ghcr-password'
            }
          ]
        : []
      secrets: concat(baseSecrets, registrySecrets, smtpSecrets)
    }
    template: {
      containers: [
        {
          name: backendAppName
          image: backendImage
          resources: {
            cpu: json('0.5')
            memory: '1Gi'
          }
          env: concat(smtpEnv, [
            { name: 'SPRING_PROFILES_ACTIVE', value: 'prod' }
            { name: 'JWT_SECRET', secretRef: 'jwt-secret' }
            { name: 'POSTGRES_HOST', value: postgres.properties.fullyQualifiedDomainName }
            { name: 'POSTGRES_DB', value: postgresDatabase.name }
            { name: 'POSTGRES_USER', value: postgresAdminLogin }
            { name: 'POSTGRES_PASSWORD', secretRef: 'postgres-password' }
            { name: 'GOOGLE_CLIENT_ID', value: googleClientId }
            { name: 'ACTIVATION_FROM', value: activationFrom }
            { name: 'ACTIVATION_BASE_URL', value: '${frontendUrl}/activar-cuenta' }
            { name: 'RECOVERY_BASE_URL', value: '${frontendUrl}/restablecer-contrasena' }
            { name: 'EMAIL_VERIFICATION_BASE_URL', value: '${frontendUrl}/verificar-correo' }
            { name: 'CORS_ALLOWED_ORIGINS', value: frontendUrl }
            { name: 'MP_ACCESS_TOKEN', secretRef: 'mp-access-token' }
            { name: 'MP_WEBHOOK_SECRET', secretRef: 'mp-webhook-token' }
            { name: 'MP_APPLICATION_ID', value: mpApplicationId }
            { name: 'MP_SELLER_USER_ID', value: mpSellerUserId }
            { name: 'MP_RETURN_BASE_URL', value: frontendUrl }
            { name: 'MP_CURRENCY', value: mpCurrency }
            { name: 'MP_API_BASE_URL', value: mpApiBaseUrl }
          ])
          probes: backendActuatorProbes ? actuatorProbes : tcpProbes
          volumeMounts: [
            {
              volumeName: 'receipts-vol'
              mountPath: '/app/uploads/receipts'
            }
            {
              volumeName: 'service-images-vol'
              mountPath: '/app/uploads/service-images'
            }
          ]
        }
      ]
      // Exactamente 1 réplica: los jobs @Scheduled no deben correr duplicados.
      scale: {
        minReplicas: 1
        maxReplicas: 1
      }
      volumes: [
        {
          name: 'receipts-vol'
          storageType: 'AzureFile'
          storageName: receiptsStorage.name
        }
        {
          name: 'service-images-vol'
          storageType: 'AzureFile'
          storageName: serviceImagesStorage.name
        }
      ]
    }
  }
}

// ---------------------------------------------------------------------------
// Front en contenedor: nginx + WAF (ModSecurity + OWASP CRS)
// ---------------------------------------------------------------------------

resource web 'Microsoft.App/containerApps@2026-01-01' = if (useWebApp) {
  name: webAppName
  location: location
  tags: tags
  properties: {
    managedEnvironmentId: containerAppsEnvironment.id
    workloadProfileName: 'Consumption'
    configuration: {
      activeRevisionsMode: 'Single'
      ingress: {
        external: true
        targetPort: 8080
        transport: 'Auto'
        allowInsecure: false
        traffic: [
          {
            latestRevision: true
            weight: 100
          }
        ]
      }
      registries: usePrivateRegistry
        ? [
            {
              server: 'ghcr.io'
              username: ghcrUsername
              passwordSecretRef: 'ghcr-password'
            }
          ]
        : []
      secrets: registrySecrets
    }
    template: {
      containers: [
        {
          name: webAppName
          image: webImage
          resources: {
            cpu: json('0.25')
            memory: '0.5Gi'
          }
          env: [
            { name: 'BACKEND', value: 'https://${backendInternalFqdn}' }
            { name: 'BACKEND_HOST', value: backendInternalFqdn }
            { name: 'MODSEC_RULE_ENGINE', value: wafMode }
            { name: 'MAX_BODY_SIZE', value: '12m' }
          ]
          // TCP para que también ande con la imagen placeholder del primer despliegue
          probes: [
            {
              type: 'Liveness'
              tcpSocket: { port: 8080 }
              periodSeconds: 10
              timeoutSeconds: 5
              failureThreshold: 3
            }
            {
              type: 'Readiness'
              tcpSocket: { port: 8080 }
              periodSeconds: 5
              timeoutSeconds: 3
              failureThreshold: 3
            }
          ]
        }
      ]
      // 1 réplica: el límite de pedidos por IP se cuenta en memoria de cada réplica
      scale: {
        minReplicas: 1
        maxReplicas: 1
      }
    }
  }
}

// ---------------------------------------------------------------------------
// Identity para GitHub Actions (OIDC)
// ---------------------------------------------------------------------------

resource deployIdentity 'Microsoft.ManagedIdentity/userAssignedIdentities@2023-01-31' = {
  name: deployIdentityName
  location: location
  tags: tags
}

// Las credenciales federadas tampoco admiten escrituras en paralelo.
@batchSize(1)
resource federatedCredentials 'Microsoft.ManagedIdentity/userAssignedIdentities/federatedIdentityCredentials@2023-01-31' = [
  for (subject, i) in githubOidcSubjects: {
    parent: deployIdentity
    name: 'github-${i}'
    properties: {
      issuer: 'https://token.actions.githubusercontent.com'
      subject: subject
      audiences: [
        'api://AzureADTokenExchange'
      ]
    }
  }
]

// IDs fijos de roles integrados de Azure
var contributorRoleId = subscriptionResourceId('Microsoft.Authorization/roleDefinitions', 'b24988ac-6180-42a0-ab88-20f7382dd24c')
var storageBlobDataContributorRoleId = subscriptionResourceId('Microsoft.Authorization/roleDefinitions', 'ba92f5b4-2d11-453d-a403-e96b0029c9fe')

// deploy-backend.yml: az containerapp update
resource deployRgContributor 'Microsoft.Authorization/roleAssignments@2022-04-01' = if (assignDeployRoles) {
  name: guid(resourceGroup().id, deployIdentity.id, contributorRoleId)
  properties: {
    principalId: deployIdentity.properties.principalId
    principalType: 'ServicePrincipal'
    roleDefinitionId: contributorRoleId
  }
}

// deploy-frontend.yml: az storage blob upload-batch --auth-mode login
resource deployBlobContributor 'Microsoft.Authorization/roleAssignments@2022-04-01' = if (assignDeployRoles) {
  scope: storage
  name: guid(storage.id, deployIdentity.id, storageBlobDataContributorRoleId)
  properties: {
    principalId: deployIdentity.properties.principalId
    principalType: 'ServicePrincipal'
    roleDefinitionId: storageBlobDataContributorRoleId
  }
}

// =============================================================================
// Salidas (para configurar GitHub y el frontend)
// =============================================================================

// Con frontendMode = container es la URL interna (solo accesible desde el environment)
output backendUrl string = 'https://${backend.properties.configuration.ingress.fqdn}'
output frontendUrl string = frontendUrl
output webAppName string = useWebApp ? webAppName : ''
output postgresHost string = postgres.properties.fullyQualifiedDomainName
output storageAccountName string = storage.name
output deployIdentityClientId string = deployIdentity.properties.clientId
output tenantId string = tenant().tenantId
