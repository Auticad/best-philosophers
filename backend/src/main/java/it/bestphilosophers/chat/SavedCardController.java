package it.bestphilosophers.chat;

import java.util.List;
import java.util.UUID;

import it.bestphilosophers.common.ApiException;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Risposte salvate come schede. Rileggerle, modificarle e stamparle non costa nulla. */
@RestController
@RequestMapping("/api/cards")
public class SavedCardController {

    public record Saved(UUID id, String title, String question, String body, JsonNode sources, boolean edited, String created) {
    }

    public record FromMessage(long message) {
    }

    public record Change(String title, String body) {
    }

    private final JdbcClient jdbc;
    private final JsonMapper json = JsonMapper.builder().build();

    public SavedCardController(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    public List<Saved> list() {
        return jdbc.sql("SELECT *, to_char(created_at AT TIME ZONE 'Europe/Rome', 'DD/MM/YYYY') AS created FROM saved_card ORDER BY created_at DESC")
                .query((rs, n) -> saved(rs)).list();
    }

    @GetMapping("/{id}")
    public Saved get(@PathVariable UUID id) {
        return jdbc.sql("SELECT *, to_char(created_at AT TIME ZONE 'Europe/Rome', 'DD/MM/YYYY') AS created FROM saved_card WHERE id = ?").param(id)
                .query((rs, n) -> saved(rs)).optional().orElseThrow(() -> ApiException.notFound("Contenuto"));
    }

    @PostMapping
    public Saved save(@RequestBody FromMessage m) {
        UUID id = jdbc.sql("""
                        INSERT INTO saved_card (title, question, body, sources)
                        SELECT coalesce(a.title, 'Risposta'), coalesce((SELECT q.body FROM message q WHERE q.conversation_id = a.conversation_id
                               AND q.role = 'UTENTE' AND q.id < a.id ORDER BY q.id DESC LIMIT 1), ''), a.body, a.sources
                        FROM message a WHERE a.id = ? AND a.role = 'APP' RETURNING id""").param(m.message())
                .query(UUID.class).optional().orElseThrow(() -> ApiException.notFound("Contenuto"));
        return get(id);
    }

    @PutMapping("/{id}")
    public Saved change(@PathVariable UUID id, @RequestBody Change c) {
        if (c.title() == null || c.title().isBlank() || c.body() == null || c.body().isBlank() || c.body().length() > 20_000) {
            throw ApiException.badRequest("Servono un titolo e un testo, fino a 20.000 caratteri.");
        }
        jdbc.sql("UPDATE saved_card SET title = ?, body = ?, edited = true WHERE id = ?").params(c.title().strip(), c.body().strip(), id).update();
        return get(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        jdbc.sql("DELETE FROM saved_card WHERE id = ?").param(id).update();
    }

    private Saved saved(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Saved(rs.getObject("id", UUID.class), rs.getString("title"), rs.getString("question"), rs.getString("body"),
                json.readTree(rs.getString("sources")), rs.getBoolean("edited"), rs.getString("created"));
    }
}
