package pt.ua.kinetiq.telemetry.validation;

/** Resultado de validar uma mensagem: válida (com o bikeId) ou rejeitada (com o motivo). */
public sealed interface ValidationResult {

    /** A mensagem cumpre o contrato e pode seguir para telemetry.device.processed. */
    record Valid(String bikeId) implements ValidationResult {
    }

    /**
     * A mensagem vai para a DLQ.
     *
     * @param reason o tipo de erro
     * @param detail explicação para quem lê a DLQ, ex.: {@code $.metrics.batteryLevel: must have a maximum value of 100}
     */
    record Rejected(RejectionReason reason, String detail) implements ValidationResult {
    }
}
