# Plan Técnico — KardexTock

Documento de referencia técnica de **KardexTock** (sistema de gestión de inventarios y Kardex). Describe la arquitectura implementada actualmente en el repositorio, las decisiones técnicas vigentes y la hoja de ruta para las siguientes iteraciones.

---

## 1. Stack Tecnológico

| Componente | Tecnología / Versión | Propósito |
| :--- | :--- | :--- |
| Lenguaje | Java 21 | Plataforma de ejecución |
| Framework | Spring Boot 4.1.0 | Núcleo web, DI, configuración y pruebas |
| Vistas Web | Spring MVC + Thymeleaf + CSS | Interfaz SSR (`src/main/resources/templates/`) |
| Persistencia | Spring Data JPA / Hibernate | ORM y repositorios |
| Base de Datos | MySQL (`mysql-connector-j`) / H2 (test) | Almacenamiento en producción/dev y pruebas en memoria |
| Seguridad | Spring Security (BCrypt) | Autenticación web por formulario y HTTP Basic en API |
| Auditoría | Spring Data Envers | Historial de revisiones de entidades de catálogo |
| API & Docs | SpringDoc OpenAPI 3.1.1 | Documentación Swagger UI (`/swagger-ui.html`) |
| Reportes | Apache POI 5.4.1 (`poi-ooxml`) | Exportación de Kardex y movimientos a `.xlsx`; importación masiva desde `.xlsx`/`.csv` |
| Logging | Logback (`logback-spring.xml`) | Logs rotados por tamaño/fecha y archivo dedicado de errores |
| Migraciones | Flyway (`flyway-mysql`) | Esquema versionado en `src/main/resources/db/migration` |
| Correo | Spring Mail (opcional) | Alerta cuando un producto llega a su stock mínimo |
| Gráficos | Chart.js 4 (CDN) | Entradas vs. salidas por mes en el dashboard |
| CI | GitHub Actions | `./mvnw test` en cada pull request (`.github/workflows/ci.yml`) |

---

## 2. Arquitectura del Sistema

La aplicación sigue una arquitectura en capas dentro del paquete base `com.example.demo`:

- **Presentación Web (`controller/`)**: Controladores MVC (`InicioController`, `ProductoController`, `CategoriaController`, `ProveedorController`, `MovimientoController`, `KardexController`, `LoginController`) junto con utilidades transversales (`FormularioAdvice`, `UsuarioActualAdvice`, `DescargaExcel`, `UrlUtil`).
- **API REST (`api/`, `api/dto/`)**: Endpoints JSON bajo `/api/**` (`ProductoApiController`, `MovimientoApiController`, `CatalogoApiController`), paginación controlada (`ApiPaginas`, máximo 100 elementos por página) y manejo uniforme de errores (`ApiErrorHandler`).
- **Lógica de Negocio (`service/`)**: Servicios transaccionales (`ProductoService`, `CategoriaService`, `ProveedorService`, `MovimientoService`, `KardexService`, `DashboardService`, `ReporteExcelService`, `AuditoriaService`, `UsuarioDetailsService`).
- **Persistencia (`model/`, `repository/`)**: Entidades JPA (`Producto`, `Categoria`, `Proveedor`, `Movimiento`, `Usuario`, `Revision`) y repositorios Spring Data JPA.
- **Validación y Excepciones (`validation/`, `exception/`)**: Validación personalizada de RUC (`@Ruc`, `RucValidator`) y excepciones de dominio (`NegocioException`, `RecursoNoEncontradoException`).

---

## 3. Diseño Técnico por Módulo

### 3.1 Modelo de Dominio y Reglas de Negocio
- **Catálogo (`Categoria`, `Proveedor`, `Producto`)**: Los productos referencian categoría y stock mínimo. Al crear un producto con stock inicial, el sistema lo registra como un movimiento de tipo `ENTRADA` para mantener la trazabilidad desde el origen.
- **Movimientos (`Movimiento`, `TipoMovimiento`)**: Soporta `ENTRADA` y `SALIDA`. En salidas se valida disponibilidad de stock para evitar saldos negativos.
- **Kardex (`KardexService`, `Kardex`, `FilaKardex`)**: Calcula dinámicamente el saldo de apertura previo al rango de fechas (`desde`/`hasta`) y acumula entradas y salidas cronológicamente.
- **Dashboard (`DashboardService`, `ResumenDashboard`)**: Consolida conteos de catálogo, unidades totales, valorización de inventario, entradas/salidas del día, productos en stock crítico (`stock <= stockMinimo`) y últimos 8 movimientos.

### 3.2 Seguridad y Control de Acceso (`SeguridadConfig`)
Se configuran dos cadenas de filtros independientes:

1. **API REST (`/api/**`, `@Order(1)`)**:
   - Autenticación **HTTP Basic**, política de sesión `STATELESS` y CSRF deshabilitado.
   - `POST /api/productos` y `PUT /api/productos/**` restringidos a `ADMIN`.
   - `POST /api/movimientos` permitido a `ADMIN` y `OPERADOR`.
   - Cualquier otro endpoint `/api/**` requiere autenticación.
2. **Web MVC (`@Order(2)`)**:
   - Rutas públicas: `/login`, `/css/**`, `/favicon.ico`, `/error`.
   - Operaciones de escritura sobre `/categorias/**`, `/productos/**` y `/proveedores/**` restringidas a `ADMIN`.
   - Registro de movimientos (`/movimientos/nuevo`, `/movimientos/guardar`) permitido a `ADMIN` y `OPERADOR`.
   - Usuarios iniciales (`admin`, `operador`) sembrados en arranque vía `UsuariosIniciales` leyendo `ADMIN_PASSWORD` / `OPERADOR_PASSWORD` desde `.env` (con generación aleatoria única en log si no se definen).

### 3.3 Auditoría (`AuditoriaConfig`, `AuditoriaService`, `Revision`)
- Integración con **Spring Data Envers** mediante entidad de revisión personalizada (`Revision`) y `RevisionListenerUsuario` para capturar el usuario autenticado en cada cambio.
- `AuditoriaService.historialDeProducto(Long)` reconstruye el detalle campo por campo (`Nombre`, `Descripción`, `Precio`, `Stock mínimo`, `Categoría`) en orden descendente. El stock no se audita en esta vista porque su trazabilidad completa reside en el Kardex.

### 3.4 Observabilidad y Configuración (`application.properties`, `logback-spring.xml`)
- Credenciales externas mediante `spring.config.import=optional:file:.env[.properties]`.
- Logs en `logs/kardextock.log` (nivel `INFO`, rotación diaria o cada 10 MB, retención de 30 días, tope de 1 GB) y `logs/kardextock-error.log` (solo `ERROR`, retención de 90 días, tope de 500 MB).
- `spring.jpa.show-sql=false` para evitar salida sin formato fuera de Logback.

### 3.5 Estrategia de Pruebas (`src/test/java/com/example/demo/`)
- **Unitarias**: `KardexServiceTest`, `RucValidatorTest`, `UsuariosInicialesTest`, `NotificadorStockCriticoTest`.
- **Capa Web (`@WebMvcTest`)**: `KardexControllerTest`, `MovimientoControllerTest`, `ProductoControllerTest`.
- **Integración (con H2)**: `ApiRestIntegracionTest`, `AuditoriaIntegracionTest`, `KardexTockIntegracionTest`, `RegistroDeLogsTest`, `SeguridadIntegracionTest`, `TendenciaMensualTest`, `AlertaStockCriticoTest`, `MigracionesFlywayTest` (migraciones + `ddl-auto=validate` con el perfil `prod`), `ImportacionServiceTest`, `ImportacionWebTest`, `ImportacionServidorTest` (Tomcat real: subida multipart con CSRF).

---

## 4. Estado de Avance y Hoja de Ruta

### Completado / En Rama Actual (`fase-2-funcionalidades`)
- [x] **Fase 1 — Estabilización y Calidad**: Correcciones de validación (`RucValidator`), manejo de credenciales por `.env`, configuración de `logback-spring.xml` y ampliación de pruebas unitarias y `@WebMvcTest`.
- [x] **Fase 2 — Seguridad, Auditoría y API REST**: Spring Security (`ADMIN` / `OPERADOR`), auditoría con Spring Data Envers e historial de productos, endpoints REST `/api/**` con OpenAPI/Swagger y suite de pruebas de integración.
  - *Acción inmediata*: Ejecutar la suite completa de pruebas (`./mvnw test`), revisar cambios pendientes en `git status` y consolidar el commit de la rama `fase-2-funcionalidades`.

### Fase 3 — Mejoras Técnicas (implementadas en `fase-2-funcionalidades`, pendientes de commit)
1. [x] **Migraciones Versionadas de Base de Datos (Prioridad Alta)**:
   - Incorporar **Flyway** (o Liquibase) y migrar `spring.jpa.hibernate.ddl-auto` de `update` a `validate` en entornos productivos, versionando tanto las tablas de negocio como las tablas de auditoría (`revinfo`, `*_aud`).
   - *Hecho*: `db/migration/V1__esquema_inicial.sql` (incluye `revisiones` y `productos_aud`); `baseline-on-migrate` para bases ya existentes; perfil `prod` (`application-prod.properties`) con `ddl-auto=validate`; desarrollo sigue con `update`.
2. [x] **Importación Masiva de Catálogo**:
   - Añadir carga por lotes de productos y proveedores desde archivos `.xlsx`/`.csv` reutilizando Apache POI, con validación previa por fila y reporte descargable de filas rechazadas.
   - *Hecho*: `/importar/{productos|proveedores}` (solo ADMIN): plantilla descargable, máximo 5 MB / 2000 filas, filas válidas en una transacción, rechazadas descargables con su motivo para corregir y re-subir.
3. [x] **Analítica y Alertas de Stock Crítico**:
   - Exponer serie temporal mensual (entradas vs. salidas) para visualización en el dashboard.
   - Implementar tarea programada (`@Scheduled`) o notificación por correo ante productos que caigan por debajo de `stockMinimo`.
   - *Hecho*: gráfico Chart.js de los últimos 6 meses con tabla accesible; correo (desactivado por defecto, `ALERTAS_CORREO`) cuando una salida deja el producto en su stock mínimo, enviado tras confirmar la transacción.
4. [~] **Endurecimiento de API y CI/CD**:
   - Evaluar autenticación basada en tokens (JWT o API Keys) si la API REST se expone a clientes externos continuos, además de rate limiting.
   - Configurar pipeline CI (GitHub Actions) que ejecute `./mvnw test` en cada pull request.
   - *Hecho*: `.github/workflows/ci.yml`. *Evaluado, no implementado*: JWT/API keys y rate limiting, porque hoy la API solo la usan usuarios internos con HTTP Basic. Si se abre a clientes externos: API keys por cliente y límite de peticiones (p. ej. Bucket4j) en `/api/**`.
