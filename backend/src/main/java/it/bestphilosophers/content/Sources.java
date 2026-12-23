package it.bestphilosophers.content;

import java.sql.Array;
import java.sql.SQLException;
import java.util.Collection;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Lettura delle fonti citate, nell'ordine richiesto. */
@Component
public class Sources {

    private final JdbcClient jdbc;

    public Sources(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<Card.Source> of(Collection<String> keys) {
        return keys.stream().distinct().map(k -> jdbc.sql("SELECT * FROM source WHERE key = ?").param(k)
                .query((rs, n) -> new Card.Source(rs.getString("key"), rs.getString("title"), rs.getString("author"),
                        rs.getString("url"), rs.getString("license"), rs.getString("accessed"))).single()).toList();
    }

    public static List<String> strings(Array a) throws SQLException {
        return List.of((String[]) a.getArray());
    }
}
