package pt.ua.kinetiq.fleet.maintenance;

/** De onde veio o ticket (maintenance_tickets.source). */
public enum TicketSource {
    /** Alerta do módulo de ML (alertType ML_ANOMALY). */
    ML_ANOMALY,
    /** Alerta de uma regra (bateria, zona, ligação). */
    RULE,
    /** O rider reportou uma avaria. */
    RIDER_REPORT,
    /** Aberto à mão por um operador ou técnico. */
    OPERATOR
}
