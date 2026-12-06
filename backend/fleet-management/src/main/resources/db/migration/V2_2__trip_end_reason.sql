-- Registo de viagens (KIQ-72): o que falta na tabela trips para abrir e fechar viagens a partir da
-- máquina de estados.
--   odometer_start_km  odómetro no início, para calcular distance_km no fim
--   end_reason         RIDER (END_TRIP) ou MAINTENANCE (a bicicleta foi para manutenção a meio)
ALTER TABLE trips
    ADD COLUMN odometer_start_km DOUBLE PRECISION,
    ADD COLUMN end_reason        VARCHAR(12),
    ADD CONSTRAINT trips_end_reason_valid CHECK (end_reason IS NULL OR end_reason IN ('RIDER', 'MAINTENANCE')),
    ADD CONSTRAINT trips_end_reason_when_closed CHECK ((ended_at IS NULL) = (end_reason IS NULL));
