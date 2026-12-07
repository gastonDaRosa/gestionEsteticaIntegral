# Ambiente de testing (rama main) paso a paso

Testing es un ambiente nuevo, en su propio resource group, creado con el mismo
`main.bicep` que dev y el archivo `testing.bicepparam`. Tiene la seguridad que va a
tener producción:

- **Front en contenedor** (`estetica-web-testing`): nginx con el front compilado,
  headers de seguridad (CSP, HSTS, X-Frame-Options…), límite de pedidos por IP en
  `/api/v1/auth/*` y WAF **ModSecurity + OWASP Core Rule Set**. nginx manda `/api` al backend.
- **Backend interno** (`estetica-backend-testing`): no tiene URL pública, solo se llega
  desde nginx. Actuator responde en el puerto 8081, que tampoco es público, y Azure lo
  usa para las probes.
- Front y back en el **mismo dominio**: sin CORS, y listo para pasar el JWT a cookies.
- Log Analytics con **límite diario**, Postgres con **ventana de mantenimiento** de madrugada,
  **alerta de presupuesto** y **Dependabot**.

| | dev | testing |
|---|---|---|
| Resource group | `gestion-estetica-integral` | `gestion-estetica-integral-testing` |
| Front | Storage `esteticafront` ($web) | Container App `estetica-web-testing` |
| Backend | `estetica-backend` (público) | `estetica-backend-testing` (interno) |
| Postgres | `gestion-estetica-integral` | `gestion-estetica-testing` |
| Storage (comprobantes y fotos) | `esteticafront` | `esteticatesting` |
| Environment de Container Apps | `estetica-env-std` | `estetica-env-testing` |
| Identity de los workflows | `gh-estetica-deploy` | `gh-estetica-deploy-testing` |
| Environment de GitHub | `dev` | `testing` |

Los cambios de código (imagen del front, Actuator, workflows) entraron a dev con el PR #175.
Hacé los pasos en este orden para que dev no deje de desplegar.

---

## 0. Suscripción de testing (de un compañero)

Azure for Students permite **un solo Container Apps environment por suscripción**, y el
de la tuya ya lo usa dev. Por eso testing va en la suscripción de Analía o de Gaston:
queda aislado de dev y usa el crédito de esa cuenta. Las tres cuentas son del mismo
tenant de ORT, así que alcanza con que te den permisos.

**Lo que hace tu compañero (una vez).** Te crea el resource group y te da *Owner* solo
sobre ese grupo (permiso mínimo: no ves ni tocás el resto de su cuenta). Registrar los
proveedores es a nivel de suscripción, por eso también lo hace él. Desde la Cloud Shell
del portal o su `az`:

```bash
az group create -n gestion-estetica-integral-testing -l canadacentral   # si falla, otra región permitida

for p in Microsoft.App Microsoft.DBforPostgreSQL Microsoft.OperationalInsights \
         Microsoft.ManagedIdentity Microsoft.Storage; do az provider register -n $p; done

az role assignment create --role Owner \
  --assignee <tu mail de ORT> \
  --scope $(az group show -n gestion-estetica-integral-testing --query id -o tsv)

az account show --query id -o tsv   # el ID de su suscripción: te lo pasa
```

Esos comandos son de bash: funcionan en la **Cloud Shell del portal** (ícono `>_` arriba,
elegir *Bash*) aunque tu compañero use Windows. Si prefiere PowerShell en su máquina:

```powershell
az group create -n gestion-estetica-integral-testing -l canadacentral

"Microsoft.App","Microsoft.DBforPostgreSQL","Microsoft.OperationalInsights",
"Microsoft.ManagedIdentity","Microsoft.Storage" | ForEach-Object { az provider register -n $_ }

$rg = az group show -n gestion-estetica-integral-testing --query id -o tsv
az role assignment create --role Owner --assignee <tu mail de ORT> --scope $rg

az account show --query id -o tsv
```

Con Owner del grupo alcanza: todo el Bicep trabaja dentro del resource group, incluidas
las asignaciones de roles de la identity de los workflows.

**Lo que hacés vos:**

```bash
az login                                  # si la sesión es vieja, para ver la suscripción nueva
az account set -s <id de su suscripción>
az account show --query "{nombre:name, id:id}" -o table   # confirmá que estás parado ahí
az group show -n gestion-estetica-integral-testing -o table # tenés que ver el grupo
```

> **Ojo con `az account set`:** los comandos de dev (paso 1 y el `az containerapp show`
> del paso 3) van en **tu** suscripción, y los de testing en la de tu compañero.
> Antes de cada bloque, mirá en cuál estás con `az account show`.

## 1. Credencial para el environment `dev` (antes de mergear)

Con el cambio en los workflows, GitHub ya no le dice a Azure "soy la rama dev", sino
"soy el environment dev". La identity de dev tiene que aceptar eso también:

```bash
az identity federated-credential create \
  -g gestion-estetica-integral --identity-name gh-estetica-deploy \
  -n github-environment-dev \
  --issuer https://token.actions.githubusercontent.com \
  --audiences api://AzureADTokenExchange \
  --subject 'repo:pablogallardoORT@227494442/gestion-estetica-integral@1430344194:environment:dev'
```

En PowerShell es igual, pero cada línea termina en `` ` `` en vez de `\`.

## 2. Mergear `feature/deploy-testing` a dev (hecho: PR #175)

Qué trae:
- `frontend/Dockerfile` y `frontend/nginx/`: la imagen del front (nginx + WAF).
- `application-prod.yml`: Actuator en el puerto 8081 con `liveness` y `readiness`.
- `SecurityConfig`: deja pasar `/actuator/health/**`.
- Los workflows eligen el environment según la rama. El del front construye la
  imagen cuando `FRONTEND_MODE = container`.
- `.github/dependabot.yml`: PRs mensuales contra dev.

**Dev no cambia:** sigue con el front en el storage, porque `FRONTEND_MODE` no está definido.
El merge a dev dispara solos *Deploy backend* y *Deploy frontend*, porque trae cambios en
`backend/`, `frontend/` y en los workflows. Revisá en Actions que los dos terminen en verde:
eso confirma que la credencial del paso 1 funciona y que dev sigue andando.

## 3. Crear la infraestructura de testing

Desde la carpeta `infra/`. Antes, anotá la imagen del backend que corre hoy en dev,
porque la primera vez testing arranca con esa. Este comando va en **tu** suscripción:

```bash
az account set -s <tu suscripción>
az containerapp show -g gestion-estetica-integral -n estetica-backend \
  --query "properties.template.containers[0].image" -o tsv
# ghcr.io/pablogallardoort/estetica-backend:<sha>  ->  copiá el <sha>
```

> Ojo: tiene que ser una imagen construida **después** del merge del paso 2, porque
> las probes de testing le piden Actuator en el puerto 8081. Si la imagen es anterior,
> el backend no va a quedar "sano".

Usá secretos **nuevos** para testing, no los de dev. Para generar uno: `openssl rand -base64 48`.

```bash
export POSTGRES_ADMIN_PASSWORD='...'   # nueva
export JWT_SECRET='...'                # nuevo, de 32 caracteres o más
export MP_ACCESS_TOKEN='...'           # de la app de prueba de testing (no la de dev)
export MP_WEBHOOK_SECRET='...'         # clave secreta del webhook de esa app
export MP_APPLICATION_ID='...'         # número de aplicación de esa app
export MP_SELLER_USER_ID='...'         # usuario vendedor: los últimos dígitos del access token
export BACKEND_IMAGE_TAG='<sha>'
export GHCR_PASSWORD='...'             # PAT clásico con read:packages
# WEB_IMAGE_TAG no hace falta la primera vez: arranca con un nginx vacío

az account set -s <suscripción de tu compañero>
# el resource group ya lo creó tu compañero en el paso 0
az bicep build --file main.bicep
az deployment group what-if -g gestion-estetica-integral-testing -p testing.bicepparam
az deployment group create  -g gestion-estetica-integral-testing -p testing.bicepparam
```

Si falla porque `esteticatesting` o `gestion-estetica-testing` ya existen (son nombres
únicos en todo Azure), cambialos en `testing.bicepparam` y volvé a correr.

Salidas que vas a necesitar:

```bash
az deployment group show -g gestion-estetica-integral-testing -n main \
  --query properties.outputs -o json
```

`frontendUrl` es la URL pública de testing. `deployIdentityClientId` va a GitHub.
`backendUrl` es la URL interna: desde afuera no responde, y eso es lo esperado.

## 4. Environment `testing` en GitHub

Repo → **Settings → Environments → New environment** → `testing`.

- **Deployment branches and tags:** *Selected branches* → `main`.
- **Required reviewers** (opcional): vos.
- **Environment secrets:**
  - `AZURE_CLIENT_ID` = `deployIdentityClientId`.
  - `AZURE_SUBSCRIPTION_ID` = el ID de la suscripción de tu compañero. Pisa al del repo,
    que es la tuya. `AZURE_TENANT_ID` no hace falta: es el mismo tenant de ORT.
- **Environment variables:**

| Variable | Valor |
|---|---|
| `FRONTEND_MODE` | `container` |
| `FRONTEND_CONTAINER_APP` | `estetica-web-testing` |
| `AZURE_RESOURCE_GROUP` | `gestion-estetica-integral-testing` |
| `BACKEND_CONTAINER_APP` | `estetica-backend-testing` |
| `VITE_GOOGLE_CLIENT_ID` | el mismo que el del repo |

`VITE_API_BASE_URL` y `FRONTEND_STORAGE_ACCOUNT` **no** van: el front llama a `/api/v1`
en su propio dominio.

**Paquete nuevo en GHCR:** la primera vez que corra el workflow del front se crea el
paquete `estetica-web`. Entrá a GitHub → tu perfil → *Packages* → `estetica-web` →
*Package settings* y fijate que el repo tenga acceso de Actions (*Write*), igual que
`estetica-backend`.

## 5. Google y Mercado Pago

- **Google Cloud Console** → Credenciales → cliente OAuth → *Orígenes de JavaScript
  autorizados* → agregar `frontendUrl` (sin barra al final).
- **Mercado Pago:** testing usa su **propia app de prueba**, distinta de la de dev, porque
  cada app tiene un solo webhook. En esa app → *Webhooks* → *Modo de prueba*:
  URL `<frontendUrl>/api/v1/webhooks/mercado-pago/orders` (con `/orders` al final) y
  evento **Order (Mercado Pago)**. Sus credenciales son las `MP_*` del paso 3.

## 6. Pasar main a testing

PR de `dev` a `main` y merge. Se corren *Deploy backend* y *Deploy frontend* hacia
`testing` (aprobalos en Actions si pusiste revisor). Si no hubo cambios en `backend/` o
`frontend/`, corrélos a mano eligiendo `main`.

La base arranca vacía: Flyway crea todo. Para hacerte ADMIN:

```bash
az postgres flexible-server firewall-rule create -g gestion-estetica-integral-testing \
  -n gestion-estetica-testing -r mi-ip --start-ip-address <tu ip> --end-ip-address <tu ip>
# ...el mismo SQL que usaste en dev, y después:
az postgres flexible-server firewall-rule delete -g gestion-estetica-integral-testing \
  -n gestion-estetica-testing -r mi-ip --yes
```

## 7. Alertas de presupuesto

Portal → **Cost Management → Budgets → Add**. Una en tu suscripción (dev) y otra con
alcance en el resource group de testing (la podés crear vos con tu Owner del grupo).
Por ejemplo USD 15 por mes, con avisos al 50 %, 80 % y 100 % a tu mail y al de tu
compañero. No cuesta nada y avisa antes de que se acabe el crédito.

## 8. Comprobar

- `<frontendUrl>` abre, el login con Google anda y se puede reservar.
- `<frontendUrl>/api/v1/catalog/public/services` responde (pasa por nginx).
- `<frontendUrl>/actuator/health` da **404**, y la URL del backend no responde desde afuera.
- Subir un comprobante y verlo desde el panel.
- Headers: `curl -I <frontendUrl>` tiene que mostrar `Content-Security-Policy`,
  `Strict-Transport-Security` y `X-Frame-Options`.
- Límite: 10 logins fallidos seguidos desde la misma IP terminan en **429**.
- WAF: `<frontendUrl>/api/v1/catalog/public/services?q=<script>` responde normal
  (modo detección), pero queda registrado en los logs:

```bash
az containerapp logs show -g gestion-estetica-integral-testing -n estetica-web-testing --tail 50
```

---

## WAF: de detección a bloqueo

1. Usá testing normalmente unas semanas: reservas, pagos, subida de comprobantes y fotos, panel.
2. En Log Analytics buscá lo que el WAF habría bloqueado:
   ```kusto
   ContainerAppConsoleLogs_CL
   | where ContainerAppName_s == "estetica-web-testing" and Log_s has "transaction"
   | project TimeGenerated, Log_s
   ```
3. Si aparece algo legítimo (falso positivo), se agrega una excepción para esa regla y esa ruta.
4. Cuando no haya falsos positivos, cambiá `wafMode = 'On'` en `testing.bicepparam` y
   volvé a desplegar. Lo probé en local: en modo `On` bloquea XSS e inyección SQL con 403
   y deja pasar el login con JSON y la subida de archivos.

## Volver a aplicar el Bicep más adelante

Pasá siempre `BACKEND_IMAGE_TAG` y `WEB_IMAGE_TAG` con los sha que estén corriendo.
Si no, el backend y el front vuelven a la imagen inicial hasta el próximo deploy. Y usá
`what-if` antes de `create`.

## Si el login a Azure falla en el workflow

El error `AADSTS700213` / `AADSTS70021` muestra el *subject* exacto que mandó GitHub.
Si no coincide con el de la credencial, creala con ese valor (comando del paso 1, con
la identity de testing si falla testing).

## Pendientes conocidos

- **Mail:** usa Gmail (`smtp.gmail.com:587`). Sin `SMTP_USERNAME` y `SMTP_PASSWORD` el
  ambiente levanta igual, pero los mails de invitación y recuperación no salen.
- **Dominio propio (opcional):** se agrega en `estetica-web-testing` → *Custom domains*,
  con un CNAME y un TXT `asuid`. El certificado administrado es gratis. Después hay que
  actualizar Google y Mercado Pago con el dominio nuevo.
- **Firewall de Postgres:** sigue abierto a "servicios de Azure". Cerrarlo del todo
  requiere una red virtual (VNet), que cuesta más. Se compensa con una contraseña fuerte y SSL.
- **Costo:** testing sale del crédito de tu compañero: un Postgres B1ms (si es el único
  de su cuenta, entra en los 12 meses gratis de estudiante), el backend y un contenedor de
  0.25 vCPU para nginx. Si su cuenta de estudiante vence o se queda sin crédito, testing se
  apaga: tenelo en cuenta para la defensa.
- **Ley 18.331:** documentar que los datos quedan en Canadá Central.
