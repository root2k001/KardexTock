# Compilación con JDK 21 y el Maven Wrapper del repositorio, ejecución solo con JRE.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src

COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw

COPY src src
RUN ./mvnw -B -DskipTests package

FROM eclipse-temurin:21-jre AS runtime
WORKDIR /app

RUN groupadd --system kardextock \
    && useradd --system --gid kardextock --home /app --shell /usr/sbin/nologin kardextock \
    && mkdir -p /app/logs \
    && chown -R kardextock:kardextock /app

COPY --from=build --chown=kardextock:kardextock /src/target/kardextock.jar /app/app.jar

USER kardextock
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
