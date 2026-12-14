package pt.ua.kinetiq.telemetry.validation;

/** Porque é que uma mensagem foi para a DLQ. Vai no header {@code x-rejection-reason}. */
public enum RejectionReason {

    /** Payload vazio ou que não é JSON bem formado. */
    INVALID_JSON,

    /** JSON bem formado, mas fora de docs/schemas/telemetry-schema.json (campo em falta, valor fora dos limites, ...). */
    SCHEMA_VIOLATION,

    /** O bikeId do payload não é o do tópico MQTT de onde a mensagem veio. */
    BIKE_ID_MISMATCH
}
