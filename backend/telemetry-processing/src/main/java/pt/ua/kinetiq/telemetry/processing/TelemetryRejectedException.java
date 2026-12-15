package pt.ua.kinetiq.telemetry.processing;

import pt.ua.kinetiq.telemetry.validation.RejectionReason;

/**
 * Lançada pelo listener quando uma mensagem não passa a validação. O error handler do Spring Kafka
 * envia-a logo para a DLQ, sem repetir (repetir não a tornava válida).
 */
public class TelemetryRejectedException extends RuntimeException {

    private final RejectionReason reason;
    private final String detail;

    public TelemetryRejectedException(RejectionReason reason, String detail) {
        // Sem stack trace: uma rejeição é um caso normal, não um erro do serviço
        super(reason + ": " + detail, null, false, false);
        this.reason = reason;
        this.detail = detail;
    }

    public RejectionReason reason() {
        return reason;
    }

    public String detail() {
        return detail;
    }
}
