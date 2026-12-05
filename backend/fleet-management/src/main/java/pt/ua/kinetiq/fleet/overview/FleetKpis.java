package pt.ua.kinetiq.fleet.overview;

/**
 * GET /fleet/kpis: indicadores do Overview (RF09) que não se tiram só das contagens por estado.
 *
 * @param activeTrips                 viagens em curso agora
 * @param activeTripsDeltaVsYesterday diferença para as viagens que estavam em curso há 24 horas
 * @param avgTripMinutes              duração média das viagens terminadas nos últimos 7 dias (null se não houver)
 */
public record FleetKpis(long activeTrips, long activeTripsDeltaVsYesterday, Integer avgTripMinutes) {
}
