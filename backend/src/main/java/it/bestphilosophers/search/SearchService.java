package it.bestphilosophers.search;

import java.util.List;
import java.util.UUID;

import it.bestphilosophers.ai.AiGateway;
import it.bestphilosophers.content.Sources;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * Ricerca ibrida: significato (embedding, distanza coseno) e parole (testo completo in italiano), fuse per posizione
 * con Reciprocal Rank Fusion. Senza chiave OpenAI resta la sola ricerca per parole.
 */
@Service
public class SearchService {

    /** similarity e' nulla quando il brano e' stato trovato solo con le parole. */
    public record Hit(long id, String key, String kind, String node, String heading, String body, List<String> sources,
                      String link, Double similarity) {
    }

    /** Ogni parola pesa quanto e' rara nella base: "regola" conta poco, "panottico" molto. PostgreSQL da solo non lo fa. */
    private static final String WORDS = """
            lex AS (SELECT quote_literal(x)::tsquery AS q FROM unnest(tsvector_to_array(to_tsvector('italian', :text))) x),
            weighted AS (SELECT q, ln((SELECT count(*) FROM passage)::float8 / df) AS idf
                         FROM (SELECT q, (SELECT count(*) FROM passage p WHERE p.tsv @@ lex.q) AS df FROM lex) d WHERE df > 0),
            w AS (SELECT p.id, row_number() OVER (ORDER BY sum(g.idf * (1 + ts_rank(p.tsv, g.q))) DESC, p.id) AS pos
                  FROM passage p JOIN weighted g ON p.tsv @@ g.q GROUP BY p.id ORDER BY 2 LIMIT 30)
            """;

    private final JdbcClient jdbc;
    private final AiGateway ai;

    public SearchService(JdbcClient jdbc, AiGateway ai) {
        this.jdbc = jdbc;
        this.ai = ai;
    }

    public boolean semantic() {
        return ai.canEmbed() && jdbc.sql("SELECT EXISTS (SELECT 1 FROM passage WHERE embedding IS NOT NULL)").query(Boolean.class).single();
    }

    public List<Hit> search(UUID request, String text, int k) {
        return semantic() ? search(text, ai.embed(request, List.of(text)).getFirst(), k) : search(text, (float[]) null, k);
    }

    List<Hit> search(String text, float[] vector, int k) {
        String sql = vector == null ? "WITH " + WORDS + """
                SELECT p.*, NULL::float8 AS similarity FROM w JOIN passage p ON p.id = w.id ORDER BY w.pos LIMIT :k"""
                : "WITH " + WORDS + """
                , v AS (SELECT id, 1 - (embedding <=> :vector::vector) AS similarity,
                               row_number() OVER (ORDER BY embedding <=> :vector::vector) AS pos
                        FROM passage WHERE embedding IS NOT NULL ORDER BY embedding <=> :vector::vector LIMIT 30)
                SELECT p.*, v.similarity FROM passage p LEFT JOIN w ON w.id = p.id LEFT JOIN v ON v.id = p.id
                WHERE w.id IS NOT NULL OR v.id IS NOT NULL
                ORDER BY coalesce(1.0 / (60 + v.pos), 0) + coalesce(0.5 / (60 + w.pos), 0) DESC, p.id LIMIT :k""";
        var q = jdbc.sql(sql).param("text", text).param("k", k);
        if (vector != null) {
            q = q.param("vector", Vectors.literal(vector));
        }
        return q.query((rs, n) -> new Hit(rs.getLong("id"), rs.getString("key"), rs.getString("kind"), rs.getString("node"),
                rs.getString("heading"), rs.getString("body"), Sources.strings(rs.getArray("source_keys")), rs.getString("link"),
                (Double) rs.getObject("similarity"))).list();
    }
}
