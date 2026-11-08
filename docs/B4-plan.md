# B4 — Importación de usuarios desde Excel

Rama: `feature/auth-roles-importacion-back`. Requiere B1–B3; no modifica V13.

1. Plantilla y lector `.xlsx`: una hoja, cabecera exacta `nombre`, `correoInstitucional`, `rol`; máximo 5 MiB y 1000 usuarios; ignorar filas totalmente vacías. Rechazar fórmulas, columnas extra, formatos distintos, duplicados normalizados, correos no institucionales y roles desconocidos. Normalizar PROFESOR→DOCENTE y ADMINISTRADOR→ADMIN. Limitar también el ZIP descomprimido.
2. Validar todo antes de escribir. En una transacción, crear importación, usuarios CREADO con contraseña aleatoria desconocida, filas y tareas ACTIVACION asincrónicas. Asignar sede del administrador autenticado. Colisión concurrente: 409 y rollback completo. Errores de archivo/datos: 422 con fila/campo/mensaje.
3. Exponer plantilla, importación, detalle y reintento bajo `/api/admin/usuarios`. Solo ADMIN/ADMINISTRADOR verificados; detalle y reintento restringidos a la sede del administrador. Reintentar únicamente la última tarea fallida de cuentas pendientes sin otra tarea activa; conservar historial y bloquear usuario para coordinar con B3/B5.
4. Probar lector, contrato HTTP y seguridad; añadir pruebas PostgreSQL de atomicidad, aislamiento por sede, colisiones y reintentos concurrentes. Ejecutar unidades y comprobaciones disponibles. Integraciones Docker se validan en el host si el sandbox impide acceso al socket.

Los correos permanecen en cola hasta B5. No se generan enlaces ni contraseñas temporales para los destinatarios. Frontend y móvil conservan sus ramas previstas `feature/auth-roles-importacion-front` y `feature/auth-roles-importacion-movil`.
