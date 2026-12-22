# KardexTock

Sistema web de gestión de inventarios y kárdex. Registra el catálogo (categorías, productos y proveedores), las entradas y salidas de almacén, el saldo por producto y el historial de cambios. Incluye interfaz con Thymeleaf y una API REST documentada con OpenAPI.

La zona horaria de la conexión y el validador de RUC siguen el contexto de operación en Perú (SUNAT, `America/Lima`). Los importes del tablero se muestran en soles (S/).

## Funcionalidades

- **Tablero.** Conteos de productos, categorías y proveedores, unidades en almacén, valorización del inventario, entradas y salidas del día, productos en stock crítico (`stock <= stock mínimo`) y los 8 movimientos más recientes. Gráfico de los últimos 6 meses (Chart.js 4) con una tabla equivalente.
- **Catálogo.** Alta, edición y baja de categorías, productos y proveedores. El RUC se valida con el algoritmo de SUNAT (11 dígitos, prefijos `10`, `15`, `16`, `17` o `20` y dígito verificador).
- **Movimientos.** Entrada y salida, con tipo de operación y documento de sustento. Una salida que dejaría el stock en negativo se rechaza, también si llegan varias a la vez: cada producto se bloquea mientras se actualiza. Un movimiento no se borra: el administrador lo anula con un motivo y queda registrado el inverso. El stock inicial de un producto nuevo se registra como entrada, así el kárdex parte del origen.
- **Kárdex.** Saldo de apertura anterior al rango `desde`/`hasta` (ambos inclusive) y saldo acumulado por movimiento. Vista en unidades o valorizada con costo promedio ponderado móvil.
- **Excel.** Kárdex, movimientos, inventario y hoja de conteo, con datos de la empresa, fórmulas y formato de impresión. También los registros mensuales con la estructura de los formatos 12.1 (unidades físicas) y 13.1 (valorizado) de SUNAT.
- **Conteo físico.** Se abre un conteo, se ingresan las cantidades sin ver el stock en pantalla y el administrador aprueba los ajustes.
- **Importación masiva (solo administrador).** Productos y proveedores desde `.xlsx` o `.csv`, con plantilla descargable. Tope de 5 MB y 2 000 filas. Las filas válidas se guardan en una transacción; las rechazadas se pueden descargar con el motivo.
- **Auditoría.** Hibernate Envers guarda cada cambio de producto (nombre, descripción, precio, stock mínimo y categoría) con el usuario autenticado. El stock no entra en esa vista: su historia está en el kárdex.
- **Seguridad.** Formulario de acceso en la web y HTTP Basic en la API. Roles `ADMIN` y `OPERADOR`. Contraseñas con BCrypt.
- **Alertas opcionales.** Correo cuando una salida deja un producto en su stock mínimo o por debajo. Se envía después de confirmar la transacción; si el correo falla, el movimiento se conserva y el error queda en el log.
- **API REST.** JSON con DTOs, paginación (máximo 100 por página) y errores en Problem Details (RFC 9457).

- **Servidor MCP (opcional).** Una IA como Claude consulta el inventario en lenguaje natural, con OAuth 2.1 y sin poder modificar nada. Ver [Servidor MCP](#servidor-mcp).

## Stack

| Pieza | Tecnología |
| :--- | :--- |
| Lenguaje | Java 21 |
| Framework | Spring Boot 4.1.0 (Spring MVC, validación, Data JPA) |
| Vistas | Thymeleaf, Bootstrap 5.3, Bootstrap Icons, Chart.js 4.4 |
| Seguridad | Spring Security |
| API | springdoc-openapi 3.1.1 (Swagger UI) |
| IA | Spring AI 2.1.1 (servidor MCP) y Spring Authorization Server (OAuth 2.1) |
| Persistencia | Hibernate, MySQL 8 (`inventario_db`) |
| Migraciones | Flyway (`src/main/resources/db/migration`) |
| Pruebas | JUnit 5, H2 en modo MySQL |
| Auditoría | Spring Data Envers |
| Excel | Apache POI 5.4.1 |
| Correo | Spring Mail (opcional) |
| Logs | Logback (`logback-spring.xml`) |
| CI | GitHub Actions (`.github/workflows/ci.yml`) |
| Contenedores | Dockerfile multi-stage (JDK 21 + JRE 21) y Docker Compose |

## Arquitectura

Paquete base `com.kardextock`. Clase principal `KardexTockApplication`.

| Paquete | Responsabilidad |
| :--- | :--- |
| `controller` | Pantallas MVC: inicio, login, categorías, productos, proveedores, movimientos, kárdex e importación |
| `api` / `api.dto` | API REST bajo `/api/**` y DTOs de solicitud y respuesta |
| `mcp` | Servidor MCP: herramientas de consulta y su acceso por OAuth |
| `service` | Reglas de negocio transaccionales |
| `model` / `repository` | Entidades JPA y Spring Data |
| `config` | Seguridad, OpenAPI, auditoría Envers y usuarios iniciales |
| `validation` | `@Ruc` / `RucValidator` |
| `exception` | `NegocioException`, `RecursoNoEncontradoException` |
| `dto` | Proyecciones de la web (kárdex, tablero, importación) |

Dos cadenas de Spring Security (y dos más, para OAuth y `/mcp`, si se habilita el servidor MCP):

1. **`/api/**`** (`@Order(1)`). HTTP Basic, sesión `STATELESS`, CSRF desactivado. Sin credenciales responde 401.
2. **Web** (`@Order(2)`). Login por formulario. Públicas: `/login`, `/css/**`, `/favicon.ico`, `/error`.

| Acción | ADMIN | OPERADOR |
| :--- | :---: | :---: |
| Consultar tablero, listas, kárdex y Excel | sí | sí |
| Registrar movimientos (`/movimientos/**`, `POST /api/movimientos`) | sí | sí |
| Registrar cantidades de un conteo físico | sí | sí |
| Abrir, aprobar o cancelar un conteo; anular movimientos; ingresar costos | sí | no |
| Crear o editar productos, categorías y proveedores; importar | sí | no |
| `POST /api/productos` y `PUT /api/productos/**` | sí | no |

La primera vez que la tabla `usuarios` está vacía, `UsuariosIniciales` crea `admin` (ADMIN) y `operador` (OPERADOR) con `ADMIN_PASSWORD` y `OPERADOR_PASSWORD`. Si alguna falta, genera una contraseña de 14 caracteres y la escribe **una sola vez** en el log de arranque.

## Estructura

```
src/main/java/com/kardextock/     código
src/main/resources/templates/     pantallas Thymeleaf
src/main/resources/db/migration/  V1 a V5
src/main/resources/application.properties
src/main/resources/application-prod.properties
src/test/java/                    pruebas (H2, sin MySQL)
.github/workflows/ci.yml
Dockerfile
docker-compose.yml
.env.example
```

## Requisitos

- **Local:** JDK 21, MySQL 8 y las variables de `.env`. El Maven Wrapper (`./mvnw`) descarga Maven 3.9.16.
- **Docker:** Docker Engine y Docker Compose v2. No hace falta Java ni MySQL en el host.
- **Pruebas y CI:** solo JDK 21. Usan H2 en memoria y no leen `.env`.

## Variables de entorno

No hay contraseñas en `application.properties` ni en `application-prod.properties`. La contraseña de MySQL es obligatoria (`${DB_PASSWORD}`, sin valor por defecto). El resto de secretos también llega por entorno.

Copia la plantilla y edítala. `.env` está en `.gitignore`.

```bash
cp .env.example .env
```

| Variable | Obligatoria | Uso |
| :--- | :--- | :--- |
| `DB_PASSWORD` | sí, para arrancar contra MySQL | Contraseña JDBC. Sin valor por defecto |
| `DB_USERNAME` | no | Usuario JDBC. Por defecto `kardextock`. En local puede ser `root` |
| `DB_URL` | no | JDBC. Por defecto `localhost:3306/inventario_db` (zona `America/Lima`) |
| `MYSQL_ROOT_PASSWORD` | sí, con Docker Compose | Contraseña de `root` del contenedor MySQL. La app no la usa |
| `MYSQL_PORT` | no | Puerto de MySQL en el host. Por defecto `3306` |
| `APP_PORT` | no | Puerto HTTP publicado por Compose. Por defecto `8080` |
| `ADMIN_PASSWORD` | no | Clave inicial de `admin`. Si falta, se genera y se loguea una vez |
| `OPERADOR_PASSWORD` | no | Igual para `operador` |
| `EMPRESA_RAZON_SOCIAL`, `EMPRESA_RUC`, `EMPRESA_DIRECCION` | no | Encabezado de los Excel. Sin ellas, los formatos SUNAT salen con "NO CONFIGURADO" |
| `MCP_HABILITADO` | no | `true` publica el servidor MCP en `/mcp`. Por defecto `false` |
| `MCP_CLIENTE_SECRETO` | si se habilita MCP | Secreto que la IA presenta al conectarse; 32 caracteres o más. Sin él la app no arranca |
| `MCP_REDIRECCIONES` | no | Direcciones de retorno permitidas, separadas por coma. Por defecto, las apps de Claude y `http://localhost:8765/callback` |
| `ALERTAS_CORREO` | no | `true` activa el correo de stock crítico. Por defecto `false` |
| `ALERTAS_DESTINATARIOS` | si hay alertas | Correos separados por coma |
| `ALERTAS_REMITENTE` | no | Remitente. Si falta, el servidor usa la cuenta SMTP |
| `spring.mail.host`, `spring.mail.username`, `spring.mail.password` | si hay alertas con Maven | Maven importa `.env` como properties |
| `SPRING_MAIL_HOST`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` | si hay alertas con Docker | Mismo dato, en forma de variable de entorno |
| `SERVER_PORT` | no | Solo `./mvnw spring-boot:run` o `java -jar`. Por defecto `8080` |

Con Gmail, `spring.mail.password` es una contraseña de aplicación. El puerto SMTP queda en `587` con STARTTLS y un tiempo de espera de 5 segundos.

`application-prod.properties` (perfil `prod`) pone `spring.jpa.hibernate.ddl-auto=validate` y activa la caché de Thymeleaf. Compose arranca con `SPRING_PROFILES_ACTIVE=prod`. En desarrollo, sin ese perfil, Hibernate usa `update` y Flyway sigue aplicando migraciones (`baseline-on-migrate` para bases que ya existían).

## Ejecución con Docker Compose

El `Dockerfile` compila con Maven y Eclipse Temurin 21 y ejecuta la aplicación con el JRE 21 y un usuario sin root. Es el mismo que usa el despliegue en Render (ver [DESPLIEGUE.md](DESPLIEGUE.md)). Compose levanta MySQL 8.4 (`inventario_db`, charset `utf8mb4`) y la aplicación. Flyway crea el esquema al arrancar.

`DB_USERNAME` del `.env` **no puede ser `root`**: la imagen oficial de MySQL no acepta `MYSQL_USER=root`. El ejemplo usa `kardextock`.

```bash
cp .env.example .env
# Edita DB_PASSWORD, MYSQL_ROOT_PASSWORD, ADMIN_PASSWORD y OPERADOR_PASSWORD.
docker compose up --build
```

- Aplicación: http://localhost:8080 (o el `APP_PORT` que hayas puesto)
- MySQL en el host: `localhost:${MYSQL_PORT:-3306}`, base `inventario_db`
- Swagger UI: http://localhost:8080/swagger-ui.html

`DB_URL` dentro del contenedor apunta a `mysql:3306` aunque `.env` no lo defina. La app reintenta la conexión hasta 60 segundos mientras MySQL pasa el healthcheck.

```bash
docker compose down          # detiene los contenedores
docker compose down -v       # además borra el volumen de MySQL
```

## Ejecución local con Maven

MySQL 8 debe estar en marcha y la base `inventario_db` creada. El usuario de `.env` necesita permiso sobre esa base.

```sql
CREATE DATABASE inventario_db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
```

Si ese MySQL solo tiene `root`, pon `DB_USERNAME=root` en `.env`.

```bash
cp .env.example .env
chmod +x mvnw
./mvnw spring-boot:run
```

Otro puerto, sin tocar archivos: `SERVER_PORT=9090 ./mvnw spring-boot:run`.

Perfil de producción en local:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=prod
```

El jar ejecutable:

```bash
./mvnw -B package -DskipTests
java -jar target/kardextock.jar
```

`java -jar` también lee `.env` del directorio de trabajo, porque `spring.config.import` apunta a `file:.env`.

## Pruebas

`src/test/resources/application.properties` sustituye la conexión por H2 en memoria (`MODE=MySQL`), desactiva Flyway (salvo en las pruebas de migraciones, que aplican `V1` a `V5`, también sobre datos antiguos, y validan el esquema con el perfil `prod`) y define claves solo de prueba. No hace falta MySQL ni `.env`.

```bash
./mvnw test
```

La suite cubre el arranque del contexto, el kárdex, el costo promedio, las ventas simultáneas, las anulaciones, el conteo físico, los formatos SUNAT, el validador de RUC, los usuarios iniciales, el notificador de stock, la capa web (`@WebMvcTest`), la API, la auditoría, la seguridad, la tendencia mensual, los logs, la importación (incluida una subida multipart con CSRF sobre Tomcat), el servidor MCP (conexión OAuth completa) y las migraciones.

CI (`.github/workflows/ci.yml`) ejecuta `./mvnw test` con Temurin 21 en cada pull request y en cada push a `main`. Si fallan, adjunta `target/surefire-reports/` y `target/logs/`.

## Interfaz web

Tras iniciar sesión: http://localhost:8080

| Ruta | Qué hace |
| :--- | :--- |
| `/` | Tablero |
| `/login` | Acceso (pública) |
| `/categorias`, `/productos`, `/proveedores` | Listados. Altas y bajas: solo ADMIN |
| `/productos/{id}/historial` | Cambios auditados del producto |
| `/movimientos` | Listado filtrable. `/movimientos/excel` descarga `.xlsx` |
| `/movimientos/nuevo` | Registrar entrada o salida (ADMIN y OPERADOR) |
| `/productos/excel` | Inventario general en `.xlsx` |
| `/productos/costos` | Costo de los productos que tienen stock sin valorizar (ADMIN) |
| `/kardex` | Kárdex por producto y fechas; `vista=valorizado` agrega costos. `/kardex/excel` descarga `.xlsx` |
| `/kardex/sunat` | Formatos 12.1 y 13.1 de un mes, por producto o de todo el almacén |
| `/conteos` | Conteos físicos y sus ajustes |
| `/importar/productos`, `/importar/proveedores` | Importación (ADMIN): formulario, `/plantilla` y `/rechazadas` |

## API REST y Swagger

Swagger UI: http://localhost:8080/swagger-ui.html  
Especificación: http://localhost:8080/v3/api-docs

Esas rutas pasan por el login web. Dentro de Swagger, **Authorize** usa el mismo usuario con HTTP Basic.

La API pide `Authorization: Basic ...` en cada llamada. Paginación: `pagina` desde 0 y `tamano` hasta 100 (por defecto 20).

| Método | Ruta | Rol |
| :--- | :--- | :--- |
| `GET` | `/api/productos` | autenticado. Filtros: `texto`, `categoriaId`, `stockCritico` |
| `GET` | `/api/productos/{id}` | autenticado |
| `GET` | `/api/productos/{id}/kardex` | autenticado. `desde` y `hasta` en ISO-8601 |
| `POST` | `/api/productos` | ADMIN. El stock inicial queda como entrada |
| `PUT` | `/api/productos/{id}` | ADMIN. No modifica el stock (`stockInicial` se ignora) |
| `GET` | `/api/movimientos` | autenticado. Filtros: `productoId`, `tipo`, `desde`, `hasta` |
| `GET` | `/api/movimientos/{id}` | autenticado |
| `POST` | `/api/movimientos` | ADMIN u OPERADOR |
| `POST` | `/api/movimientos/{id}/anulacion` | ADMIN. Requiere un motivo |
| `GET` | `/api/categorias` | autenticado |
| `GET` | `/api/proveedores` | autenticado |
| `GET` | `/api/dashboard` | autenticado |

Errores de la API (`application/problem+json`):

| Estado | Cuándo |
| :--- | :--- |
| 400 | Cuerpo inválido. La propiedad `errores` detalla cada campo |
| 401 | Sin credenciales o credenciales incorrectas |
| 403 | Rol insuficiente |
| 404 | El registro no existe |
| 422 | Regla de negocio (stock insuficiente, fechas invertidas, etc.) |

Ejemplo:

```bash
curl -u admin:tu_clave -H 'Content-Type: application/json' \
  -d '{"productoId":1,"tipo":"SALIDA","cantidad":2,"observacion":"Venta"}' \
  http://localhost:8080/api/movimientos
```

## Servidor MCP

[MCP](https://modelcontextprotocol.io) es el protocolo con el que una IA usa herramientas externas. Con el servidor habilitado se puede preguntar, por ejemplo, "¿qué productos debo reponer?" o "¿qué salió de azúcar en noviembre?", y la IA responde con los datos reales.

| Herramienta | Qué devuelve |
| :--- | :--- |
| `resumen_inventario` | Indicadores generales y productos en stock crítico |
| `buscar_productos` | Productos por texto, categoría o stock crítico |
| `kardex_producto` | Kárdex de un producto, en unidades y valorizado (los 200 movimientos más recientes) |
| `listar_movimientos` | Entradas y salidas por producto, tipo y fechas |
| `tendencia_mensual` | Unidades que entraron y salieron por mes |
| `listar_categorias`, `listar_proveedores` | Catálogo |

**Seguridad**

- Solo lectura: no hay herramientas que registren o cambien datos, y todas corren en transacciones de solo lectura.
- OAuth 2.1 con PKCE. Cada persona entra con su usuario de KardexTock y acepta el permiso; la IA nunca ve la contraseña.
- El token dura una hora (renovable por 30 días), solo sirve para `/mcp` y deja de funcionar si se desactiva al usuario.
- Un único cliente con secreto y direcciones de retorno fijas; no hay registro abierto de clientes.

**Habilitarlo:** define `MCP_HABILITADO=true` y `MCP_CLIENTE_SECRETO` (`openssl rand -hex 32`) y reinicia.

**Conectar Claude** (web, escritorio o móvil; también en el plan gratuito, que admite un conector personalizado). Necesita una dirección HTTPS pública:

1. En <https://claude.ai/customize/connectors>, **Add custom connector**.
2. URL: `https://tu-dominio/mcp`. En las opciones de OAuth, Client ID `kardextock-mcp` y, como Client Secret, el valor de `MCP_CLIENTE_SECRETO`.
3. **Connect**, inicia sesión en KardexTock y pulsa **Permitir**.

**Conectar Claude Code** (sirve también con la app en local; pide el secreto al ejecutarlo):

```bash
claude mcp add --transport http --client-id kardextock-mcp --client-secret --callback-port 8765 \
  kardextock http://localhost:8080/mcp
```

Después, `/mcp` dentro de Claude Code para iniciar sesión.

## Logs

Con `logging.file.path=logs` (en pruebas, `target/logs`):

| Archivo | Contenido | Retención |
| :--- | :--- | :--- |
| `logs/kardextock.log` | Desde INFO | 30 días, rota cada día o a los 10 MB, tope 1 GB |
| `logs/kardextock-error.log` | Solo ERROR | 90 días, tope 500 MB |

El SQL de Hibernate no se imprime en consola (`spring.jpa.show-sql=false`). Para verlo: `logging.level.org.hibernate.SQL=DEBUG`. El paquete de la aplicación se ajusta con `logging.level.com.kardextock`.

## Base de datos

`V1__esquema_inicial.sql` crea `categorias`, `proveedores`, `productos`, `movimientos`, `usuarios`, `revisiones` y `productos_aud`. `V2` agrega código, unidad de medida, tipo de operación y documento; `V3`, los costos; `V4`, las anulaciones y las tablas `conteos` y `conteo_detalles`; `V5`, la tabla de autorizaciones OAuth del servidor MCP. Un proveedor tiene RUC único. Un producto pertenece a una categoría. Un movimiento apunta a un producto y, si aplica, a un proveedor, y guarda quién lo registró.
