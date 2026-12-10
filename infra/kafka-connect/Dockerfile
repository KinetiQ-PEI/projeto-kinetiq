# SMTs do KinetiQ (transforms/): compiladas aqui, para não haver jars no repositório
FROM maven:3.9.9-eclipse-temurin-21 AS transforms
WORKDIR /build
COPY transforms/pom.xml .
RUN mvn -q -B dependency:go-offline
COPY transforms/src ./src
RUN mvn -q -B package

FROM confluentinc/cp-kafka-connect:8.0.2

ARG JDBC_VERSION=10.8.4
# InfluxDB Sink: licença de avaliação da Confluent. A 1.2.12 não verifica licença; antes de subir a versão,
# ver docs/telemetry-storage.md, secção "Licença do InfluxDB Sink".
ARG INFLUXDB_VERSION=1.2.12
ARG MQTT_VERSION=12.1.2

# JDBC Sink (-> PostgreSQL/PostGIS) e InfluxDB Sink
RUN confluent-hub install --no-prompt confluentinc/kafka-connect-jdbc:${JDBC_VERSION} \
 && confluent-hub install --no-prompt confluentinc/kafka-connect-influxdb:${INFLUXDB_VERSION}

# MQTT Source (Lenses stream-reactor, Apache 2.0)
RUN curl -fsSL -o /tmp/mqtt.zip \
      https://github.com/lensesio/stream-reactor/releases/download/${MQTT_VERSION}/kafka-connect-mqtt-${MQTT_VERSION}.zip \
 && python3 -m zipfile -e /tmp/mqtt.zip /usr/share/confluent-hub-components/ \
 && rm /tmp/mqtt.zip

# FieldToTag: põe o bikeId no mapa "tags" para o InfluxDB Sink (connectors/influxdb-sink-telemetry.json)
COPY --from=transforms /build/target/kafka-connect-transforms-*.jar /usr/share/confluent-hub-components/kinetiq-transforms/
