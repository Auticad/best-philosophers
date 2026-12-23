package it.bestphilosophers.system;

import java.math.BigDecimal;
import java.util.List;

import it.bestphilosophers.ai.LimitService;
import it.bestphilosophers.config.AppProperties;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Stato dell'installazione, mostrato nella pagina iniziale. Non restituisce mai il valore delle chiavi. */
@RestController
public class StatusController {

    public record Status(String postgres, String pgvector, String chatProvider, String chatModel, boolean chatKey,
                         String embeddingModel, boolean embeddingKey, BigDecimal weeklyMaxEur, int dailyMaxRequests,
                         LimitService.Consumption consumption, int passages, int embedded, boolean externalSearch,
                         List<String> allowedSites) {
    }

    private final JdbcClient jdbc;
    private final AppProperties props;
    private final LimitService limits;

    public StatusController(JdbcClient jdbc, AppProperties props, LimitService limits) {
        this.jdbc = jdbc;
        this.props = props;
        this.limits = limits;
    }

    @GetMapping("/api/status")
    public Status status() {
        String postgres = jdbc.sql("SELECT current_setting('server_version')").query(String.class).single();
        String pgvector = jdbc.sql("SELECT extversion FROM pg_extension WHERE extname = 'vector'")
                .query(String.class).single();
        var ai = props.ai();
        int passages = jdbc.sql("SELECT count(*) FROM passage").query(Integer.class).single();
        int embedded = jdbc.sql("SELECT count(embedding) FROM passage").query(Integer.class).single();
        return new Status(postgres, pgvector, ai.chatProvider(), ai.chatModel(), ai.hasChatKey(), ai.embeddingModel(), ai.hasOpenaiKey(),
                props.limits().weeklyMaxEur(), props.limits().dailyMaxRequests(), limits.consumption(), passages, embedded,
                props.external().enabled(), props.external().allowedHosts());
    }
}
