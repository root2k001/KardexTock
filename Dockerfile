# =====================================================================
# KardexTock - imagen Docker en dos etapas
#   1) "build": compila el .jar con Maven y Java 21
#   2) "runtime": solo el JRE y el .jar (imagen más liviana)
# Se usa en Render (plan gratuito, 512 MB de RAM).
# =====================================================================

# ---------- Etapa 1: compilación ----------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app

# Primero solo el pom.xml para que Docker guarde en caché las dependencias
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

# Luego el código; las pruebas se ejecutan en tu PC (mvnw test), aquí se omiten
COPY src ./src
RUN mvn -B -q package -DskipTests

# ---------- Etapa 2: ejecución ----------
FROM eclipse-temurin:21-jre
WORKDIR /app

# Usuario sin privilegios de administrador
RUN useradd --system --create-home kardex
COPY --from=build /app/target/*.jar app.jar
RUN mkdir -p /app/logs && chown -R kardex /app
USER kardex

# Perfil de producción: Flyway crea las tablas y Hibernate solo valida
ENV SPRING_PROFILES_ACTIVE=prod
# Render define PORT; 8080 queda para pruebas locales con docker run
ENV PORT=8080
# Memoria ajustada a 512 MB y arranque más rápido en una CPU pequeña
ENV JAVA_OPTS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -Xss512k -XX:TieredStopAtLevel=1 -Duser.timezone=America/Lima"

EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
