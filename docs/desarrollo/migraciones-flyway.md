# Migraciones con Flyway: guía para el equipo

## Qué cambió

Desde ahora el esquema de la base lo crea y actualiza Flyway con archivos SQL versionados, y Hibernate ya no toca las tablas: solo verifica que coincidan con las entidades.

|  | Antes | Ahora |
| --- | --- | --- |
| Quién crea las tablas | Hibernate (`ddl-auto: update`) | Flyway, con `V1__...sql`, `V2__...sql` |
| Qué hace Hibernate | Crea y altera tablas sin avisar | Solo valida (`ddl-auto: validate`) |
| Cambios en otras máquinas | Scripts sueltos corridos a mano con `psql` | Se aplican solos al arrancar el backend |
| Si falta un cambio en la base | Pasaba desapercibido | La app no arranca y dice qué falta |

Las migraciones viven en `backend/src/main/resources/db/migration`. `V1__esquema_inicial.sql` contiene las 36 tablas actuales y reemplaza los scripts que estaban en `backend/src/main/documents/migrations` y en `docs/`. Flyway anota en la tabla `flyway_schema_history` qué versiones ya aplicó en cada base.

## Primera vez: recrear la base local

La base que cada uno tiene hoy la armó `ddl-auto: update` y Flyway no la acepta, así que hay que recrearla una vez. Se pierden los datos locales de prueba. Los comandos son iguales en PowerShell (Windows) y en bash (Linux).

1. Actualizar el código:

```
git switch dev
git pull
```

2. Frenar el backend si está corriendo. Tener Docker Desktop abierto (Windows) y Postgres levantado, desde la carpeta `docker/`:

```
docker compose up -d postgres
```

3. Borrar la base, crearla vacía y volver a correr el script inicial del contenedor (extensión `uuid-ossp` y zona horaria):

```
docker exec estetica-postgres dropdb -U estetica_admin estetica_db
docker exec estetica-postgres createdb -U estetica_admin estetica_db
docker exec estetica-postgres psql -U estetica_admin -d estetica_db -f /docker-entrypoint-initdb.d/01-init.sql
```

4. Levantar el backend como siempre. En el log tiene que aparecer `Successfully applied 1 migration` y después `Started EsteticaApplication`.
5. Si quieren los usuarios demo, arrancar con `SEED_DEMO_USERS=true` y `DEMO_USERS_PASSWORD` (ver `docs/desarrollo/demo-users.md`).

No usen `docker compose down -v`: también borra el volumen de n8n con los flujos de WhatsApp. Si `dropdb` dice que la base está en uso, falta frenar el backend o cerrar la conexión de DBeaver o pgAdmin.

Si alguien tiene datos cargados a mano que quiere conservar, antes del paso 3 puede exportarlos así:

```
docker exec estetica-postgres pg_dump -U estetica_admin -d estetica_db --data-only -f /tmp/datos.sql
docker cp estetica-postgres:/tmp/datos.sql datos.sql
```

En PowerShell no usen `> archivo.sql` para guardar la salida de `pg_dump`: lo guarda en UTF-16 y después Postgres no lo puede leer.

## Cómo cambiar una entidad

El cambio en la entidad y su migración van siempre en el mismo commit o PR. Ejemplo: agregar `private String notes;` a `Client`.

1. Cambiar la entidad.
2. Crear un archivo nuevo en `backend/src/main/resources/db/migration` con el siguiente número libre: `V2__agregar_notas_a_clientes.sql`. Van dos guiones bajos después del número.
3. Escribir el SQL:

```sql
ALTER TABLE clients ADD COLUMN notes varchar(255);
```

4. Levantar el backend: Flyway aplica el V2 y Hibernate valida. Si arranca, la entidad y la tabla coinciden.
5. Commit de la entidad y el SQL juntos. Los demás, al hacer `pull` y arrancar, reciben el V2 sin hacer nada.

Si se olvidan del paso 2, el backend no arranca y muestra `Schema-validation: missing column [notes] in table [clients]`.

### Borrador automático del SQL

Para cambios que no saben cómo escribir, Hibernate puede mostrar el SQL que haría, sobre una copia descartable de la base. En bash:

```
docker exec estetica-postgres createdb -U estetica_admin -T estetica_db estetica_tmp
POSTGRES_DB=estetica_tmp SPRING_JPA_HIBERNATE_DDL_AUTO=update SPRING_FLYWAY_ENABLED=false LOGGING_LEVEL_ORG_HIBERNATE_SQL=DEBUG ./mvnw spring-boot:run
```

En PowerShell, desde `backend/`:

```powershell
docker exec estetica-postgres createdb -U estetica_admin -T estetica_db estetica_tmp
$env:POSTGRES_DB="estetica_tmp"; $env:SPRING_JPA_HIBERNATE_DDL_AUTO="update"; $env:SPRING_FLYWAY_ENABLED="false"; $env:LOGGING_LEVEL_ORG_HIBERNATE_SQL="DEBUG"; .\mvnw.cmd spring-boot:run
```

Los `alter table ...` del log son el borrador: copiarlos al `V<n>`, revisarlos y después borrar la copia con `docker exec estetica-postgres dropdb -U estetica_admin estetica_tmp`. En PowerShell, cerrar esa terminal para que las variables no queden puestas. El borrador no cubre renombres ni cambios de enums (sección siguiente).

## Casos especiales

Estos son los cambios donde hay que pensar qué pasa con los datos que ya existen.

**Renombrar un campo.** No borrar y crear: se pierden los datos. Renombrar la columna:

```sql
ALTER TABLE clients RENAME COLUMN phone TO phone_number;
```

**Agregar un campo obligatorio** (`nullable = false`) a una tabla con filas. Las filas existentes necesitan un valor:

```sql
ALTER TABLE clients ADD COLUMN source varchar(30) NOT NULL DEFAULT 'WEB';
```

Si el valor depende de cada fila: agregar la columna sin `NOT NULL`, completar con un `UPDATE` y al final `ALTER TABLE clients ALTER COLUMN source SET NOT NULL;`.

**Agregar un valor a un enum** (`@Enumerated(EnumType.STRING)`). Hibernate creó un `CHECK` con los valores permitidos, así que el valor nuevo se rechaza hasta cambiarlo. El nombre de la restricción está en el V1 (suele ser `tabla_columna_check`):

```sql
ALTER TABLE users DROP CONSTRAINT users_role_check;
ALTER TABLE users ADD CONSTRAINT users_role_check
    CHECK (role IN ('ADMIN', 'COLLABORATOR', 'CUSTOMER', 'NUEVO_VALOR'));
```

**Borrar un campo o una tabla.** Sacarlo de la entidad no lo borra de la base; `validate` no se queja de columnas de más. Si hay que borrarlo, va un `ALTER TABLE ... DROP COLUMN` en una migración, pensando antes si esos datos se necesitan. Ojo: si la columna era `NOT NULL`, hay que borrarla o quitarle el `NOT NULL` en la misma migración, porque si no los `INSERT` empiezan a fallar.

## Reglas del equipo

1. **Nunca editar una migración ya mergeada.** Flyway guarda un checksum de cada archivo aplicado y, si cambia, el backend no arranca en ninguna máquina. Un error se corrige con una migración nueva.
2. **Entidad y migración en el mismo PR.** Un PR que cambia una entidad sin su `V<n>` rompe el arranque de todos.
3. **Un cambio por migración, con nombre descriptivo**: `V3__agregar_estado_a_reservas.sql`, no `V3__cambios.sql`.
4. **Choque de números:** si dos PRs usan el mismo número, el que mergea segundo renombra el suyo al siguiente libre antes de mergear (mientras no esté aplicado en `dev`, se puede).
5. **Ramas abiertas que cambiaron entidades:** hacer rebase sobre `dev` y agregar la migración antes de abrir el PR.
6. **No volver a `ddl-auto: update`** ni siquiera en local: esconde justamente los errores que Flyway detecta.

## Tests y errores frecuentes

Por ahora los tests siguen usando H2 en memoria con `create-drop`, y Flyway está apagado en el perfil `test` (`spring.flyway.enabled: false`). Esto significa que **los tests no prueban las migraciones**: un error de SQL en un `V<n>` aparece recién al levantar el backend. Por eso, antes de abrir un PR con una migración, levanten el backend al menos una vez. El paso siguiente es pasar los tests a Testcontainers (Postgres real en Docker) para que Flyway corra también en los tests y en CI.

| Error en el log | Causa | Solución |
| --- | --- | --- |
| `Found non-empty schema(s) "public" but no schema history table` | La base la creó `ddl-auto: update` | Recrear la base (sección Primera vez) |
| `Schema-validation: missing column [...]` o `missing table [...]` | Se cambió una entidad sin migración | Crear el `V<n>` que falta |
| `Schema-validation: wrong column type` | El tipo en el SQL no coincide con el de la entidad | Corregir el tipo en una migración nueva (o en la propia, si no está mergeada) |
| `Validate failed: Migration checksum mismatch` | Alguien editó una migración ya aplicada | Volver el archivo a como estaba y hacer el cambio en un `V<n>` nuevo |
| `Detected failed migration to version N` | Un `V<n>` falló a mitad de camino en tu base | Corregir el SQL y, en local, recrear la base |
| `database "estetica_db" is being accessed by other users` (en `dropdb`) | El backend o un cliente SQL sigue conectado | Frenar el backend o cerrar DBeaver/pgAdmin |
