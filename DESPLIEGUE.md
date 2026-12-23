# Publicar KardexTock gratis (GitHub + TiDB Cloud + Render)

Resultado final: la aplicación en una dirección pública como `https://kardextock.onrender.com`, con su base de datos MySQL en la nube, sin pagar dominio ni servidor.

| Pieza | Servicio | Costo |
|---|---|---|
| Código | GitHub (tu repositorio KardexTock, rama `despliegue-render`) | Gratis |
| Base de datos (compatible con MySQL) | TiDB Cloud Starter | Gratis (5 GB, sin tarjeta) |
| Servidor de la aplicación | Render, plan Free, con el `Dockerfile` | Gratis (sin tarjeta) |

> **¿Por qué no Aiven?** Aiven dejó de crear bases MySQL gratuitas el 6 de noviembre de 2026 (solo queda PostgreSQL gratis o MySQL desde 5 USD al mes). TiDB Cloud habla el mismo protocolo de MySQL, así que el proyecto funciona sin cambiar código: se probó la imagen Docker contra TiDB con 512 MB de memoria y Flyway creó las tablas, se iniciaron los usuarios y el kardex calculó bien los saldos.

---

## 0. Archivos que se agregaron o cambiaron (rama `despliegue-render`)

Todo esto está en la rama **`despliegue-render`** del repositorio. `main` queda igual; Render despliega desde esta rama.

| Archivo | Qué hace |
|---|---|
| `Dockerfile` | Compila el proyecto con Maven y Java 21 y arma una imagen liviana solo con el JRE. Arranca con el perfil `prod`. |
| `.dockerignore` | Evita copiar `target/`, `logs/` y `.env` a la imagen. |
| `render.yaml` | Plantilla (Blueprint) de Render: servicio web gratuito con Docker, rama `despliegue-render` y la lista de variables. |
| `.env.example` | Ejemplo de variables, **sin valores reales**. |
| `src/main/resources/application.properties` | La URL de la base ahora se lee de `DB_URL` y el puerto de `PORT`. En tu PC, sin esas variables, sigue usando `localhost:3306/inventario_db` y el puerto 8080, igual que antes. |
| `src/main/resources/application-prod.properties` | Ajustes de nube: HTTPS detrás del proxy de Render, pocas conexiones renovadas cada 5 minutos y dialecto MySQL fijo (TiDB lo necesita). |

No se guardó ninguna contraseña en los archivos: todas van como variables de entorno en Render.

---

## 1. Traer la rama a tu PC (opcional)

Solo si quieres tenerla en tu computadora:

```bash
cd C:\REPOSITORIO\kardextock
git fetch origin
git switch despliegue-render
```

Cada `git push` a `despliegue-render` vuelve a desplegar en Render. Cuando quieras, puedes unir la rama a `main` con un pull request y cambiar la rama en Render (Settings → Build & Deploy → Branch).

> **Importante:** el repositorio es público. Nunca subas `.env` ni pongas contraseñas reales en `.env.example`.

---

## 2. Crear la base de datos gratuita en TiDB Cloud

1. Entra a <https://tidbcloud.com> y regístrate (puedes usar tu cuenta de GitHub o Google). No pide tarjeta.
2. Pulsa **Create Cluster / Create Instance** y elige el plan **Starter** (gratis).
   - **Región:** elige **AWS – N. Virginia (us-east-1)**. Así queda cerca del servidor de Render que crearemos en Virginia y la app responde más rápido.
   - Nombre: `kardextock`. Pulsa **Create**. Tarda menos de un minuto.
3. Abre el clúster y pulsa **Connect** (arriba a la derecha):
   - **Connection type:** Public.
   - **Connect with:** Java (o "General").
   - Pulsa **Generate Password** y **copia la contraseña en un lugar seguro** (no se vuelve a mostrar).
   - Anota el **HOST** (algo como `gateway01.us-east-1.prod.aws.tidbcloud.com`), el **PORT** (`4000`) y el **USERNAME** (algo como `3xAmPlE.root`, con un prefijo y punto).
   - Si te pide una lista de IP permitidas, agrega `0.0.0.0/0` (el plan gratuito de Render no tiene IP fija).
4. Crea la base de datos: en el menú del clúster abre **SQL Editor** y ejecuta:

   ```sql
   CREATE DATABASE inventario_db;
   ```

   No crees tablas: Flyway las crea solo al primer arranque.

5. Arma tu `DB_URL` reemplazando `HOST` por el tuyo:

   ```
   jdbc:mysql://HOST:4000/inventario_db?sslMode=VERIFY_IDENTITY&enabledTLSProtocols=TLSv1.2,TLSv1.3&serverTimezone=America/Lima
   ```

   La conexión va cifrada con TLS (TiDB Cloud lo exige) y el certificado lo valida Java sin instalar nada.

---

## 3. Publicar en Render

1. Entra a <https://render.com> y regístrate con **GitHub** (así Render puede ver tu repositorio). No pide tarjeta.
2. Pulsa **New + → Blueprint**.
   - Conecta tu cuenta de GitHub si lo pide, elige el repositorio `KardexTock` y la rama **`despliegue-render`**.
   - Render lee `render.yaml` y muestra el servicio **kardextock** (Docker, plan Free).
3. Render te pedirá los valores marcados como secretos. Completa:

   | Variable | Valor |
   |---|---|
   | `DB_URL` | La URL del paso 2.5 |
   | `DB_USERNAME` | El usuario de TiDB (con el prefijo, p. ej. `3xAmPlE.root`) |
   | `DB_PASSWORD` | La contraseña generada en TiDB |
   | `ADMIN_PASSWORD` | Contraseña que quieras para el usuario `admin` |
   | `OPERADOR_PASSWORD` | Contraseña que quieras para el usuario `operador` |
   | `EMPRESA_RAZON_SOCIAL`, `EMPRESA_RUC`, `EMPRESA_DIRECCION` | Opcionales: encabezan los reportes en Excel |

   `SPRING_PROFILES_ACTIVE=prod` y `ALERTAS_CORREO=false` ya vienen en el archivo.

4. Pulsa **Apply / Deploy Blueprint**. La primera compilación tarda unos 5 a 10 minutos (descarga Maven y las dependencias). Puedes seguirla en la pestaña **Logs**. Cuando veas `Started KardexTockApplication` y `Se creó el usuario inicial "admin"`, ya está.
5. La dirección pública aparece arriba del servicio, por ejemplo `https://kardextock.onrender.com`. Entra a `/login` con `admin` y la contraseña que pusiste en `ADMIN_PASSWORD`.
   - La API sigue en `/api/...` con HTTP Basic y Swagger en `/swagger-ui.html`.

**Alternativa sin Blueprint:** New + → **Web Service** → elige el repositorio y la rama `despliegue-render` → Language **Docker** → Region **Virginia (US East)** → Instance type **Free** → en **Environment** agrega las mismas variables de la tabla más `SPRING_PROFILES_ACTIVE=prod` → en Advanced, Health Check Path `/login` → **Create Web Service**.

**Actualizaciones:** cada `git push` a la rama `despliegue-render` vuelve a desplegar solo.

---

## 4. Lo que hay que saber del plan gratuito

- **Se duerme:** si nadie entra en 15 minutos, Render apaga la app. La siguiente visita tarda alrededor de un minuto en despertar. Después funciona normal.
- **750 horas al mes** de servidor gratis; como se duerme cuando no se usa, alcanza de sobra para una sola app.
- **Los datos están en TiDB**, no en Render, así que no se pierden al reiniciar. Los archivos de `logs/` dentro del servidor sí se borran; los registros se ven en la pestaña **Logs** de Render.
- **Usuarios iniciales:** `ADMIN_PASSWORD` y `OPERADOR_PASSWORD` solo se usan la primera vez (con la tabla de usuarios vacía). Cambiarlas después en Render no cambia las contraseñas ya creadas.
- **Alertas por correo:** Render Free bloquea los puertos de correo 25, 465 y 587, así que Gmail no funciona desde ahí. Si quieres activarlas, usa un proveedor que acepte el puerto **2525** (por ejemplo Brevo, gratis 300 correos/día) y agrega en Render: `ALERTAS_CORREO=true`, `ALERTAS_DESTINATARIOS`, `SPRING_MAIL_HOST=smtp-relay.brevo.com`, `SPRING_MAIL_PORT=2525`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`.

---

## 5. (Opcional) Probar la imagen en tu PC antes de subirla

Con Docker Desktop instalado, desde la carpeta del proyecto:

```bash
docker build -t kardextock .
docker run --rm -p 8080:8080 -e DB_URL="(tu URL de TiDB)" -e DB_USERNAME="..." -e DB_PASSWORD="..." -e ADMIN_PASSWORD="..." -e OPERADOR_PASSWORD="..." kardextock
```

Luego abre <http://localhost:8080/login>.

## 6. (Opcional) Llevar tus datos locales a la nube

Después del primer despliegue (cuando Flyway ya creó las tablas), exporta solo los datos de tu MySQL local, sin la tabla de usuarios ni la de Flyway:

```bash
mysqldump -u root -p --no-create-info --skip-triggers --ignore-table=inventario_db.flyway_schema_history --ignore-table=inventario_db.usuarios inventario_db > datos.sql
mysql -h HOST -P 4000 -u USUARIO_TIDB -p --ssl-mode=VERIFY_IDENTITY inventario_db < datos.sql
```

## 7. Actualizar una versión con datos

Al arrancar, Flyway agrega las columnas y tablas nuevas sin borrar nada. Aun así, saca antes una copia:

1. Descarga el certificado raíz [ISRG Root X1](https://letsencrypt.org/certs/isrgrootx1.pem), que firma el de TiDB Cloud.
2. Ejecuta la copia. No registres nada en la página mientras tanto, porque las tablas no se bloquean:

```bash
mysqldump -h HOST -P 4000 -u USUARIO_TIDB -p --ssl-mode=VERIFY_IDENTITY --ssl-ca=isrgrootx1.pem --skip-lock-tables --set-gtid-purged=OFF --column-statistics=0 --no-tablespaces --result-file=copia.sql inventario_db
```

3. Comprueba que la última línea de `copia.sql` diga `Dump completed`. Si no aparece, la copia quedó incompleta.

No uses `--single-transaction`: con TiDB falla con `SAVEPOINT sp does not exist`. En Windows, `mysqldump.exe` viene con
MySQL Workbench; escribe el comando en una sola línea y pon entre comillas las rutas con espacios.

Los productos que ya tenían stock quedan sin costo, porque no se puede deducir del precio de venta. Entra como ADMIN
a **Productos > Ingresar costos** para empezar a valorizar su kardex.

## 8. (Opcional) Conectar una IA con el servidor MCP

1. En Render, **Environment**, agrega `MCP_HABILITADO` = `true` y `MCP_CLIENTE_SECRETO` con un valor aleatorio de 32 caracteres o más (Render lo crea con **Generate**). Guarda y espera el despliegue.
2. Conecta Claude como explica el [README](README.md#servidor-mcp), con la URL `https://kardextock.onrender.com/mcp`.
3. Si la app estaba dormida, la primera consulta puede fallar: abre la página, espera a que cargue y repite la pregunta.

Para cortar el acceso de todas las IA, cambia `MCP_HABILITADO` a `false`.

## Si algo falla

| Mensaje en Logs de Render | Causa probable |
|---|---|
| `Access denied for user` | Usuario o contraseña de TiDB mal copiados (el usuario lleva prefijo y punto). |
| `Unknown database 'inventario_db'` | Falta el `CREATE DATABASE inventario_db;` del paso 2.4. |
| `Communications link failure` | Host mal escrito o falta permitir `0.0.0.0/0` en la red de TiDB. |
| `Schema-validation: missing table` | Las migraciones no corrieron; revisa que `SPRING_PROFILES_ACTIVE=prod` y que la base estaba vacía. |
| `hay que definir MCP_CLIENTE_SECRETO` | Se habilitó el servidor MCP sin secreto o con uno de menos de 32 caracteres. |
| La página tarda ~1 minuto | Normal: la app estaba dormida. |
