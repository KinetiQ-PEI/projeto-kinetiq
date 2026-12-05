package pt.ua.kinetiq.fleet.trips;

/** Porque terminou uma viagem (coluna trips.end_reason). */
public enum TripEndReason {
    /** O rider terminou a viagem (END_TRIP). */
    RIDER,
    /** A bicicleta foi para manutenção a meio da viagem (SEND_TO_MAINTENANCE a partir de IN_USE). */
    MAINTENANCE
}
