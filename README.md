# Gestión Estética Integral (`gestion-estetica-integral`)

Documentación completa: [índice por tema](docs/README.md).

Administración de servicios (CU19): [alcance, API y pruebas](docs/funcionalidades/issue-9-services.md).
Administración de usuarios y roles (CU06): [decisiones, configuración, API y pruebas](docs/funcionalidades/issue-13-users.md).
Pruebas manuales: [crear usuarios demo de distintos roles en desarrollo](docs/desarrollo/demo-users.md).
Disponibilidad de agenda (CU20): [alcance, API, integración y pruebas](docs/funcionalidades/issue-10-agenda.md).
Configuración inicial de profesionales y servicios reservables: [alcance y API](docs/funcionalidades/professional-service-availability.md).

**Estética y Salud Leniza Acuña · Sistema de Gestión de Reservas, Pagos, Cuponeras y Fichas de Clientes**

- **Equipo de Desarrollo**: Analía López, Pablo Gallardo, Gastón Da Rosa
- **Cliente**: Estética y Salud Leniza Acuña

---

## 1. Arquitectura y Estructura del Monorepo (Enfoque Híbrido)

El proyecto implementa un **backend monolítico modular** en **Java 25 + Spring Boot 4.1**, una aplicación web responsiva (**mobile-first**) en **React + Vite**, persistencia en **PostgreSQL 16** y orquestación de flujos multicanal (WhatsApp) mediante **n8n**.

Para combinar claridad en el modelo relacional con separación por áreas de negocio, el backend utiliza una **estructura híbrida**:
- **`domain/` y `repository/` unificados**: todas las entidades JPA (`@Entity`) del Modelo Entidad-Relación y sus repositorios viven en un solo lugar, facilitando las relaciones entre conceptos sin dependencias circulares.
- **Módulos funcionales (`identity`, `clients`, `catalog`, `bookings`, `payments`, `vouchers`, `notifications`, `reports`, `shared`)**: cada módulo agrupa los casos de uso (`controller/`, `service/` y `dto/`) correspondientes a su área del negocio.

La agenda del centro y las reservas se implementan en `bookings/`; los comprobantes, su revisión y la configuración bancaria, en `payments/`. Cada módulo separa `controller/`, `service/` y `dto/`. La entidad `AgendaConfiguration` y su valor persistido `AgendaDefinition` pertenecen a `domain/`, sus repositorios a `repository/` y la configuración del reloj a `shared/config/`.

```text
gestion-estetica-integral/
├── docs/                     # Documentación centralizada (ver docs/README.md)
├── .vscode/                  # Configuración compartida de Visual Studio Code
│   ├── extensions.json       # Las 6 extensiones esenciales para el equipo
│   ├── settings.json         # Formateo automático, ESLint y Java 25
│   ├── launch.json           # Perfiles de depuración (Backend, Frontend y Full Stack)
│   └── tasks.json            # Tareas rápidas de VS Code (Docker, Maven, Vite, Tests)
├── backend/                  # API REST en Java 25 + Spring Boot 4.1 + Maven
│   ├── src/main/java/com/gestionesteticaintegral/
│   │   ├── EsteticaApplication.java
│   │   ├── domain/           # Capa de Dominio Unificada (Entidades JPA y Enums del MER)
│   │   ├── repository/       # Capa de Persistencia Unificada (Interfaces JpaRepository)
│   │   ├── identity/         # Módulo 1: Login, Registro, Roles y Google OAuth (CU03-CU07)
│   │   ├── clients/          # Módulo 2: Clientes, Ficha Previa y Ficha Clínica (CU05, CU08-CU10, CU33-CU34)
│   │   ├── catalog/          # Módulo 3: Servicios, Disponibilidad y FAQs (CU01, CU19-CU20, CU35-CU37)
│   │   ├── bookings/         # Módulo 4: Reservas, Retenciones (12h/24h) y Agenda (CU02, CU13-CU15, CU24, CU28-CU32)
│   │   ├── payments/         # Módulo 5: Mercado Pago, Transferencias e Incidencias (CU11-CU12, CU21, CU23, CU25, CU45)
│   │   ├── vouchers/         # Módulo 6: Packs, Cuponeras y Movimientos de Sesiones (CU16-CU18, CU22, CU26-CU27, CU47-CU48)
│   │   ├── notifications/    # Módulo 7: Notificaciones, Recordatorios y Webhooks n8n/WhatsApp (CU38-CU39, CU42, CU49-CU50)
│   │   ├── reports/          # Módulo 8: Indicadores y Reportes Detallados (CU40-CU41)
│   │   └── shared/           # Módulo 9: Seguridad, CORS, Auditoría y Excepciones Globales
│   └── src/main/resources/application.yml
├── frontend/                 # Aplicación Web React 18 + JavaScript + Vite + ESLint
│   ├── src/
│   │   ├── api/              # Cliente HTTP hacia el backend
│   │   ├── components/       # Componentes reutilizables (PascalCase)
│   │   ├── hooks/            # Custom hooks (prefijo "use")
│   │   ├── pages/            # Vistas de Cliente y Panel Administrativo
│   │   └── styles/           # Estilos globales e identidad visual
│   └── eslint.config.js      # Reglas de análisis estático (SQA Sección 2.10.3)
├── docker/                   # Infraestructura de desarrollo local
│   ├── docker-compose.yml    # PostgreSQL 16 (puerto 5432) + n8n (puerto 5678)
│   └── init-db/01-init.sql   # Inicialización de extensión UUID y zona horaria
├── .editorconfig             # Consistencia de indentación y saltos de línea LF
├── .gitattributes            # Normalización multiplataforma de saltos de línea en Git
├── .env.example              # Plantilla de variables de entorno
└── .gitignore
```

---

## 2. Requisitos Previos en tu Máquina

1. **Java JDK 25 LTS** ([Adoptium Temurin 25 LTS](https://adoptium.net/) u Oracle JDK 25)
2. **Maven 3.9+** (o usar el soporte integrado de la extensión de VS Code)
3. **Node.js 20 LTS o 22 LTS** ([nodejs.org](https://nodejs.org/))
4. **Docker Desktop** (para levantar PostgreSQL y n8n sin instalarlos manualmente)
5. **Visual Studio Code**

---

## 3. Cómo Configurar Visual Studio Code (Paso a Paso)

1. Abrí VS Code y seleccioná **File -> Open Folder...** eligiendo la carpeta raíz del repositorio (`gestion-estetica-integral`).
2. Apenas abra el proyecto, abajo a la derecha aparecerá un cartel: *"This workspace has extension recommendations"*. Hacé clic en **Install All** (o presioná `Ctrl+Shift+X`, escribí `@recommended` en el buscador de extensiones e instalalas todas).
3. El proyecto ya incluye el archivo `.env` creado a partir de `.env.example` para desarrollo local.

---

## 4. Cómo Levantar el Entorno de Desarrollo

Podés ejecutar cualquiera de estas acciones desde la terminal o directamente desde VS Code presionando `Ctrl+Shift+P` -> **Tasks: Run Task**:

### Paso 1: Levantar PostgreSQL y n8n con Docker
```bash
docker compose -f docker/docker-compose.yml up -d
```
- **PostgreSQL**: disponible en `localhost:5432` (BD: `estetica_db`, Usuario: `estetica_admin`, Pass: `estetica_dev_pass`)
- **n8n**: panel web disponible en [http://localhost:5678](http://localhost:5678)

### Paso 2: Levantar el Backend (Spring Boot)
Desde la pestaña **Run and Debug** (`Ctrl+Shift+D`) de VS Code, elegí **"Backend: Spring Boot API (Port 8080)"** y presioná `F5`, o por terminal:
```bash
cd backend
mvn spring-boot:run
```
- Podés verificar que responde abriendo [http://localhost:8080/api/v1/health](http://localhost:8080/api/v1/health).

### Paso 3: Levantar el Frontend (React + Vite)
```bash
cd frontend
npm install
npm run dev
```
- La aplicación web abrirá en [http://localhost:5173](http://localhost:5173) (con proxy automático hacia `/api` en el puerto `8080`).

---

## 5. Convenciones de Calidad (SQA - Sección 2.10.3) y Git (SCM - Sección 2.10.4)

- **Idioma del código**: Nombres descriptivos en **inglés** para clases, métodos, variables, componentes y tablas; sin abreviaturas ambiguas.
- **Java**:
  - Clases e interfaces: `PascalCase`
  - Métodos, atributos y variables: `camelCase`
  - Constantes: `UPPER_SNAKE_CASE`
- **React / JavaScript**:
  - Componentes: `PascalCase` (validado automáticamente por ESLint)
  - Funciones y variables: `camelCase`
  - Hooks personalizados: prefijo `use` (ej. `useHealthCheck`)
- **Flujo de Ramas en Git**:
  - `main`: versión estable. No hacer commits directos a `main`.
  - Ramas de trabajo: `feature/CU01-consultar-servicios`, `fix/retencion-horarios`, etc.
  - Integración mediante **Pull Request** con revisión de al menos otro integrante del equipo.
