# Infraestructura en Azure (Bicep)

`main.bicep` describe un ambiente completo dentro de un resource group:
Log Analytics, Container Apps environment + backend, PostgreSQL Flexible Server,
Storage Account (frontend estático, share de comprobantes y share de fotos de servicios) y la managed identity
que usan los workflows de GitHub Actions.
`main.bicepparam` tiene los valores del ambiente de dev y `testing.bicepparam` los de testing
(rama main, resource group `gestion-estetica-integral-testing`), ambos **sin secretos**.
Para crear testing seguí `testing-paso-a-paso.md`. El diagrama de la infraestructura está en
`docs/arquitectura/infraestructura-azure.drawio` (páginas dev y testing).

El parámetro `frontendMode` elige cómo se sirve el front: `storage` (dev: static website
del Storage y backend público) o `container` (testing: Container App con nginx + WAF OWASP
que hace de proxy a `/api`, y backend interno). El template compila sin errores con
Bicep 0.49 (`az bicep build --file main.bicep`).

## Requisitos

- Azure CLI con Bicep (`az bicep install` o `az bicep upgrade`).
- Sesión iniciada: `az login` y la suscripción correcta (`az account set -s <id>`).

## Validar

```bash
az bicep build --file main.bicep
az bicep build-params --file main.bicepparam   # necesita las variables de abajo
```

## Desplegar

Los secretos se leen de variables de entorno (no se guardan en ningún archivo).

Linux / Omarchy (bash):

```bash
export POSTGRES_ADMIN_PASSWORD='...'
export JWT_SECRET='...'
export MP_ACCESS_TOKEN='...'
export MP_WEBHOOK_SECRET='...'
export BACKEND_IMAGE_TAG='<sha que está corriendo>'   # opcional, por defecto latest
export GHCR_PASSWORD='...'                              # opcional, solo si la imagen es privada
export SMTP_USERNAME='cuenta@gmail.com'                 # opcional, cuenta de Gmail que manda los mails
export SMTP_PASSWORD='...'                              # opcional, contraseña de aplicación de esa cuenta

az group create -n gestion-estetica-integral -l canadacentral   # solo la primera vez
az deployment group what-if -g gestion-estetica-integral -p main.bicepparam   # ver qué cambiaría
az deployment group create  -g gestion-estetica-integral -p main.bicepparam
```

Windows (PowerShell): igual, pero las variables se definen con
`$env:POSTGRES_ADMIN_PASSWORD = '...'`.

Al terminar, `az deployment group show -g gestion-estetica-integral -n main --query properties.outputs`
muestra `backendUrl`, `frontendUrl`, `deployIdentityClientId` y `tenantId`, que son los
valores para `VITE_API_BASE_URL` y los secretos `AZURE_CLIENT_ID` / `AZURE_TENANT_ID` de GitHub.

## Qué se limpió del export

- Se sacaron las ~600 `configurations` de Postgres que tenían el valor por defecto
  o que Azure administra solo. Queda una: `TimeZone = America/Montevideo`.
- Se sacaron los `backups` (los crea Azure), las bases de sistema (`postgres`,
  `azure_sys`, `azure_maintenance`) y las propiedades de solo lectura
  (`environmentId`, `replica`, `replicationRole`, `sku.tier` de blob/file services, etc.).
- Las reglas de firewall con IPs personales pasaron al parámetro `postgresClientIps`.
- El `customerId` fijo de Log Analytics se reemplazó por un workspace creado en el template.
- Host de Postgres, URL del frontend y account key del volumen salen de los propios
  recursos, no están escritos a mano. La URL del frontend se lee de
  `primaryEndpoints.web` porque incluye una zona (`z9`) que `environment()` no puede calcular.
- Contraseñas y tokens son parámetros `@secure()`.
- Se agregaron las asignaciones de roles de la identity (el export no las incluye).

## Cuidado al aplicarlo sobre el ambiente que ya existe

- **Contraseña de Postgres:** desplegar con otra `POSTGRES_ADMIN_PASSWORD` la cambia en el
  servidor y en el secreto del backend. Usar la misma que hoy.
- **Imagen del backend:** el template pone la imagen de `BACKEND_IMAGE_TAG`. Si no se pasa el
  sha actual, el backend vuelve a `latest` hasta el próximo deploy del workflow.
- **Credencial federada:** hoy existe una llamada `estetica` con el mismo subject. El template
  crea `github-0`; Azure no admite dos con el mismo subject, así que antes hay que borrar la vieja:
  `az identity federated-credential delete -g gestion-estetica-integral --identity-name gh-estetica-deploy -n estetica`.
- **Roles:** `assignDeployRoles = false` en el bicepparam porque ya se asignaron a mano.
  En un ambiente nuevo poner `true`.
- **Registry:** el export tenía ghcr.io con usuario y contraseña. Si `GHCR_PASSWORD` queda vacío,
  el template no configura registry y la imagen tiene que ser pública en ghcr.io.
- **Static website:** si `az bicep build` marca `staticWebsite` como propiedad desconocida,
  sacarla y habilitarlo con
  `az storage blob service-properties update --account-name esteticafront --static-website --index-document index.html --404-document index.html`.
- **Log Analytics:** el export solo traía el `customerId`, no el nombre del workspace actual.
  Poner su nombre en `logAnalyticsWorkspaceName` (`az monitor log-analytics workspace list -g gestion-estetica-integral -o table`)
  para reutilizarlo; si no, se crea `estetica-logs` y el environment pasa a mandar los logs ahí.
- Usar siempre `what-if` antes de `create`.
