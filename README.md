# ubicate-back

## Importación institucional (formato vigente)

Rama de este cambio: `fix/importacion-institucional-back`.
La plantilla anterior de tres columnas ya no se admite. Descargar la nueva
plantilla desde el panel web y completar una sola hoja con estas columnas:

`ITEM | CEDULA O CODIGO | APELLIDOS | NOMBRE | CARGO | CORREO INSTITUCIONAL`

Los cinco datos personales son obligatorios; ITEM es opcional. Identificación
se conserva como texto sin distinguir cédula de código. Usar texto para
preservar ceros iniciales; se admiten enteros no negativos de hasta 15 dígitos.
Los ocho cargos son ESTUDIANTE, AUXILIAR ADMINISTRATIVA, AUXILIAR DE SERVICIOS
DE SALUD, AUXILIAR DE SERVICIOS GENERALES, PROFESIONAL, TECNICO, DOCENTE y OPS.
Solo ESTUDIANTE y DOCENTE reciben permisos de reserva desde esta importación;
los otros cargos usan el rol interno PERSONAL (consulta de espacios y perfil).
El archivo nunca concede ADMIN. Los permisos de cuentas anteriores se conservan.

Backend requiere V16 y expone nombres, apellidos, cedulaOCodigo y cargo en login,
/me y detalle de importación. Web muestra los datos en el seguimiento; Android
los conserva en almacenamiento cifrado y muestra cargo y «Cédula o código».
Distribuir Android compatible con PERSONAL antes de activar personal: las
versiones anteriores rechazan ese rol. No inferir datos faltantes de cuentas
históricas; en móvil el código anterior sirve de respaldo visual.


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

### B4: importación de usuarios desde Excel

Rama: `feature/auth-roles-importacion-back`. No requiere una migración nueva.
Todas las rutas siguientes requieren JWT de un ADMIN/ADMINISTRADOR verificado.
El backend obtiene la sede del administrador autenticado; el archivo no puede
asignar una sede distinta. Administradores de la misma sede pueden consultar y
reintentar sus importaciones; los de otra sede reciben 404.

| Método | Ruta | Resultado |
| --- | --- | --- |
| GET | `/api/admin/usuarios/plantilla` | Descarga `plantilla-usuarios.xlsx` |
| POST | `/api/admin/usuarios/importaciones` | Multipart `archivo`; 201 `{id,totalUsuarios}` y `Location` |
| GET | `/api/admin/usuarios/importaciones/{id}` | Detalle de filas y conteos por último estado de correo |
| POST | `/api/admin/usuarios/importaciones/{id}/reintentar-correos` | 202 `{encolados}` |

El Excel debe tener una sola hoja y las columnas exactas, en este orden:
`ITEM`, `CEDULA O CODIGO`, `APELLIDOS`, `NOMBRE`, `CARGO`, `CORREO INSTITUCIONAL`.
Se admiten exclusivamente los ocho cargos descritos al inicio de este documento.
Los roles no distinguen mayúsculas y los correos se guardan en minúsculas,
sin espacios iniciales/finales. Nombre y correo admiten hasta 150 caracteres.
Las filas completamente vacías se ignoran conservando la numeración de Excel.
La plantilla descargada contiene únicamente las cabeceras.

Límites: 1000 usuarios, archivo `.xlsx` de 5 MiB, ZIP de hasta 100 entradas y
20 MiB de contenido descomprimido. Se rechazan fórmulas, celdas numéricas en
campos de texto, macros, vínculos externos, columnas adicionales, archivos
corruptos, correos repetidos y correos ya registrados. No se evalúan fórmulas.

Los errores de validación devuelven 422:

```json
{"message":"La importación contiene errores. No se creó ningún usuario.","errors":[{"fila":3,"campo":"rol","mensaje":"Rol permitido: ADMIN, ESTUDIANTE, DOCENTE, LOGISTICA u OPERARIO."}]}
```

`fila: 0` identifica errores generales del archivo y `fila: 1` errores de
cabecera. El límite multipart responde 413 antes de procesar el archivo.
Una colisión concurrente en la base devuelve 409. Cualquier fallo al persistir
revierte todo el lote: usuarios, importación, filas y tareas de correo.

Las cuentas nuevas quedan CREADO, con `requiere_definir_contrasenia=true`,
`token_version=0` y un hash aleatorio desconocido. **B4 no envía correos ni genera
tokens**: crea tareas ACTIVACION/PENDIENTE para el trabajador de B5. No se deben
entregar contraseñas temporales. El detalle no expone hashes ni enlaces.
Los conteos representan la última tarea de cada fila, no todo el historial.

El reintento conserva el registro FALLIDO y crea una tarea nueva con cero
intentos. Solo lo hace si la última tarea de activación de esa fila falló,
la cuenta continúa pendiente y no tiene otra tarea activa. Solicitudes
concurrentes se coordinan bloqueando usuarios en orden de id.

Prueba manual con un JWT de administrador en la variable `TOKEN`:

```bash
curl --fail-with-body -H "Authorization: Bearer $TOKEN" \
  http://localhost:8080/api/admin/usuarios/plantilla -o /tmp/plantilla-usuarios.xlsx
# Completar una copia de la plantilla antes de importar.
curl --fail-with-body -H "Authorization: Bearer $TOKEN" \
  -F 'archivo=@/tmp/usuarios.xlsx' \
  http://localhost:8080/api/admin/usuarios/importaciones
curl --fail-with-body -H "Authorization: Bearer $TOKEN" \
  http://localhost:8080/api/admin/usuarios/importaciones/1
```

Validación automatizada:

```bash
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./mvnw test
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./mvnw -Ppostgres-it verify
```

`UsuariosExcelTest` cubre límites, fórmulas, normalización y errores.
`ImportacionUsuariosHttpTest` cubre permisos y contrato HTTP.
`ImportacionUsuariosIT` usa PostgreSQL aislado para comprobar atomicidad,
aislamiento de sede, colisiones y reintentos concurrentes, incluida activación
simultánea. Nunca usa `ubicate_db`. Plan detallado: [B4](docs/B4-plan.md).

### B5: trabajador de correos de activación

Plan: [B5](docs/B5-plan.md). No requiere otra migración.
El trabajador está habilitado por defecto. Después del arranque espera diez
segundos, busca hasta 20 tareas vencidas y procesa el lote; vuelve a consultar
diez segundos después de terminar. Solo selecciona ACTIVACION con
`procesamiento_async=true`. Las verificaciones antiguas y los demás correos
conservan su comportamiento.

Para pausarlo configura `MAIL_WORKER_ENABLED=false` en `.env` y reinicia el
backend. Para activarlo usa `MAIL_WORKER_ENABLED=true`. Esto controla el
programador; las solicitudes de importación/reenvío siguen creando tareas.
Antes de enviar invitaciones, configura `MAIL_HOST`, `MAIL_PORT`,
`MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` y `APP_FRONTEND_URL` para el
entorno correspondiente. La página `/#/activar-cuenta` se implementará en la
etapa frontend; se puede mantener el trabajador deshabilitado hasta entonces.

Cada tarea toma un bloqueo de usuario con `SKIP LOCKED`, revalida el estado y
reserva un intento durante cinco minutos. Los tokens nuevos duran 24 horas,
invalidan los anteriores y solo se persiste su hash SHA-256. El correo incluye
un enlace para definir contraseña; no contiene contraseñas temporales.
El envío SMTP ocurre fuera de transacción, con HTML escapado y alternativa de
texto. Se mantienen los tiempos de espera SMTP de cinco segundos configurados
en B3. Las instancias que compartan base deben usar la misma zona horaria,
puesto que los campos existentes son TIMESTAMP sin zona.

| Resultado | Estado y siguiente paso |
| --- | --- |
| SMTP acepta el mensaje | ENVIADO, fecha efectiva y reserva liberada |
| Primer fallo SMTP | PENDIENTE, reintento en un minuto |
| Segundo fallo SMTP | PENDIENTE, reintento en cinco minutos |
| Tercer fallo SMTP | FALLIDO; disponible para reintento administrativo de B4 |
| Proceso caído / reserva vencida | Nuevo intento al vencer cinco minutos; máximo tres reservas |
| Tercer intento abandonado | FALLIDO con código RESERVA_VENCIDA |
| Cuenta activada, suspendida o incompatible | CANCELADO |

El UUID del intento impide que una respuesta tardía sobrescriba una nueva
reserva o una cancelación. Se comprueban cuenta y reserva antes de SMTP y al
registrar el resultado. No se guardan enlaces en la cola ni mensajes de error
SMTP que puedan contener datos del destinatario. Los errores persistidos son
códigos genéricos; los logs identifican tarea y clase de excepción.

SMTP no permite garantizar entrega exactamente una vez. Si el servidor acepta
el mensaje y el proceso cae antes de registrar ENVIADO, una recuperación puede
reenviarlo con un enlace nuevo, invalidando el anterior. También puede haber un
correo en vuelo al activar o suspender una cuenta; su respuesta tardía no
restaura la tarea cancelada ni habilita una cuenta suspendida.

Pruebas: `ActivationQueueServiceTest`, `ActivationMailSenderTest` y
`ActivationMailWorkerTest` cubren reservas, estados, contenido y errores.
`ActivationQueueIT` usa PostgreSQL aislado y SMTP simulado para comprobar
concurrencia, recuperación, token confirmado antes del envío, rollback,
selección de tareas y respuestas tardías. El programador está desactivado en
los tests de integración para evitar envíos en segundo plano.

```bash
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./mvnw test
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./mvnw -Ppostgres-it verify
```

### B6: permisos y perfil de la sesión

Plan: [B6](docs/B6-plan.md). Rama `feature/auth-roles-importacion-back`.
No requiere migraciones nuevas ni modifica los usuarios existentes.

| Operación | ADMIN / ADMINISTRADOR | ESTUDIANTE / DOCENTE | LOGISTICA / OPERARIO |
| --- | --- | --- | --- |
| Perfil propio y logout | Sí | Sí | Sí |
| Búsqueda y catálogos GET existentes | Público | Público | Público |
| Crear, consultar, cancelar y liberar reservas propias | Sí | Sí | No |
| Administrar espacios y bloques | Sí | No | No |
| Importar usuarios, consultar lotes y reintentar correos | Sí, en su sede | No | No |

`GET /api/auth/me` requiere JWT y devuelve exclusivamente el perfil del
principal autenticado. No admite seleccionar otra identidad con parámetros de
URL. Conserva el rol persistido, incluido el alias histórico ADMINISTRADOR.
La respuesta incluye `Cache-Control: no-store` y tiene esta estructura:

```json
{
  "id": 1,
  "nombre": "Alejandro",
  "correoInstitucional": "alejandro@correounivalle.edu.co",
  "rol": "ADMIN",
  "sedeId": 1,
  "codigoInstitucional": null,
  "programa": null
}
```

No devuelve token, hash de contraseña, tokenVersion ni enlaces. Ejemplo:

```bash
curl --fail-with-body -H "Authorization: Bearer $TOKEN" \
  http://localhost:8080/api/auth/me
```

En cada petición protegida, la firma y vigencia del JWT se validan y luego se
comprueban versión, estado y rol con una sola lectura actual de la cuenta.
La claim `rol` no concede permisos: un cambio de rol en base de datos se aplica
en las peticiones posteriores incluso con el JWT anterior. Cambiar
`token_version` invalida ese JWT. Solo están habilitados los roles conocidos
con estado VERIFICADO y contraseña definida; cuentas CREADO, SUSPENDIDO,
pendientes de contraseña, inexistentes o con rol desconocido no autentican.

Una petición sin autenticación válida recibe 401 en rutas protegidas; una
cuenta autenticada sin el rol requerido recibe 403. Las búsquedas y catálogos
públicos siguen funcionando sin sesión, incluso si se presenta un JWT inválido.
Los clientes deben usar `/api/auth/me` para comprobar la sesión. Las rutas de
búsqueda no sirven para comprobar si el JWT continúa habilitado.

La web administrativa y la navegación móvil se adaptan en sus siguientes
etapas. El backend permite a los cinco roles iniciar sesión y protege cada
operación; no confía en un parámetro de plataforma enviado por el cliente.
ADMINISTRADOR conserva permisos administrativos y de reservas, equivalentes
a ADMIN. No se incorporan endpoints para editar roles o estados.

Pruebas nuevas: `JwtAuthenticationFilterTest` usa firmas reales para comprobar
revocación, estado y autoridades actuales; `PerfilServiceTest` y
`PermisosHttpTest` cubren el perfil y la matriz HTTP. `AutorizacionIT` recorre
bootstrap → Excel → correo simulado → activación → login → autorización de los
cinco roles, además de validar JWT, logout y compatibilidad ADMINISTRADOR.
Usa PostgreSQL aislado, no `ubicate_db`, y no envía correos reales.

```bash
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./mvnw test
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./mvnw -Ppostgres-it verify
```

### Destinatario en el formulario de activación

`POST /api/auth/activation-info` es público y recibe `{token}` en JSON. Con un
enlace ACTIVACION_CUENTA válido devuelve solo `{correoInstitucional}` y
`Cache-Control: no-store`. Aplica las mismas comprobaciones de propietario,
propósito, vencimiento, uso y estado que la activación, bajo el mismo bloqueo
de usuario. No consume el token ni cambia contraseña, estado o versión.
Enlaces inválidos, usados o vencidos responden 400 sin devolver el correo.
El DTO de entrada no implementa toString con sus campos para evitar registrar
el token en los logs de lectura JSON. No cambia el formato de los enlaces ni
requiere migración; también sirve para enlaces enviados previamente.

`ActivationInfoTest` y `BootstrapHttpTest` cubren contrato, errores y ausencia
de modificaciones. `AccountIT` comprueba consulta repetida, activación posterior
y rechazo sin correo después de usar o vencer el enlace.

## HU-25: cambios de salón, horarios por fecha y notificaciones

El horario recurrente conserva su asignación normal. Los eventos `CAMBIO` y
`CANCELACION` afectan una sola ocurrencia; para una pareja `(franja_id,
fecha_clase)` prevalece el evento con mayor `id`. La operación de cambio solo
acepta la próxima ocurrencia futura, calculada en `America/Bogota`; no modifica
el día ni las horas de la franja.

### Consultar horarios por fecha

- `GET /api/horarios/publicos?fecha=YYYY-MM-DD` calcula la ubicación efectiva
  para cada clase de la semana que contiene esa fecha. `diaSemana`, `hoy`, los
  filtros de texto y la paginación siguen disponibles.
- `GET /api/horarios/mios?fecha=YYYY-MM-DD` consulta la ocurrencia de ese día
  del usuario autenticado. Si se omite `fecha`, se conserva el comportamiento
  anterior: hoy en Bogotá o la próxima ocurrencia de `diaSemana`.
- Sin `fecha`, el horario público mantiene el comportamiento recurrente anterior.

En las respuestas, `salon` es el salón efectivo de la fecha consultada,
`salonHabitual` conserva el de la asignación recurrente, `fechaClase` señala la
ocurrencia y `cambioPuntualActivo` indica si esa ubicación es una excepción.
La app móvil puede navegar semanas; los avisos push opcionales se describen más abajo.

### Cambiar o cancelar una ocurrencia

| Método | Ruta | Descripción |
| --- | --- | --- |
| GET | `/api/horarios/mios/proximas` | Próxima clase modificable por franja del docente. |
| POST | `/api/horarios/mios/{franjaId}/cambio-puntual` | Body `{"espacioId":213}`; el servidor calcula fecha y horario. |
| POST | `/api/horarios/mios/{franjaId}/cambio-puntual/cancelacion` | Restaura el salón habitual de esa fecha. |

El cambio verifica que la franja pertenezca al docente autenticado. Los salones
habitual y destino se bloquean durante la operación; al cancelar, el salón
nuevo se libera y el habitual sigue ocupado. Reservar cualquiera de los salones
bloqueados responde conflicto. Solicitar Sala de sistemas como destino devuelve
`REQUIERE_FORMULARIO_SALA_SISTEMAS`.

### Formulario de Sala de sistemas y correo

`POST /api/solicitudes/sala-sistemas` envía una solicitud externa; **no crea
una reserva ni modifica el horario**. `tipoSolicitud` acepta `RESERVA` o
`CAMBIO_CLASE`. Para `CAMBIO_CLASE`, el backend comprueba que `franjaId`
pertenezca al docente autenticado y que fecha y horas coincidan con su próxima
ocurrencia. Una reserva directa de Sala de sistemas responde 409 con
`REQUIERE_FORMULARIO_SALA_SISTEMAS`. El correo se dirige al destinatario de
entorno con copia al solicitante autenticado.

La descripción se normaliza a una línea, se eliminan controles, se limita a
500 caracteres y se escapa al generar HTML. El límite es de **5 solicitudes
por usuario cada 10 minutos**, aplicado en memoria por proceso; se reinicia al
reiniciar el backend y no se comparte entre réplicas.

Los correos de cambio/cancelación se envían después del commit
(`@TransactionalEventListener(AFTER_COMMIT)`): un fallo no revierte el evento y
se registra para reenvío manual. No se usa la cola V25 porque está acoplada a
`Reserva` y no admite destinatario externo ni CC.

`UBICATE_SALA_SISTEMAS_DESTINATARIO` es el único origen del destinatario y no
tiene valor por defecto. En `prod`, la aplicación falla al arrancar si falta;
en otros perfiles el endpoint responde 503 `CONFIGURACION_SALA_SISTEMAS`.
Configura las variables localmente (no versionarlas):

```properties
UBICATE_SALA_SISTEMAS_DESTINATARIO=solicitudes-test@example.com
MAIL_HOST=sandbox.smtp.mailtrap.io
MAIL_PORT=2525
MAIL_USERNAME=<usuario SMTP del inbox Sandbox>
MAIL_PASSWORD=<contraseña SMTP del inbox Sandbox>
MAILTRAP=
```

| Perfil | Transporte |
| --- | --- |
| `test` | `InMemoryCorreoTransport`: captura en memoria y sin red; no crea `SmtpCorreoTransport`. |
| `dev` y otros perfiles no productivos | SMTP Sandbox de Mailtrap. Se exige exactamente `sandbox.smtp.mailtrap.io`; el token API `MAILTRAP` no se usa fuera de producción. |
| `prod` | Mailtrap API cuando hay token `MAILTRAP`; si no, SMTP explícito de producción. Falla al arrancar si solo está configurado el host sandbox. |

Las pruebas usan `solicitudes-test@example.com`; no configures direcciones
personales o reales en tests.

### Verificación

```powershell
.\mvnw.cmd test
.\mvnw.cmd -Ppostgres-it verify
```

El perfil `postgres-it` ejecuta Testcontainers con PostgreSQL e incluye
`AutorizacionIT`, migración, concurrencia, endpoints y correos simulados.
Requiere Docker accesible; ninguna IT de correo envía mensajes reales.

## Notificaciones móviles con Firebase

Rama: `feature/firebase-notificaciones-back` (base `dev`). Requiere V37,
`feature/firebase-notificaciones-movil` y un proyecto Firebase compartido con Android.
Web no requiere cambios. Se conservan los correos y el historial REST.

1. Crear un proyecto Firebase de pruebas y habilitar Cloud Messaging API (HTTP v1).
2. Registrar Android `com.valley.ubicate` y entregar su `google-services.json`
   al repositorio móvil. Producción debe usar un proyecto separado.
3. Configurar en el servidor `FIREBASE_PROJECT_ID` y Application Default Credentials.
   En despliegues con identidad de servicio, otorgar permisos de envío FCM a esa
   identidad; localmente `GOOGLE_APPLICATION_CREDENTIALS` puede apuntar a un archivo
   privado de cuenta de servicio. Nunca versionar ese archivo ni enviarlo al cliente.
4. Aplicar la migración al desplegar backend; inicialmente usar
   `FIREBASE_PUSH_ENABLED=false`. Activar únicamente después de configurar Android.

### Credencial del servidor en Railway

El backend admite `FIREBASE_CREDENTIALS_JSON` para cargar una cuenta de servicio
directamente desde una variable secreta, sin crear un archivo en el contenedor.
En el servicio backend, configurar:

```dotenv
FIREBASE_PROJECT_ID=ubicate-produccion
FIREBASE_PUSH_ENABLED=true
```

Crear por separado `FIREBASE_CREDENTIALS_JSON` y pegar como valor **el contenido
completo** del JSON descargado de Firebase Admin SDK. No pegar la ruta del archivo,
no convertirlo a Base64 y conservar los `\n` del campo `private_key` tal como aparecen
en el JSON original. Marcar esta variable como **Seal** desde su menú en Railway.
La clave no se versiona, no se incorpora al APK y no se imprime en logs.

Dejar `GOOGLE_APPLICATION_CREDENTIALS` sin definir cuando se usa el JSON inline.
Configurar ambas fuentes hace fallar el arranque para evitar una identidad ambigua.
La cuenta de servicio debe pertenecer a `FIREBASE_PROJECT_ID`; una discrepancia
también hace fallar el arranque. Sin fuentes explícitas se conservan las ADC locales
o del entorno. Los errores de parseo del JSON inline no incluyen su contenido.

Desplegar primero la versión de esta rama que admite la nueva variable; la versión
anterior solo carga credenciales desde archivo o ADC. Mantener push deshabilitado
durante la preparación y activarlo al aplicar conjuntamente las variables válidas.
El nuevo `google-services.json` Android debe pertenecer al mismo proyecto. Recompilar
e instalar el APK apuntando a la URL del backend Railway; el APK previo de pruebas
locales usa otro proyecto y localhost, por lo que no valida este despliegue.

Railway permite guardar secretos en variables de servicio y sellarlos desde su
menú: [documentación de variables](https://docs.railway.com/variables).

`PUT /api/dispositivos-push/{UUID}` recibe `{"token":"<token FCM>"}` y devuelve
`{"vinculoId":"<UUID>"}`. Usa el JWT del usuario, deriva la propiedad del principal
validado y comprueba la versión JWT bajo bloqueo. `DELETE` desvincula la instalación
propia y responde 204. Con push desactivado el PUT responde 503.
Los nuevos GET `/api/notificaciones/{id}` y `/api/notificaciones/reservas/{id}`
consultan avisos propios sin modificar su estado de lectura.

V37 añade `dispositivo_push` y `envio_push`. Las notificaciones y su cola se guardan
en la transacción de negocio; un fallo Firebase no revierte reservas ni reportes.
La cola entrega un mensaje de datos por vínculo activo, reclama tareas con
`FOR UPDATE SKIP LOCKED`, recupera bloqueos vencidos en dos minutos y realiza hasta
tres intentos (esperas de uno y cinco minutos, ampliadas por Retry-After).
UNREGISTERED desactiva el dispositivo. No se reenvía historial al registrar tokens.
Los estados ENVIADO indican aceptación por FCM, no recepción confirmada.

El trabajador comprueba preferencias, estado de cuenta, versión y vencimiento de
sesión, propiedad, rol y sede. Los recordatorios vencen al inicio de la reserva;
los demás avisos tienen vigencia máxima de 24 horas. Los correos usan sus canales
anteriores. Cambios de aula y aseo no generan push en esta versión.

V38 añade dos avisos: «Tu reporte fue completado» (`REPORTE_ESTADO`), para quien creó
el reporte salvo que lo cierre él mismo, y «Clase próxima» (`CLASE`), que
`ClaseRecordatorioWorker` encola cada minuto para docente y estudiantes con seguimiento
cuando la sesión empieza en los próximos `app.push.clase-minutos-antes` minutos (15 por
defecto), con el aula efectiva del día. `recordatorio_clase` evita duplicados y el aviso
vence al inicio de la clase.
Desactivar `FIREBASE_PUSH_ENABLED` detiene el procesamiento; los envíos pendientes
siguen sujetos a su vencimiento al reactivar. No borrar las tablas para desactivar.

Validación sin credenciales: `python -m unittest discover -s tools/tests -p test_push_migration.py -v`. El conjunto SQL usa
PostgreSQL aislado sin sockets. `PushWorkerTest` usa un transporte simulado y cubre
aceptación, reintentos e invalidación. Ejecutar también `./mvnw -Ppostgres-it verify`.
Para validar entrega real, generar cada evento desde la aplicación usando cuentas
de pruebas, comprobar segundo plano/Doze y abrir el aviso en Android.

### Continuación Firebase: validación antes de activar

La migración push es V37. Antes de aplicarla, comprobar que `flyway_schema_history`
no contenga una antigua V30 o V36 de Firebase; si aparece, reconciliar ese entorno
antes de continuar. No modificar migraciones publicadas ni ejecutar `flyway repair` a ciegas.

Backend y móvil deben utilizar el mismo proyecto Firebase. Mantener push deshabilitado
hasta configurar ambos y comprobar recepción en un dispositivo. Las bandejas REST
siguen disponibles cuando el envío está deshabilitado. `ENVIADO` indica aceptación
por FCM, no recepción confirmada.

Con `PUSH_ENABLED=true`, FCM sustituye los avisos periódicos de reservas y reportes
por atender, y desde V38 también los de clases y reporte completado. Sin configuración
Firebase, debug conserva el mecanismo previo.

Comprobar los cinco eventos en primer plano, segundo plano, Doze y proceso terminado,
además de permisos rechazados, token renovado, cambio de cuenta, sesión vencida,
logout sin conexión y aviso inexistente. No considerar la validación automática
como prueba de entrega real. Para revertir el envío, desactivar `FIREBASE_PUSH_ENABLED`;
la app configurada seguirá consultando las bandejas, sin activar respaldo periódico.

### Colisión de numeración resuelta al actualizar dev

`V36__evidencia_expiracion.sql` pertenece a dev y se conserva. Firebase utiliza
`V37__firebase_push.sql`, con el mismo contenido SQL que su versión de feature
anterior. CI comprueba que las versiones Flyway sean únicas antes de ejecutar IT.

Antes de arrancar esta versión sobre una base existente, revisar
`flyway_schema_history`. Si esa base ya aplicó la antigua V36 Firebase (como la
base local de las pruebas manuales), necesita reconciliación específica; no basta
renombrar el archivo y no se debe ejecutar repair o borrar historial a ciegas.

## V40: cuentas por periodo académico e historial

### Activación y desactivación de cuentas

`usuario.activo` es independiente de `estado_usuario`: una cuenta suspendida por
sanción sigue siendo `SUSPENDIDO` aunque además quede inactiva por periodo.
`desactivado_en` y `motivo_desactivacion` explican la última desactivación.

- Al **activar un periodo distinto** se desactivan todas las cuentas excepto
  `ADMIN`/`ADMINISTRADOR`, se marca el motivo `PERIODO_ACADEMICO` y se incrementa
  `token_version` para cerrar las sesiones JWT vigentes. Volver a activar el
  periodo que ya está activo no cambia ninguna cuenta.
- Una cuenta inactiva no puede iniciar sesión, activarse, recuperar contraseña
  ni reenviar verificación.

### Importación institucional (upsert)

La importación ahora actualiza cuentas existentes en vez de rechazarlas:

- Correo nuevo → se crea (`NUEVO`) y, si `ACTIVATION_ON_IMPORT` está activo, se
  encola su correo de activación como antes.
- Correo existente → se actualizan los datos personales, cargo y rol según la
  hoja (`ACTUALIZADO`); si estaba inactiva por periodo, se reactiva
  (`REACTIVADO`). La contraseña y los correos ya enviados no se tocan.
- Los administradores no se modifican (`ADMIN` y `ADMINISTRADOR`), una cuenta
  `SUSPENDIDO` conserva la suspensión (`SUSPENDIDO`) y un correo registrado en
  otra sede es un error.
- Cada fila guarda su resultado en `importacion_usuario_fila.resultado`, y cada
  lote conserva el periodo vigente al importarse. El detalle los expone junto
  con `activo` por usuario.
- La normalización del Excel no cambia: misma plantilla y orden de columnas,
  encabezados normalizados (tildes, mayúsculas y espacios), correo en minúsculas,
  cargo en mayúsculas, cédula como texto (ceros iniciales), correos repetidos en
  el archivo rechazados y máximo 1000 usuarios/5 MiB.

### Historial (solo administración, por sede)

| Método | Ruta | Descripción |
| --- | --- | --- |
| GET | `/api/historial/reservas` | Agregados de reservas por rango, espacio y estado |
| GET | `/api/historial/reportes` | Agregados de reportes por rango, espacio y estado |
| GET | `/api/historial/reservas/export` | Excel de reservas (`alcance=RESUMEN\|DETALLE\|TODO`) |
| GET | `/api/historial/reportes/export` | Excel de reportes (`alcance=RESUMEN\|DETALLE\|TODO`) |

Filtros comunes: `desde` y `hasta` (`YYYY-MM-DD`, por defecto últimos 12 meses),
`espacioId` y `estado`. Las respuestas incluyen totales, salón más usado (reservas
de usuarios + clases asignadas vigentes), personas con más reservas y
asignaciones, personas que más reportes completaron (y el desglose por tipo de
anomalía), elemento más dañado según el inventario del salón y series por mes,
por estado y por rol/tipo. Todo se calcula con agregados SQL sobre la sede del
administrador autenticado.

### Validación

```bash
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./mvnw test
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./mvnw -Ppostgres-it verify
python -m unittest discover -s tools/tests -v   # incluye test_v40_migration.py
```

Las pruebas automáticas usan bases temporales nuevas y no modifican esa base local.
