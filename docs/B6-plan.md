# B6 — Matriz de permisos, perfil propio y regresión de autenticación

Rama: `feature/auth-roles-importacion-back`. Requiere B1–B5; conserva V13.

1. Cerrar la matriz acordada: ADMIN/ADMINISTRADOR administran importaciones, bloques y espacios; ADMIN/ADMINISTRADOR, ESTUDIANTE y DOCENTE usan reservas; LOGISTICA y OPERARIO consultan perfil y búsqueda, sin reservas ni administración. Los catálogos y búsqueda GET existentes conservan acceso público. La selección web/móvil continúa siendo responsabilidad de cada cliente; el servidor autoriza cada operación por rol.
2. Centralizar los roles admitidos y la condición de sesión habilitada (VERIFICADO, contraseña definida y rol conocido). El filtro JWT comprobará tokenVersion, estado y autoridades contra una sola lectura actual del usuario, sin confiar en la claim rol ni cargar nuevamente la cuenta. Conservar compatibilidad ADMINISTRADOR sin cambiar sus datos ni el formato de login.
3. Añadir GET `/api/auth/me` para consultar exclusivamente el perfil del principal autenticado, con no-store. Devolver id, nombre, correoInstitucional, rol, sedeId, codigoInstitucional y programa; no devolver JWT, hash, versión ni enlaces. Sin parámetros para seleccionar otra cuenta.
4. Precisar métodos de rutas públicas, permitir preflight CORS antes de las rutas administrativas y unificar ADMINISTRADOR en reservas. No añadir edición de roles/estados ni cambios de permisos no acordados.
5. Probar matriz HTTP, JWT firmado/expirado/adulterado, revocación por tokenVersion, estados no habilitados, rol actualizado en BD y ausencia de datos sensibles en perfil. Integración PostgreSQL con JWT real y SMTP simulado, programador desactivado. Regresión de B1–B5.

Al cerrar este bloque, el backend queda preparado para las etapas frontend (`feature/auth-roles-importacion-front`) y móvil (`feature/auth-roles-importacion-movil`). Las verificaciones que requieran Docker deben ejecutarse en el host cuando el sandbox no permita conectarse a su socket.
