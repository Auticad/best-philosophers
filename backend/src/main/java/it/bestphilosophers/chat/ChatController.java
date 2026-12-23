package it.bestphilosophers.chat;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import it.bestphilosophers.ai.LimitService;
import it.bestphilosophers.common.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@RestController
public class ChatController {

    private static final Logger log = LoggerFactory.getLogger(ChatController.class);

    public record Item(UUID id, String mode, String title, String updated) {
    }

    public record Message(long id, String role, String title, String body, JsonNode sources, String note) {
    }

    public record Conversation(UUID id, String mode, String title, List<Message> messages) {
    }

    private final ChatService chat;
    private final LimitService limits;
    private final JdbcClient jdbc;
    private final JsonMapper json = JsonMapper.builder().build();

    public ChatController(ChatService chat, LimitService limits, JdbcClient jdbc) {
        this.chat = chat;
        this.limits = limits;
        this.jdbc = jdbc;
    }

    /** Eventi: stato, fonti, testo, fine, errore. Se la pagina si chiude la risposta si completa e resta nella cronologia. */
    @PostMapping(value = "/api/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter ask(@RequestBody ChatService.Ask ask) {
        SseEmitter emitter = new SseEmitter(300_000L);
        Thread.ofVirtual().name("chat").start(() -> {
            try {
                chat.answer(ask, (event, data) -> send(emitter, event, data));
            } catch (ApiException e) {
                send(emitter, "errore", Map.of("message", e.getMessage()));
            } catch (RuntimeException e) {
                log.error("Errore nella chat", e);
                send(emitter, "errore", Map.of("message", "Errore interno. Riprova."));
            } finally {
                emitter.complete();
            }
        });
        return emitter;
    }

    private void send(SseEmitter emitter, String event, Object data) {
        try {
            emitter.send(SseEmitter.event().name(event).data(json.writeValueAsString(data)));
        } catch (IOException | IllegalStateException e) {
            // pagina chiusa: la risposta e' gia' pagata, quindi la si termina e la si salva comunque
        }
    }

    @GetMapping("/api/usage")
    public LimitService.Consumption usage() {
        return limits.consumption();
    }

    @GetMapping("/api/conversations")
    public List<Item> list() {
        return jdbc.sql("""
                        SELECT id, mode, title, to_char(updated_at AT TIME ZONE 'Europe/Rome', 'DD/MM/YYYY') AS updated
                        FROM conversation ORDER BY updated_at DESC LIMIT 100""")
                .query((rs, n) -> new Item(rs.getObject("id", UUID.class), rs.getString("mode"), rs.getString("title"), rs.getString("updated"))).list();
    }

    @GetMapping("/api/conversations/{id}")
    public Conversation get(@PathVariable UUID id) {
        var messages = jdbc.sql("SELECT * FROM message WHERE conversation_id = ? ORDER BY id").param(id)
                .query((rs, n) -> new Message(rs.getLong("id"), rs.getString("role"), rs.getString("title"), rs.getString("body"),
                        json.readTree(rs.getString("sources")), rs.getString("note"))).list();
        return jdbc.sql("SELECT * FROM conversation WHERE id = ?").param(id)
                .query((rs, n) -> new Conversation(id, rs.getString("mode"), rs.getString("title"), messages)).optional()
                .orElseThrow(() -> ApiException.notFound("Conversazione"));
    }

    @DeleteMapping("/api/conversations/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        jdbc.sql("DELETE FROM conversation WHERE id = ?").param(id).update();
    }
}
