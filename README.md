# ubicate-back

Backend de Ubicate - Spring Boot 3 + JPA + PostgreSQL

## Requisitos previos

- JDK 21
- PostgreSQL 18+ corriendo localmente
- Maven Wrapper (incluido en el proyecto)

## Configuración de Base de Datos

Crear la base de datos y usuario (ejecutar una sola vez):

```sql
psql -U postgres
CREATE USER ubicate_app WITH PASSWORD 'tu_clave_local';
CREATE DATABASE ubicate_db OWNER ubicate_app;
\q
```

> **Nota**: La contraseña es local, no se commitea ni se comparte.

## Variables de entorno (PowerShell)

```powershell
$env:DB_USERNAME="ubicate_app"
$env:DB_PASSWORD="tu_clave_local"
```

## Levantar la aplicación

```powershell
.\mvnw.cmd spring-boot:run
```

La API estará disponible en: **http://localhost:8080**

## Endpoints

| Método | Endpoint | Descripción |
|--------|----------|-------------|
| GET | /api/health | Health check - retorna `{"status":"ok"}` |

## CORS

Configurado en `CorsConfig.java` para permitir:
- **Origen**: `http://localhost:5173` (frontend React)
- **Métodos**: GET, POST, PUT, DELETE, PATCH, OPTIONS
- **Credenciales**: Habilitadas

## Estructura del proyecto

```
src/main/java/com/valley/ubicate/
├── UbicateBackApplication.java   # Clase principal
├── HealthController.java         # Endpoint de salud
├── CorsConfig.java               # Configuración CORS
```

## Tecnologías

- Spring Boot 3.3.4
- Spring Web (REST API)
- Spring Data JPA (Persistencia)
- PostgreSQL Driver
- Bean Validation
- Spring Boot DevTools (Hot reload)

## B1: persistencia del nuevo flujo de autenticación

Rama: `feature/auth-roles-importacion-back`, creada desde `dev`.

La migración `V13__auth_roles_importaciones_base.sql` prepara la configuración
inicial única, los roles `LOGISTICA`/`OPERARIO`, las importaciones y el seguimiento
de correo. Migra `PENDIENTE_VERIFICACION` a `CREADO`, conserva contraseñas y tokens
existentes y marca sus enlaces como `VERIFICACION_CORREO`.

Los correos se buscan sin distinguir mayúsculas ni espacios exteriores. Un índice
único aplica la misma regla sin reescribir los correos existentes. Los nuevos
campos distinguen las cuentas que deben establecer contraseña y los enlaces de
activación. El verificador antiguo solo acepta cuentas `CREADO` con contraseña
definida y tokens de verificación; no rehabilita cuentas suspendidas.

### Comprobación antes del despliegue

Con el backend anterior detenido, realizar un respaldo y ejecutar desde este
directorio, usando la contraseña local cuando se solicite:

```bash
psql -X -h localhost -U ubicate_app -d ubicate_db -W \
  -v ON_ERROR_STOP=1 -f tools/b1-preflight.sql
```

El preflight es de solo lectura. Si ya existen usuarios, exige un administrador
`ADMIN` o `ADMINISTRADOR` en estado `VERIFICADO`; también rechaza correos que
colisionan al normalizarlos. Ante un error, revisar los datos antes de continuar.
No se borran cuentas ni se conceden permisos automáticamente. La migración repite
estas comprobaciones dentro de su transacción para impedir cambios parciales.

Una base vacía mantiene abierta la configuración inicial. La primera inserción
real de un usuario la cierra dentro de la misma transacción. Eliminar usuarios
no la reabre, y los triggers impiden eliminar el registro o revertir su cierre.

Con el preflight correcto, arrancar con JDK 21 para aplicar V13 mediante Flyway:

```bash
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./mvnw spring-boot:run
```

Verificar que V13 aparezca con `success = t` en `flyway_schema_history`.
Para esta versión se requiere desplegar el código y el esquema juntos: el código
anterior no reconoce `CREADO`. Un rollback de aplicación debe restaurar también
el respaldo compatible de la base; no editar migraciones que ya fueron aplicadas.

B1 prepara la persistencia y conserva el registro anterior durante esta etapa.
El registro único con clave de instalación, la importación HTTP y el trabajador
de correo se implementan en B2–B5. Los registros de correo históricos tienen
`procesamiento_async = false` y no se reenvían automáticamente.

### Validación de B1

```bash
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./mvnw verify
python -m unittest discover -s tools/tests -v
```

Las pruebas Python ejecutan PostgreSQL en modo monousuario en un directorio
temporal propio. Requieren `initdb` y `postgres` en `PATH`, Python 3 y un usuario
sin privilegios. No usan el `.env`, la base real, sockets ni puertos. Cubren
instalación vacía, actualización desde V12, conservación de cuentas y enlaces,
historial de correos, preflight, rollback, cierre permanente e integridad de las
importaciones y las tareas de correo.

Si Mockito no puede adjuntar su agente dinámicamente en el entorno de ejecución,
se puede precargar Byte Buddy sin cambiar los mocks del proyecto:

```bash
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./mvnw \
  "-DargLine=-javaagent:$HOME/.m2/repository/net/bytebuddy/byte-buddy-agent/1.14.19/byte-buddy-agent-1.14.19.jar" \
  test
```
