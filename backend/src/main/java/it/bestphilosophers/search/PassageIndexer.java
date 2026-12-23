package it.bestphilosophers.search;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;

import it.bestphilosophers.ai.AiGateway;
import it.bestphilosophers.ai.LimitService;
import it.bestphilosophers.common.ApiException;
import it.bestphilosophers.config.AppProperties;
import it.bestphilosophers.content.Sources;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * Tiene i brani della ricerca allineati a schede, fallacie e appunti. Calcola l'embedding solo dei brani nuovi o cambiati.
 * Le schede sono gia' divise in parti brevi (una sezione, un'opera): ogni parte e' un brano, senza tagli a meta' frase.
 */
@Service
public class PassageIndexer {

    private static final Logger log = LoggerFactory.getLogger(PassageIndexer.class);
    private static final int BATCH = 64;
    private static final int NOTE_CHARS = 1400;

    record Passage(String key, String kind, String node, String heading, String body, List<String> sources, String link) {
        String hash() {
            return sha256(heading + "\n" + body + "\n" + sources + "\n" + link);
        }
    }

    private final JdbcClient jdbc;
    private final AiGateway ai;
    private final LimitService limits;
    private final AppProperties props;
    private final ReentrantLock lock = new ReentrantLock();

    public PassageIndexer(JdbcClient jdbc, AiGateway ai, LimitService limits, AppProperties props) {
        this.jdbc = jdbc;
        this.ai = ai;
        this.limits = limits;
        this.props = props;
    }

    /** A contenuti importati, dopo l'avvio. */
    @EventListener(ApplicationReadyEvent.class)
    void started() {
        syncLater();
    }

    /** In un altro thread: chi salva una modifica non aspetta OpenAI. */
    public void syncLater() {
        Thread.ofVirtual().name("indice").start(() -> {
            try {
                sync();
            } catch (RuntimeException e) {
                log.warn("Indice non aggiornato: {}", e.getMessage());
            }
        });
    }

    public void sync() {
        lock.lock();
        try {
            Map<String, Passage> wanted = new LinkedHashMap<>();
            collect().forEach(p -> wanted.put(p.key(), p));
            jdbc.sql("DELETE FROM passage WHERE NOT key = ANY (?)").param(wanted.keySet().toArray(String[]::new)).update();
            for (Passage p : wanted.values()) {
                jdbc.sql("""
                                INSERT INTO passage (key, kind, node, heading, body, source_keys, link, hash)
                                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                                ON CONFLICT (key) DO UPDATE SET kind = excluded.kind, node = excluded.node, heading = excluded.heading,
                                    body = excluded.body, source_keys = excluded.source_keys, link = excluded.link,
                                    hash = excluded.hash, embedding = NULL, model = NULL
                                WHERE passage.hash <> excluded.hash""")
                        .param(p.key()).param(p.kind()).param(p.node()).param(p.heading()).param(p.body())
                        .param(p.sources().toArray(String[]::new)).param(p.link()).param(p.hash()).update();
            }
            embedMissing();
        } finally {
            lock.unlock();
        }
    }

    private void embedMissing() {
        if (!ai.canEmbed()) {
            return;
        }
        String model = props.ai().embeddingModel();
        UUID request = null;
        int done = 0;
        while (true) {
            record Row(long id, String text) {
            }
            List<Row> rows = jdbc.sql("SELECT id, heading, body FROM passage WHERE embedding IS NULL OR model <> ? ORDER BY id LIMIT " + BATCH)
                    .param(model).query((rs, n) -> new Row(rs.getLong("id"), rs.getString("heading") + "\n" + rs.getString("body"))).list();
            if (rows.isEmpty()) {
                break;
            }
            request = request == null ? limits.openService("INDICE") : request;
            List<float[]> vectors;
            try {
                vectors = ai.embed(request, rows.stream().map(Row::text).toList());
            } catch (ApiException e) {
                log.warn("Embedding rimandati: {}", e.getMessage());
                return;
            }
            for (int i = 0; i < rows.size(); i++) {
                jdbc.sql("UPDATE passage SET embedding = ?::vector, model = ? WHERE id = ?")
                        .params(Vectors.literal(vectors.get(i)), model, rows.get(i).id()).update();
            }
            done += rows.size();
        }
        if (done > 0) {
            log.info("Embedding calcolati per {} brani", done);
        }
    }

    private List<Passage> collect() {
        List<Passage> out = new ArrayList<>();
        out.addAll(jdbc.sql("""
                        SELECT p.slug, p.name, s.kind, s.position, s.title, s.body, s.source_keys
                        FROM section s JOIN philosopher p ON p.id = s.philosopher_id ORDER BY p.id, s.position""")
                .query((rs, n) -> new Passage(rs.getString("slug") + "/sezione/" + rs.getInt("position"), "SCHEDA",
                        "filosofo:" + rs.getString("slug"),
                        rs.getString("name") + ", " + rs.getString("kind").toLowerCase() + ": " + rs.getString("title"),
                        rs.getString("body"), Sources.strings(rs.getArray("source_keys")),
                        "/filosofi/" + rs.getString("slug") + "?vista=" + rs.getString("kind").toLowerCase())).list());
        out.addAll(jdbc.sql("""
                        SELECT p.slug, p.name, p.thesis, (SELECT s.source_keys FROM section s WHERE s.philosopher_id = p.id AND s.kind = 'PENSIERO' ORDER BY s.position LIMIT 1) AS keys
                        FROM philosopher p WHERE p.content_hash IS NOT NULL ORDER BY p.id""")
                .query((rs, n) -> new Passage(rs.getString("slug") + "/idea", "SCHEDA", "filosofo:" + rs.getString("slug"),
                        rs.getString("name") + ", idea centrale", rs.getString("thesis"), Sources.strings(rs.getArray("keys")),
                        "/filosofi/" + rs.getString("slug"))).list());
        out.addAll(jdbc.sql("""
                        SELECT p.slug, p.name, w.* FROM work w JOIN philosopher p ON p.id = w.philosopher_id ORDER BY p.id, w.position""")
                .query((rs, n) -> new Passage(rs.getString("slug") + "/opera/" + rs.getInt("position"), "OPERA",
                        "filosofo:" + rs.getString("slug"), rs.getString("name") + ", opera: " + rs.getString("title"),
                        rs.getString("summary"), Sources.strings(rs.getArray("source_keys")),
                        "/filosofi/" + rs.getString("slug") + "?vista=opere")).list());
        out.addAll(jdbc.sql("""
                        SELECT p.slug, p.name, e.* FROM excerpt e JOIN philosopher p ON p.id = e.philosopher_id ORDER BY p.id, e.position""")
                .query((rs, n) -> new Passage(rs.getString("slug") + "/estratto/" + rs.getInt("position"), "ESTRATTO",
                        "filosofo:" + rs.getString("slug"), rs.getString("name") + ", estratto: " + rs.getString("locus"),
                        "«" + rs.getString("translation") + "»", List.of(rs.getString("source_key")),
                        "/filosofi/" + rs.getString("slug") + "?vista=estratti")).list());
        out.addAll(jdbc.sql("""
                        SELECT a.slug, a.name, b.name AS other, b.slug AS other_slug, r.kind, r.description, r.source_keys
                        FROM relation r JOIN philosopher a ON a.id = r.from_id JOIN philosopher b ON b.id = r.to_id ORDER BY r.id""")
                .query((rs, n) -> new Passage(rs.getString("slug") + "/legame/" + rs.getString("other_slug") + "/" + rs.getString("kind"),
                        "LEGAME", "filosofo:" + rs.getString("slug"),
                        rs.getString("name") + " e " + rs.getString("other"), rs.getString("description"),
                        Sources.strings(rs.getArray("source_keys")), "/filosofi/" + rs.getString("slug") + "?vista=legami")).list());
        out.addAll(jdbc.sql("SELECT * FROM fallacy ORDER BY position")
                .query((rs, n) -> new Passage("fallacia/" + rs.getString("slug"), "FALLACIA", "fallacia:" + rs.getString("slug"),
                        "Fallacia: " + rs.getString("name") + (rs.getString("aka") == null ? "" : " (" + rs.getString("aka") + ")"),
                        rs.getString("definition") + "\nEsempio: " + rs.getString("example") + "\nPerché inganna: " + rs.getString("why")
                                + "\nQuando è legittimo: " + rs.getString("legitimate"),
                        Sources.strings(rs.getArray("source_keys")), "/fallacie/" + rs.getString("slug"))).list());
        record Note(String id, String title, String body, String origin) {
        }
        for (Note note : jdbc.sql("SELECT id::text, title, body, origin FROM note ORDER BY created_at")
                .query((rs, n) -> new Note(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4))).list()) {
            int i = 0;
            for (String part : split(note.body(), NOTE_CHARS)) {
                out.add(new Passage("appunto/" + note.id() + "/" + ++i, "APPUNTO", "appunto:" + note.id(),
                        "Appunto: " + note.title() + " (" + note.origin() + ")", part, List.of("modifica-personale"), "/appunti/" + note.id()));
            }
        }
        return out;
    }

    /** Divide ai paragrafi; un paragrafo troppo lungo si divide alla fine di una frase. */
    static List<String> split(String text, int max) {
        List<String> out = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String paragraph : text.split("\\n\\s*\\n")) {
            for (String piece : paragraph.length() <= max ? new String[]{paragraph} : paragraph.split("(?<=[.!?])\\s+")) {
                if (piece.length() > max && !current.isEmpty()) {
                    out.add(current.toString().strip());
                    current.setLength(0);
                }
                while (piece.length() > max) {
                    out.add(piece.substring(0, max));
                    piece = piece.substring(max);
                }
                if (current.length() + piece.length() + 2 > max && !current.isEmpty()) {
                    out.add(current.toString().strip());
                    current.setLength(0);
                }
                current.append(piece).append(paragraph.length() <= max ? "\n\n" : " ");
            }
        }
        if (!current.toString().isBlank()) {
            out.add(current.toString().strip());
        }
        return out;
    }

    static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
