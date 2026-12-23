package it.bestphilosophers.philosopher;

import java.sql.SQLException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import it.bestphilosophers.common.ApiException;
import it.bestphilosophers.content.Card;
import it.bestphilosophers.content.Sources;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PhilosopherController {

    /** rightsProtected = opere ancora protette: per questi autori solo sintesi originali, nessun estratto. */
    public record Philosopher(String slug, String name, String era, boolean rightsProtected, boolean ready,
                              String thesis, String born, String died) {
    }

    /** cited = fonti usate nella scheda, nell'ordine in cui compaiono. */
    public record Detail(Philosopher philosopher, Card card, List<Card.Source> cited, boolean edited) {
    }

    private static final String SELECT = """
            SELECT p.id, p.slug, p.name, e.name AS era, p.rights_protected, p.content_hash IS NOT NULL AS ready,
                   p.thesis, p.born, p.died, p.places, p.language
            FROM philosopher p JOIN era e ON e.id = p.era_id
            """;

    private final JdbcClient jdbc;
    private final Sources sources;

    public PhilosopherController(JdbcClient jdbc, Sources sources) {
        this.jdbc = jdbc;
        this.sources = sources;
    }

    @GetMapping("/api/philosophers")
    public List<Philosopher> list() {
        return jdbc.sql(SELECT + "ORDER BY e.position, p.position").query((rs, n) -> philosopher(rs)).list();
    }

    @GetMapping("/api/philosophers/{slug}")
    public Detail detail(@PathVariable String slug) {
        record Row(int id, Philosopher p, String places, String language) {
        }
        Row r = jdbc.sql(SELECT + "WHERE p.slug = ?").param(slug)
                .query((rs, n) -> new Row(rs.getInt("id"), philosopher(rs), rs.getString("places"), rs.getString("language")))
                .optional().orElseThrow(() -> ApiException.notFound("Filosofo"));
        if (!r.p().ready()) {
            return new Detail(r.p(), null, List.of(), false);
        }
        var sections = jdbc.sql("SELECT * FROM section WHERE philosopher_id = ? ORDER BY position").param(r.id())
                .query((rs, n) -> new Card.Section(rs.getString("kind"), rs.getString("title"), rs.getString("body"),
                        Sources.strings(rs.getArray("source_keys")))).list();
        var works = jdbc.sql("SELECT * FROM work WHERE philosopher_id = ? ORDER BY position").param(r.id())
                .query((rs, n) -> new Card.Work(rs.getString("title"), rs.getString("original_title"),
                        rs.getString("dating"), rs.getString("summary"), Sources.strings(rs.getArray("source_keys")))).list();
        var excerpts = jdbc.sql("SELECT * FROM excerpt WHERE philosopher_id = ? ORDER BY position").param(r.id())
                .query((rs, n) -> new Card.Excerpt(rs.getString("locus"), rs.getString("lang"), rs.getString("original"),
                        rs.getString("translation"), rs.getString("translator"), rs.getString("source_key"))).list();
        var relations = jdbc.sql("""
                        SELECT x.*, t.slug, t.name FROM relation x JOIN philosopher t ON t.id = x.to_id
                        WHERE x.from_id = ? ORDER BY x.id""").param(r.id())
                .query((rs, n) -> new Card.Relation(rs.getString("slug"), rs.getString("name"), rs.getString("kind"),
                        rs.getString("description"), Sources.strings(rs.getArray("source_keys")))).list();
        var exercises = jdbc.sql("SELECT * FROM exercise WHERE philosopher_id = ? ORDER BY position").param(r.id())
                .query((rs, n) -> new Card.Exercise(rs.getString("title"), rs.getString("situation"),
                        rs.getString("question"), rs.getString("answer"))).list();
        Card card = new Card(slug, r.p().thesis(), r.p().born(), r.p().died(), r.places(), r.language(), sections, works,
                excerpts, relations, exercises);
        boolean edited = jdbc.sql("SELECT count(*) FROM content_edit WHERE kind = 'FILOSOFO' AND slug = ?").param(slug)
                .query(Integer.class).single() > 0;
        return new Detail(r.p(), card, sourcesOf(card), edited);
    }

    private List<Card.Source> sourcesOf(Card c) {
        Set<String> keys = new LinkedHashSet<>();
        c.sections().forEach(s -> keys.addAll(s.sources()));
        c.works().forEach(w -> keys.addAll(w.sources()));
        c.excerpts().forEach(e -> keys.add(e.source()));
        c.relations().forEach(x -> keys.addAll(x.sources()));
        return sources.of(keys);
    }

    private static Philosopher philosopher(java.sql.ResultSet rs) throws SQLException {
        return new Philosopher(rs.getString("slug"), rs.getString("name"), rs.getString("era"),
                rs.getBoolean("rights_protected"), rs.getBoolean("ready"), rs.getString("thesis"), rs.getString("born"),
                rs.getString("died"));
    }
}
