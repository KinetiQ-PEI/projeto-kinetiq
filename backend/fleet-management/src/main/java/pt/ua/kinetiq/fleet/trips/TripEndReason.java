package pt.ua.kinetiq.fleet.trips;

/** Porque terminou uma viagem (coluna trips.end_reason). */
public enum TripEndReason {
    /** O rider terminou a viagem (END_TRIP). */
    RIDER,
    /** A viagem terminou com um ticket de manutenção por resolver (avaria reportada ou alerta a meio da viagem). */
    MAINTENANCE
}
