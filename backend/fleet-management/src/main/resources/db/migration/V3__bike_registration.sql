-- Registo individual das bicicletas (KIQ-58): os dados de cada bicicleta, além do estado (V1).
--   serial_number  número de série do quadro (único)
--   imei           IMEI do módulo de telemetria (15 dígitos, único; pode faltar até o módulo ser instalado)
--   model          modelo da bicicleta
--   home_zone_id   hub onde a bicicleta fica por omissão (só zonas HUB; validado no serviço)
--   registered_at  quando foi registada; registered_by  quem a registou (id do Keycloak)

ALTER TABLE bikes
    ADD COLUMN serial_number VARCHAR(32),
    ADD COLUMN imei          CHAR(15),
    ADD COLUMN model         VARCHAR(64),
    ADD COLUMN home_zone_id  INTEGER REFERENCES zones (zone_id),
    ADD COLUMN registered_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    ADD COLUMN registered_by VARCHAR(64),
    ADD CONSTRAINT bikes_serial_number_format CHECK (serial_number ~ '^[A-Z0-9-]{4,32}$'),
    ADD CONSTRAINT bikes_imei_format          CHECK (imei ~ '^[0-9]{15}$'),
    ADD CONSTRAINT bikes_serial_number_unique UNIQUE (serial_number),
    ADD CONSTRAINT bikes_imei_unique          UNIQUE (imei);

-- As 5 bicicletas de exemplo da V1 (as do simulador) ficam com dados de registo, para a demo.
UPDATE bikes b
   SET serial_number = 'KQ-' || substr(b.bike_id, 4),
       model         = 'KinetiQ City e-bike',
       home_zone_id  = z.zone_id,
       registered_by = 'seed'
  FROM zones z
 WHERE z.code = CASE b.bike_id
                    WHEN 'MB-2026-001' THEN 'NORTH_CAMPUS'
                    WHEN 'MB-2026-002' THEN 'LIBRARY_HUB'
                    WHEN 'MB-2026-003' THEN 'STATION_HUB'
                    WHEN 'MB-2026-004' THEN 'SPORTS_HALL'
                    ELSE 'LIBRARY_HUB'
                END;
