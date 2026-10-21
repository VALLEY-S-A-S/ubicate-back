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