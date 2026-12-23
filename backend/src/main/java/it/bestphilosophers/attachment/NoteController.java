package it.bestphilosophers.attachment;

import java.util.List;
import java.util.UUID;

import it.bestphilosophers.common.ApiException;
import it.bestphilosophers.search.PassageIndexer;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Appunti: testi aggiunti dall'utente, a mano o da un allegato. Entrano nella ricerca ma restano distinti dalle schede. */
@RestController
@RequestMapping("/api/notes")
public class NoteController {

    public record Note(UUID id, String title, String body, String origin, String philosopher, String philosopherName, String updated) {
    }

    /** philosopher = slug, facoltativo. */
    public record Draft(String title, String body, String origin, String philosopher) {
    }

    private static final String SELECT = """
            SELECT n.*, p.slug, p.name, to_char(n.updated_at AT TIME ZONE 'Europe/Rome', 'DD/MM/YYYY') AS updated
            FROM note n LEFT JOIN philosopher p ON p.id = n.philosopher_id
            """;

    private final JdbcClient jdbc;
    private final PassageIndexer indexer;

    public NoteController(JdbcClient jdbc, PassageIndexer indexer) {
        this.jdbc = jdbc;
        this.indexer = indexer;
    }

    @GetMapping
    public List<Note> list() {
        return jdbc.sql(SELECT + "ORDER BY n.updated_at DESC").query((rs, n) -> note(rs)).list();
    }

    @GetMapping("/{id}")
    public Note get(@PathVariable UUID id) {
        return jdbc.sql(SELECT + "WHERE n.id = ?").param(id).query((rs, n) -> note(rs)).optional()
                .orElseThrow(() -> ApiException.notFound("Appunto"));
    }

    @PostMapping
    public Note create(@RequestBody Draft d) {
        String origin = d.origin() == null || d.origin().isBlank() ? "Scritto da te" : limited(d.origin(), 160, "origine");
        UUID id = jdbc.sql("INSERT INTO note (title, body, origin, philosopher_id) VALUES (?, ?, ?, ?) RETURNING id")
                .param(limited(d.title(), 160, "titolo")).param(limited(d.body(), 60_000, "testo")).param(origin).param(idOf(d.philosopher()))
                .query(UUID.class).single();
        indexer.syncLater();
        return get(id);
    }

    @PutMapping("/{id}")
    public Note update(@PathVariable UUID id, @RequestBody Draft d) {
        int n = jdbc.sql("UPDATE note SET title = ?, body = ?, philosopher_id = ?, updated_at = now() WHERE id = ?")
                .param(limited(d.title(), 160, "titolo")).param(limited(d.body(), 60_000, "testo")).param(idOf(d.philosopher())).param(id).update();
        if (n == 0) {
            throw ApiException.notFound("Appunto");
        }
        indexer.syncLater();
        return get(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        jdbc.sql("DELETE FROM note WHERE id = ?").param(id).update();
        indexer.syncLater();
    }

    private Integer idOf(String slug) {
        if (slug == null || slug.isBlank()) {
            return null;
        }
        return jdbc.sql("SELECT id FROM philosopher WHERE slug = ?").param(slug).query(Integer.class).optional()
                .orElseThrow(() -> ApiException.badRequest("Filosofo sconosciuto"));
    }

    private static String limited(String s, int max, String what) {
        String t = s == null ? "" : TextExtractor.clean(s);
        if (t.isEmpty() || t.length() > max) {
            throw ApiException.badRequest(t.isEmpty() ? "Manca il campo: " + what + "." : "Il campo " + what + " supera i " + max + " caratteri.");
        }
        return t;
    }

    private static Note note(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Note(rs.getObject("id", UUID.class), rs.getString("title"), rs.getString("body"), rs.getString("origin"),
                rs.getString("slug"), rs.getString("name"), rs.getString("updated"));
    }
}
