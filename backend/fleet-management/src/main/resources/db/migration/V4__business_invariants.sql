-- Invariantes de negócio garantidos pela base de dados (KIQ-51).
-- O serviço já cumpre estas regras; aqui ficam também na BD, para um bug, um script ou um UPDATE à mão
-- não deixarem os dados inconsistentes. As verificações entre tabelas são DEFERRABLE INITIALLY DEFERRED:
-- correm no COMMIT, quando a transação já gravou o estado, o histórico e a viagem.
--
--   1. Uma bicicleta RETIRED não muda mais de estado.
--   2. Uma bicicleta está IN_USE se e só se tem exatamente uma viagem aberta.
--   3. O histórico bate certo com o estado: cada transição parte do estado em que a anterior deixou a
--      bicicleta, e a última transição termina no estado atual.
--   4. Um alerta tem no máximo um ticket por resolver.
-- A vista v_invariant_violations lista o que estiver inconsistente (deve estar sempre vazia).

-- ---------------------------------------------------------------------------
-- 1. RETIRED é final
-- ---------------------------------------------------------------------------
CREATE FUNCTION bikes_retired_is_final() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.state = 'RETIRED' AND NEW.state <> 'RETIRED' THEN
        RAISE EXCEPTION 'bike % is retired: its state can no longer change', OLD.bike_id
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_bikes_retired_is_final
    BEFORE UPDATE OF state ON bikes
    FOR EACH ROW EXECUTE FUNCTION bikes_retired_is_final();

-- ---------------------------------------------------------------------------
-- 2. IN_USE <=> uma viagem aberta
--    Verificado no COMMIT sempre que muda o estado da bicicleta ou uma viagem abre/fecha/é apagada.
--    Consequência: forget_rider() falha se o rider estiver a meio de uma viagem (termina-se primeiro).
-- ---------------------------------------------------------------------------
CREATE FUNCTION check_bike_trip_consistency() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    b          VARCHAR(16) := CASE WHEN TG_OP = 'DELETE' THEN OLD.bike_id ELSE NEW.bike_id END;
    bike_state VARCHAR(20);
    open_trips INTEGER;
BEGIN
    SELECT state INTO bike_state FROM bikes WHERE bike_id = b;
    IF bike_state IS NULL THEN
        RETURN NULL;
    END IF;
    SELECT count(*) INTO open_trips FROM trips WHERE bike_id = b AND ended_at IS NULL;
    IF (bike_state = 'IN_USE') <> (open_trips = 1) THEN
        RAISE EXCEPTION 'bike % is % but has % open trip(s)', b, bike_state, open_trips
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END;
$$;

CREATE CONSTRAINT TRIGGER trg_bikes_trip_consistency
    AFTER INSERT OR UPDATE OF state ON bikes
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION check_bike_trip_consistency();

CREATE CONSTRAINT TRIGGER trg_trips_bike_consistency
    AFTER INSERT OR UPDATE OF ended_at OR DELETE ON trips
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION check_bike_trip_consistency();

-- ---------------------------------------------------------------------------
-- 3. Histórico coerente com o estado
-- ---------------------------------------------------------------------------
CREATE FUNCTION check_transition_consistency() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    previous   VARCHAR(20);
    bike_state VARCHAR(20);
BEGIN
    SELECT to_state INTO previous
      FROM bike_state_transitions
     WHERE bike_id = NEW.bike_id AND occurred_at < NEW.occurred_at
     ORDER BY occurred_at DESC
     LIMIT 1;
    IF previous IS NOT NULL AND previous <> NEW.from_state THEN
        RAISE EXCEPTION 'transition of bike % starts in % but the previous one ended in %',
            NEW.bike_id, NEW.from_state, previous
            USING ERRCODE = 'check_violation';
    END IF;

    IF NOT EXISTS (SELECT 1 FROM bike_state_transitions
                    WHERE bike_id = NEW.bike_id AND occurred_at > NEW.occurred_at) THEN
        SELECT state INTO bike_state FROM bikes WHERE bike_id = NEW.bike_id;
        IF bike_state <> NEW.to_state THEN
            RAISE EXCEPTION 'bike % is % but its last transition ended in %', NEW.bike_id, bike_state, NEW.to_state
                USING ERRCODE = 'check_violation';
        END IF;
    END IF;
    RETURN NULL;
END;
$$;

CREATE CONSTRAINT TRIGGER trg_transitions_consistency
    AFTER INSERT ON bike_state_transitions
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION check_transition_consistency();

-- ---------------------------------------------------------------------------
-- 4. No máximo um ticket por resolver por alerta (o serviço já recusa; isto fecha a corrida
--    de dois pedidos ao mesmo tempo).
-- ---------------------------------------------------------------------------
CREATE UNIQUE INDEX uq_tickets_one_unresolved_per_alert
    ON maintenance_tickets (alert_id)
    WHERE alert_id IS NOT NULL AND status <> 'RESOLVED';

-- ---------------------------------------------------------------------------
-- Vista de verificação: uma linha por inconsistência encontrada. Deve estar sempre vazia.
-- Inclui o que a BD não bloqueia: uma bicicleta RETIRED com tickets por resolver.
-- ---------------------------------------------------------------------------
CREATE VIEW v_invariant_violations AS
SELECT b.bike_id, 'IN_USE_WITHOUT_ONE_OPEN_TRIP' AS violation,
       format('state %s, %s open trip(s)', b.state, count(t.trip_id)) AS details
  FROM bikes b
  LEFT JOIN trips t ON t.bike_id = b.bike_id AND t.ended_at IS NULL
 GROUP BY b.bike_id, b.state
HAVING (b.state = 'IN_USE') <> (count(t.trip_id) = 1)
UNION ALL
SELECT b.bike_id, 'STATE_DIFFERS_FROM_HISTORY',
       format('state %s, last transition ended in %s', b.state, last.to_state)
  FROM bikes b
  JOIN LATERAL (SELECT to_state FROM bike_state_transitions h
                 WHERE h.bike_id = b.bike_id ORDER BY occurred_at DESC LIMIT 1) last ON true
 WHERE last.to_state <> b.state
UNION ALL
SELECT h.bike_id, 'HISTORY_GAP',
       format('%s at %s starts in %s, previous ended in %s', h.event, h.occurred_at, h.from_state, h.prev_to)
  FROM (SELECT bike_id, event, occurred_at, from_state,
               lag(to_state) OVER (PARTITION BY bike_id ORDER BY occurred_at) AS prev_to
          FROM bike_state_transitions) h
 WHERE h.prev_to IS NOT NULL AND h.prev_to <> h.from_state
UNION ALL
SELECT b.bike_id, 'RETIRED_WITH_UNRESOLVED_TICKETS',
       format('%s unresolved ticket(s)', count(*))
  FROM bikes b
  JOIN maintenance_tickets m ON m.bike_id = b.bike_id AND m.status <> 'RESOLVED'
 WHERE b.state = 'RETIRED'
 GROUP BY b.bike_id;
