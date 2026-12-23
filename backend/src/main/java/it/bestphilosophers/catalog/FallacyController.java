package it.bestphilosophers.catalog;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

import it.bestphilosophers.common.ApiException;
import it.bestphilosophers.content.Card;
import it.bestphilosophers.content.Fallacy;
import it.bestphilosophers.content.Sources;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class FallacyController {

    public record Detail(Fallacy fallacy, List<Card.Source> cited, boolean edited, List<Item> related) {
    }

    public record Item(String slug, String name, String aka, String family, String definition) {
    }

    private final JdbcClient jdbc;
    private final Sources sources;

    public FallacyController(JdbcClient jdbc, Sources sources) {
        this.jdbc = jdbc;
        this.sources = sources;
    }

    @GetMapping("/api/fallacies")
    public List<Item> list() {
        return jdbc.sql("SELECT * FROM fallacy ORDER BY position").query((rs, n) -> item(rs)).list();
    }

    @GetMapping("/api/fallacies/{slug}")
    public Detail detail(@PathVariable String slug) {
        Fallacy f = jdbc.sql("SELECT * FROM fallacy WHERE slug = ?").param(slug)
                .query((rs, n) -> new Fallacy(rs.getString("slug"), rs.getString("name"), rs.getString("aka"),
                        rs.getString("family"), rs.getString("definition"), rs.getString("example"), rs.getString("why"),
                        rs.getString("reply"), rs.getString("legitimate"), Sources.strings(rs.getArray("source_keys"))))
                .optional().orElseThrow(() -> ApiException.notFound("Contenuto"));
        boolean edited = jdbc.sql("SELECT count(*) FROM content_edit WHERE kind = 'FALLACIA' AND slug = ?").param(slug)
                .query(Integer.class).single() > 0;
        var related = jdbc.sql("SELECT * FROM fallacy WHERE family = ? AND slug <> ? ORDER BY position").params(f.family(), slug)
                .query((rs, n) -> item(rs)).list();
        return new Detail(f, sources.of(f.sources()), edited, related);
    }

    private static Item item(ResultSet rs) throws SQLException {
        return new Item(rs.getString("slug"), rs.getString("name"), rs.getString("aka"), rs.getString("family"),
                rs.getString("definition"));
    }
}
