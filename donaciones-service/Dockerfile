# ==========================
# Etapa 1: Build de Maven
# ==========================
FROM maven:3.9.11-eclipse-temurin-21 AS builder
WORKDIR /app

ARG SERVICE_NAME=donaciones-service

COPY . .

RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -Daether.connector.http.retryHandler.count=8 -Daether.connector.http.retryHandler.interval=3000 package -pl ${SERVICE_NAME} -am -DskipTests


# ==========================
# Etapa 2: Imagen final (solo el JAR)
# ==========================
FROM eclipse-temurin:21.0.13.1_2-jre-noble

# Metadata
LABEL maintainer="DDSI Project"
LABEL description="Donaciones Service - Spring Boot microservice"

WORKDIR /app

ARG SERVICE_NAME=donaciones-service

COPY --from=builder /app/${SERVICE_NAME}/target/${SERVICE_NAME}-*.jar app.jar

# curl para el healthcheck de Docker contra /actuator/health/readiness.
RUN apt-get update \
    && apt-get upgrade -y \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

EXPOSE 8084
EXPOSE 9091

# Ejecutar con JVM optimizado para contenedores
ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-XX:+ExitOnOutOfMemoryError", "-jar", "app.jar"]
