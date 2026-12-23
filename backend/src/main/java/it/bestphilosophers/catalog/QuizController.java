package it.bestphilosophers.catalog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import it.bestphilosophers.common.ApiException;
import it.bestphilosophers.content.Card;
import it.bestphilosophers.content.Sources;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Quiz di autovalutazione. La risposta giusta esce dal server solo dopo che si e' risposto. */
@RestController
public class QuizController {

    private static final Set<String> AREAS = Set.of("FALLACIE", "LOGICA", "DECISIONI", "FILOSOFI");

    public record Question(String id, String area, String question, List<String> options) {
    }

    public record Answer(String option) {
    }

    public record Outcome(boolean correct, String right, String explanation, String link, List<Card.Source> cited) {
    }

    /** last* = ultimo tentativo di ogni domanda: e' la fotografia di oggi, non la media di sempre. */
    public record Area(String area, int total, int answered, int correct) {
    }

    private final JdbcClient jdbc;
    private final Sources sources;

    public QuizController(JdbcClient jdbc, Sources sources) {
        this.jdbc = jdbc;
        this.sources = sources;
    }

    /** only=errori ripropone le domande sbagliate all'ultimo tentativo; altrimenti prima quelle mai viste. */
    @GetMapping("/api/quiz")
    public List<Question> draw(@RequestParam(defaultValue = "") String area, @RequestParam(defaultValue = "10") int count,
                               @RequestParam(defaultValue = "") String only) {
        if (!area.isEmpty() && !AREAS.contains(area)) {
            throw ApiException.badRequest("Area sconosciuta");
        }
        return jdbc.sql("""
                        SELECT q.id, q.area, q.question, q.options
                        FROM quiz_question q
                        LEFT JOIN LATERAL (SELECT correct FROM quiz_attempt a WHERE a.question_id = q.id ORDER BY a.id DESC LIMIT 1) l ON true
                        WHERE (:area = '' OR q.area = :area) AND (:errors = false OR l.correct = false)
                        ORDER BY l.correct IS NOT NULL, coalesce(l.correct, false), random() LIMIT :count""")
                .param("area", area).param("errors", only.equals("errori")).param("count", Math.clamp(count, 1, 100))
                .query((rs, n) -> {
                    List<String> options = new ArrayList<>(Sources.strings(rs.getArray("options")));
                    Collections.shuffle(options);
                    return new Question(rs.getString("id"), rs.getString("area"), rs.getString("question"), options);
                }).list();
    }

    @PostMapping("/api/quiz/{id}")
    public Outcome answer(@PathVariable String id, @RequestBody Answer a) {
        record Row(List<String> options, String explanation, String link, List<String> sources) {
        }
        Row q = jdbc.sql("SELECT * FROM quiz_question WHERE id = ?").param(id)
                .query((rs, n) -> new Row(Sources.strings(rs.getArray("options")), rs.getString("explanation"),
                        rs.getString("link"), Sources.strings(rs.getArray("source_keys"))))
                .optional().orElseThrow(() -> ApiException.notFound("Quesito"));
        if (!q.options().contains(a.option())) {
            throw ApiException.badRequest("Risposta non prevista");
        }
        boolean correct = q.options().getFirst().equals(a.option());
        jdbc.sql("INSERT INTO quiz_attempt (question_id, correct) VALUES (?, ?)").params(id, correct).update();
        return new Outcome(correct, q.options().getFirst(), q.explanation(), q.link(), sources.of(q.sources()));
    }

    @GetMapping("/api/quiz/progress")
    public List<Area> progress() {
        return jdbc.sql("""
                        SELECT q.area, count(*) AS total, count(l.correct) AS answered, count(*) FILTER (WHERE l.correct) AS correct
                        FROM quiz_question q
                        LEFT JOIN LATERAL (SELECT correct FROM quiz_attempt a WHERE a.question_id = q.id ORDER BY a.id DESC LIMIT 1) l ON true
                        GROUP BY q.area ORDER BY min(q.position)""")
                .query((rs, n) -> new Area(rs.getString("area"), rs.getInt("total"), rs.getInt("answered"), rs.getInt("correct"))).list();
    }

    @DeleteMapping("/api/quiz/progress")
    @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void reset() {
        jdbc.sql("DELETE FROM quiz_attempt").update();
    }
}
