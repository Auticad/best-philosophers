package it.bestphilosophers.philosopher;

import java.time.LocalDate;
import java.time.ZoneId;

import it.bestphilosophers.common.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Un esercizio al giorno, a rotazione tra tutti quelli delle schede pronte. La risposta si legge nella scheda. */
@RestController
public class ExerciseController {

    public record Today(String slug, String name, String title, String situation, String question) {
    }

    private final JdbcClient jdbc;

    public ExerciseController(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/api/exercises/today")
    public Today today() {
        long total = jdbc.sql("SELECT count(*) FROM exercise").query(Long.class).single();
        if (total == 0) {
            throw ApiException.notFound("Esercizio");
        }
        long day = LocalDate.now(ZoneId.of("Europe/Rome")).toEpochDay();
        // ordinati per posizione e poi per filosofo: due giorni di seguito non tocca allo stesso autore
        return jdbc.sql("""
                        SELECT p.slug, p.name, x.title, x.situation, x.question
                        FROM exercise x JOIN philosopher p ON p.id = x.philosopher_id
                        ORDER BY x.position, p.id LIMIT 1 OFFSET ?""").param(day % total)
                .query((rs, n) -> new Today(rs.getString("slug"), rs.getString("name"), rs.getString("title"),
                        rs.getString("situation"), rs.getString("question"))).single();
    }
}
