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

## B2: configuración inicial única

B2 utiliza V13 y no necesita otra migración. `GET /api/auth/bootstrap-status`
responde `{ "requiresSetup": true|false }` sin autenticación y con `Cache-Control:
no-store`. Solo indica que la instalación necesita su primer administrador; no
expone datos personales ni la disponibilidad de la clave.

`POST /api/auth/register` conserva `{ nombre, correoInstitucional, contrasenia }`
y exige `X-Bootstrap-Key`. El servidor crea exclusivamente un `ADMIN` en estado
`VERIFICADO`, con la sede `ubicate.sede-default` (Palmira), contraseña BCrypt,
notificaciones activas y versión de token cero. No envía correo ni devuelve JWT;
se inicia sesión después mediante `/api/auth/login`.

Para una instalación nueva, generar una clave y configurar `BOOTSTRAP_KEY` solo
en el entorno privado del backend antes de arrancar:

```bash
openssl rand -hex 32
```

No compartir la clave ni incorporarla al frontend. `.env.example` deja el valor
vacío. Una instalación existente puede arrancar sin esta variable: si ya está
cerrada, el registro devuelve `409` incluso sin clave. Se puede retirar la clave
una vez completada la configuración, sin reabrir el registro.

| HTTP | Código | Condición |
|------|--------|-----------|
| 201 | mensaje de confirmación | Administrador creado; iniciar sesión normalmente. |
| 400 | validación habitual | JSON/campos inválidos, correo ajeno a la institución o contraseña débil. |
| 403 | `BOOTSTRAP_INVALID_KEY` | Clave recibida ausente o incorrecta. |
| 409 | `BOOTSTRAP_CLOSED` | Configuración completada o usuarios existentes. |
| 503 | `BOOTSTRAP_NOT_CONFIGURED` | Falta el marcador, la clave del servidor, el rol o la sede. |

Los errores de B2 devuelven `{ code, message }`. La validación HTTP del cuerpo
ocurre antes de entrar al servicio. Para cuerpos válidos, el cierre tiene
prioridad sobre la clave. La primera lectura del registro obtiene un bloqueo
pesimista; la cuenta y el cierre por trigger participan en una sola transacción.
Eliminar cuentas, reiniciar el backend o cambiar la clave no reabre el registro.
La API antigua de registro libre fue eliminada. Las interfaces actuales aún
pueden mostrar el enlace de registro hasta sus respectivas etapas de adaptación.

### Pruebas B2

```bash
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./mvnw test
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./mvnw -Ppostgres-it verify
python -m unittest discover -s tools/tests -v
```

El perfil `postgres-it` fija Testcontainers 1.21.4 para soportar Docker 29
(la versión 1.19.8 heredada de Spring Boot usa una API demasiado antigua).
Añade el driver PostgreSQL de Testcontainers y ejecuta
`BootstrapIT` mediante Failsafe. Requiere Docker accesible, red para obtener las
imágenes/dependencias y JDK 21. Se usa una base desechable, nunca `ubicate_db`, con
clave y JWT exclusivos de pruebas; la configuración `.env` se deshabilita en el
contexto de integración. Cada escenario reinicia el contexto y su contenedor.
Cubre registro/login, eliminación sin reapertura, dos correos concurrentes con
resultado 201/409 y rollback después del trigger. No sustituir estas pruebas por
mocks ni declarar verificada la concurrencia si el perfil no puede ejecutarse.
CI ejecuta `./mvnw -Ppostgres-it verify`.

En la base existente, comprobar estado `requiresSetup: false`, respuesta 409 de
registro con cuerpo válido y continuidad del login de las cuentas existentes.
No restablecer el marcador ni eliminar usuarios reales para probar el primer
registro.

## B3: activación y reenvío

B3 continúa en `feature/auth-roles-importacion-back`, sobre V13, sin migraciones.
`POST /api/auth/activate` es público y recibe `{ token, contrasenia }`. Solo acepta
una cuenta `CREADO` que requiera definir contraseña y un token vigente de propósito
`ACTIVACION_CUENTA`. Devuelve `{ message, rol }` con HTTP 200 y `Cache-Control:
no-store`; no emite JWT. Después se usa el login normal.

Contraseña inválida o campos ausentes devuelven 400; los errores de enlace usan
400 con `{ code, message }`: `ACTIVATION_INVALID`, `ACTIVATION_EXPIRED` o
`ACTIVATION_USED`. No se consume el enlace por una contraseña inválida. Se mantiene
la política de B2: ocho caracteres, mayúscula y número, sin modificar la contraseña.
La confirmación pertenece a la futura interfaz.

Activar/verificar bloquea primero la cuenta, relee el token y actualiza contraseña,
estado, versión JWT, consumo de enlaces y cancelación de tareas asíncronas en una
transacción. El orden de bloqueo usuario → tokens → envíos también debe respetarse
en B5. Los tokens consumidos se conservan; no se borran para reenviar. El reloj
inyectable conserva la zona actual de la aplicación.

El GET antiguo `/api/auth/verify?token=...` conserva su página HTML y HTTP 200.
Solo admite `VERIFICACION_CORREO` en cuentas pendientes que ya tienen contraseña;
no establece contraseña ni reactiva suspendidos.

`POST /api/auth/resend-verification` mantiene correo y respuesta genérica 200.
Aplica 30 segundos persistentes desde el último registro de correo de autenticación,
serializa solicitudes por cuenta y evita tareas activas duplicadas. Un reenvío
aceptado invalida los enlaces anteriores; durante la espera no cambia nada.

- **Cuentas importadas:** encola `ACTIVACION` con `procesamiento_async=true`.
  No genera token en claro ni envía SMTP. Las tareas esperan al trabajador B5.
- **Cuentas antiguas:** prepara token y registro en transacción y realiza SMTP
  después del commit. Registra resultado por separado; fallo SMTP no deshace la
  preparación. Respuesta 200 no garantiza entrega. Los tiempos SMTP son cinco
  segundos y no hay reintento automático de estos envíos hasta su adaptación en B5.

`APP_FRONTEND_URL` define el origen de los futuros enlaces
`/#/activar-cuenta?token=...`; `APP_BASE_URL` sigue siendo el origen del enlace
antiguo. El servicio común emite 32 bytes aleatorios, conserva solo SHA-256 y
establece vencimiento de 24 horas. La emisión de nuevos enlaces será usada por B5;
la página de activación llegará en la etapa frontend.

Logout mantiene `{ correoInstitucional }`, pero compara ese correo con el principal
JWT. Una discrepancia devuelve 403 `LOGOUT_ACCOUNT_MISMATCH` sin cambiar versiones.
El cierre propio incrementa la versión bajo bloqueo, invalidando los JWT anteriores.

Para verificar, ejecutar las pruebas unitarias, `./mvnw -Ppostgres-it verify` con
JDK 21 y Docker, y las pruebas SQL indicadas en B1. `AccountIT` usa PostgreSQL
independiente y SMTP simulado: prueba activación/login, doble activación, reenvíos
simultáneos, activación contra reenvío, rollback, JWT previos, cancelación y envío
antiguo después de commit. No probar con cuentas reales ni reabrir la instalación.
