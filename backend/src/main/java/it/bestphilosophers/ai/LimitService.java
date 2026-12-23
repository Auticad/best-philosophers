package it.bestphilosophers.ai;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

import it.bestphilosophers.common.ApiException;
import it.bestphilosophers.config.AppProperties;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tetti di consumo, controllati PRIMA di ogni chiamata. Ogni chiamata prenota il suo costo massimo;
 * alla fine la prenotazione diventa il costo reale. Cosi' il tetto non si supera nemmeno con due domande insieme.
 */
@Service
public class LimitService {

    private static final int LOCK = 4207;
    private static final String TODAY = "(date_trunc('day', now() AT TIME ZONE 'Europe/Rome') AT TIME ZONE 'Europe/Rome')";
    private static final String MONDAY = "(date_trunc('week', now() AT TIME ZONE 'Europe/Rome') AT TIME ZONE 'Europe/Rome')";

    public record Consumption(BigDecimal weekEur, BigDecimal weekMaxEur, int todayRequests, int dayMaxRequests) {
    }

    public record Reservation(long id, String model) {
    }

    private final JdbcClient jdbc;
    private final AppProperties props;

    public LimitService(JdbcClient jdbc, AppProperties props) {
        this.jdbc = jdbc;
        this.props = props;
    }

    /** Una domanda dell'utente vale una richiesta, qualunque numero di chiamate comporti. */
    @Transactional
    public UUID open(String kind) {
        lock();
        if (today() >= props.limits().dailyMaxRequests()) {
            throw ApiException.tooMany("Hai raggiunto le " + props.limits().dailyMaxRequests()
                    + " domande di oggi. Schede, fallacie, quiz e risposte salvate restano disponibili.");
        }
        return insert(kind, true);
    }

    /** Indicizzazione e prove di qualita': non contano come domande, la loro spesa si'. */
    @Transactional
    public UUID openService(String kind) {
        return insert(kind, false);
    }

    private UUID insert(String kind, boolean counted) {
        return jdbc.sql("INSERT INTO ai_request (kind, counted) VALUES (?, ?) RETURNING id").params(kind, counted)
                .query(UUID.class).single();
    }

    @Transactional
    public Reservation reserve(UUID request, String kind, String provider, String model, int maxInput, int maxOutput) {
        lock();
        BigDecimal worst = cost(model, maxInput, maxOutput);
        if (week().add(worst).compareTo(props.limits().weeklyMaxEur()) > 0) {
            throw ApiException.tooMany("Il tetto di " + props.limits().weeklyMaxEur().stripTrailingZeros().toPlainString()
                    + " € per questa settimana è raggiunto. Riparte lunedì.");
        }
        long id = jdbc.sql("""
                        INSERT INTO ai_usage (request_id, kind, provider, model, input_tokens, output_tokens, cost_eur)
                        VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id""")
                .params(request, kind, provider, model, maxInput, maxOutput, worst).query(Long.class).single();
        return new Reservation(id, model);
    }

    public void settle(Reservation r, int input, int output) {
        jdbc.sql("UPDATE ai_usage SET input_tokens = ?, output_tokens = ?, cost_eur = ?, settled = true WHERE id = ?")
                .params(input, output, cost(r.model(), input, output), r.id()).update();
    }

    public Consumption consumption() {
        return new Consumption(week().setScale(4, RoundingMode.HALF_UP), props.limits().weeklyMaxEur(), today(),
                props.limits().dailyMaxRequests());
    }

    private BigDecimal cost(String model, int input, int output) {
        var price = props.ai().prices().get(model);
        if (price == null) {
            throw ApiException.conflict("Il modello " + model
                    + " non ha un prezzo in application.yml: senza prezzo il tetto di spesa non si può garantire.");
        }
        return price.input().multiply(BigDecimal.valueOf(input)).add(price.output().multiply(BigDecimal.valueOf(output)))
                .multiply(props.ai().eurPerUsd()).divide(BigDecimal.valueOf(1_000_000), 6, RoundingMode.UP);
    }

    private BigDecimal week() {
        return jdbc.sql("SELECT coalesce(sum(cost_eur), 0) FROM ai_usage WHERE created_at >= " + MONDAY)
                .query(BigDecimal.class).single();
    }

    private int today() {
        return jdbc.sql("SELECT count(*) FROM ai_request WHERE counted AND created_at >= " + TODAY)
                .query(Integer.class).single();
    }

    /** Le due letture e la scrittura avvengono in fila: due domande contemporanee non passano entrambe sull'ultimo posto. */
    private void lock() {
        jdbc.sql("SELECT pg_advisory_xact_lock(?)").param(LOCK).query((rs, n) -> 0).single();
    }
}
