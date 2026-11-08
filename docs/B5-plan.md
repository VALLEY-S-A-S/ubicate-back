# B5 — Envío asíncrono de activaciones

Rama: `feature/auth-roles-importacion-back`. Requiere B1–B4. No modifica migraciones ni incluye frontend/móvil.

1. Cola persistente: seleccionar hasta 20 tareas ACTIVACION asíncronas pendientes y vencidas o con reserva ENVIANDO vencida. Consultar ids sin precargar entidades; bloquear primero usuario con SKIP LOCKED y después correo, revalidando estado y vencimiento. Orden compatible con B3/B4: usuario → tokens → correo. Nunca tocar correos históricos con procesamiento_async=false.
2. Reservar durante cinco minutos, incrementar intentos y asignar UUID de intento. Emitir enlace de 24 horas dentro de la transacción: invalidar tokens previos y guardar únicamente SHA-256. El enlace en claro solo vive en un objeto sin representación de contenido en toString.
3. Tras commit y última comprobación de estado/reserva, construir correo de activación con HTML escapado y alternativa de texto. SMTP fuera de transacción; no enviar contraseñas. Completar resultado bajo bloqueo de usuario, comprobando UUID y estado para impedir que respuestas tardías sobrescriban recuperación o cancelación.
4. Máximo tres intentos, esperas de uno y cinco minutos. Un proceso caído se recupera al vencer su reserva; consume un intento. El tercer intento abandonado termina FALLIDO. Una cuenta activada/suspendida/incompatible cancela la tarea. Conservar registros históricos y mensajes de error sin token, correo ni contenido de excepción.
5. Programador con fixedDelay de 10 segundos, lote máximo de 20; configurable mediante MAIL_WORKER_ENABLED y desactivado en integraciones para ejecución determinista. Propiedades SMTP existentes mantienen tiempos de espera de cinco segundos.
6. Pruebas unitarias de mensajes y ciclo; PostgreSQL para reservas exclusivas, recuperación, límites, rollback, token persistido antes de SMTP, cancelación y fencing de respuestas tardías. Regresión de B1–B4.

La entrega SMTP no ofrece exactamente una vez: si el servidor aceptó el mensaje y el proceso cae antes de guardar ENVIADO, la recuperación puede reenviarlo. El nuevo intento invalida el enlace anterior. Una activación concurrente posterior a la última comprobación puede coincidir con un correo en vuelo; su resultado nunca reabre la cuenta ni restaura una tarea cancelada.
