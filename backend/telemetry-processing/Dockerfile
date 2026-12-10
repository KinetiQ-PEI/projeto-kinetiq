# Build: compila e corre os testes com Maven; a imagem final só leva o JRE e o jar.
#
# O pom.xml lê o schema de ../../docs/schemas. Essa pasta está fora deste contexto, por isso o
# docker-compose.yml passa-a como contexto extra "schemas" (additional_contexts). Build à mão:
#   docker build --build-context schemas=docs/schemas backend/telemetry-processing
FROM maven:3.9.9-eclipse-temurin-21 AS build
# Mesma estrutura de pastas do repositório, para o ../../docs/schemas do pom.xml funcionar
WORKDIR /build/backend/telemetry-processing
COPY --from=schemas telemetry-schema.json /build/docs/schemas/
COPY pom.xml ./
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B package

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*
COPY --from=build /build/backend/telemetry-processing/target/telemetry-processing-*.jar app.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
