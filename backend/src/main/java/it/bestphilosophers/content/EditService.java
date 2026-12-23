package it.bestphilosophers.content;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import it.bestphilosophers.common.ApiException;
import it.bestphilosophers.search.PassageIndexer;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Modifiche personali ai contenuti. Il file originale non si tocca mai: la modifica vive nel database, sopravvive
 * agli aggiornamenti dell'app e si puo' annullare. I testi cambiati ricevono la fonte "Modifica personale".
 */
@Service
public class EditService {

    private final JdbcClient jdbc;
    private final TransactionTemplate tx;
    private final ContentImporter importer;
    private final PassageIndexer indexer;
    private final JsonMapper json = JsonMapper.builder().build();

    public EditService(JdbcClient jdbc, TransactionTemplate tx, ContentImporter importer, PassageIndexer indexer) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.importer = importer;
        this.indexer = indexer;
    }

    /** Si cambiano i testi. Struttura, fonti, testo originale degli estratti e filosofi collegati restano quelli del file. */
    public void saveCard(String slug, Card in) {
        Card o = importer.originalCard(slug);
        same(in.sections(), o.sections(), "sezioni");
        same(in.works(), o.works(), "opere");
        same(in.excerpts(), o.excerpts(), "estratti");
        same(in.relations(), o.relations(), "legami");
        same(in.exercises(), o.exercises(), "esercizi");
        List<Card.Section> sections = new ArrayList<>();
        for (int i = 0; i < o.sections().size(); i++) {
            var a = o.sections().get(i);
            var b = in.sections().get(i);
            sections.add(new Card.Section(a.kind(), text(b.title()), text(b.body()),
                    sources(a.sources(), differs(a.title(), b.title()) || differs(a.body(), b.body()))));
        }
        List<Card.Work> works = new ArrayList<>();
        for (int i = 0; i < o.works().size(); i++) {
            var a = o.works().get(i);
            var b = in.works().get(i);
            works.add(new Card.Work(a.title(), a.originalTitle(), a.dating(), text(b.summary()),
                    sources(a.sources(), differs(a.summary(), b.summary()))));
        }
        List<Card.Excerpt> excerpts = new ArrayList<>();
        for (int i = 0; i < size(o.excerpts()); i++) {
            var a = o.excerpts().get(i);
            var b = in.excerpts().get(i);
            boolean changed = differs(a.translation(), b.translation());
            excerpts.add(new Card.Excerpt(a.locus(), a.lang(), a.original(), text(b.translation()),
                    changed ? "Traduzione modificata da te" : a.translator(), a.source()));
        }
        List<Card.Relation> relations = new ArrayList<>();
        for (int i = 0; i < size(o.relations()); i++) {
            var a = o.relations().get(i);
            var b = in.relations().get(i);
            relations.add(new Card.Relation(a.to(), null, a.kind(), text(b.description()),
                    sources(a.sources(), differs(a.description(), b.description()))));
        }
        List<Card.Exercise> exercises = in.exercises().stream()
                .map(x -> new Card.Exercise(text(x.title()), text(x.situation()), text(x.question()), text(x.answer()))).toList();
        Card c = new Card(slug, text(in.thesis()), o.born(), o.died(), o.places(), o.language(), sections, works, excerpts,
                relations, exercises);
        tx.executeWithoutResult(s -> {
            record Row(int id, boolean rightsProtected) {
            }
            Row p = jdbc.sql("SELECT id, rights_protected FROM philosopher WHERE slug = ?").param(slug)
                    .query((rs, n) -> new Row(rs.getInt(1), rs.getBoolean(2))).single();
            checked(() -> ContentImporter.validate(slug, c, p.rightsProtected(), known()));
            store("FILOSOFO", slug, c, importer.cardHash(slug));
            importer.save(p.id(), c, "modificata");
        });
        indexer.syncLater();
    }

    public void saveFallacy(String slug, Fallacy in) {
        Fallacy o = importer.originalFallacy(slug);
        Fallacy f = new Fallacy(slug, o.name(), o.aka(), o.family(), text(in.definition()), text(in.example()), text(in.why()),
                text(in.reply()), text(in.legitimate()), o.sources());
        boolean changed = differs(o.definition(), f.definition()) || differs(o.example(), f.example()) || differs(o.why(), f.why())
                || differs(o.reply(), f.reply()) || differs(o.legitimate(), f.legitimate());
        Fallacy done = new Fallacy(slug, f.name(), f.aka(), f.family(), f.definition(), f.example(), f.why(), f.reply(),
                f.legitimate(), sources(o.sources(), changed));
        tx.executeWithoutResult(s -> {
            checked(() -> ContentImporter.validate(slug, done, known()));
            store("FALLACIA", slug, done, ContentImporter.hashOf(o));
            importer.save(done, positionOf(slug), "modificata");
        });
        indexer.syncLater();
    }

    public void restore(String kind, String slug) {
        tx.executeWithoutResult(s -> {
            int n = jdbc.sql("DELETE FROM content_edit WHERE kind = ? AND slug = ?").params(kind, slug).update();
            if (n == 0) {
                throw ApiException.notFound("Contenuto modificato");
            }
            if (kind.equals("FILOSOFO")) {
                int id = jdbc.sql("SELECT id FROM philosopher WHERE slug = ?").param(slug).query(Integer.class).single();
                importer.save(id, importer.originalCard(slug), importer.cardHash(slug));
            } else {
                Fallacy o = importer.originalFallacy(slug);
                importer.save(o, positionOf(slug), ContentImporter.hashOf(o));
            }
        });
        indexer.syncLater();
    }

    private int positionOf(String slug) {
        return jdbc.sql("SELECT position FROM fallacy WHERE slug = ?").param(slug).query(Integer.class).single();
    }

    private void store(String kind, String slug, Object data, String baseHash) {
        jdbc.sql("""
                        INSERT INTO content_edit (kind, slug, data, base_hash) VALUES (?, ?, ?::jsonb, ?)
                        ON CONFLICT (kind, slug) DO UPDATE SET data = excluded.data, updated_at = now()""")
                .params(kind, slug, json.writeValueAsString(data), baseHash).update();
    }

    private Set<String> known() {
        return new HashSet<>(jdbc.sql("SELECT key FROM source").query(String.class).list());
    }

    private static List<String> sources(List<String> original, boolean changed) {
        if (!changed) {
            return original;
        }
        List<String> l = new ArrayList<>(original);
        l.add(ContentImporter.OWN);
        return l;
    }

    private static void same(List<?> a, List<?> b, String what) {
        if (size(a) != size(b)) {
            throw ApiException.badRequest("Il numero di " + what + " non può cambiare.");
        }
    }

    private static int size(List<?> l) {
        return l == null ? 0 : l.size();
    }

    private static boolean differs(String a, String b) {
        return !Objects.equals(text(a), text(b));
    }

    private static String text(String s) {
        String t = s == null ? "" : s.replace("\r", "").strip();
        if (t.length() > 8000) {
            throw ApiException.badRequest("Un testo supera gli 8.000 caratteri.");
        }
        return t;
    }

    /** Le regole dell'importazione valgono anche qui, ma l'errore torna a chi scrive invece di fermare l'app. */
    private static void checked(Runnable rules) {
        try {
            rules.run();
        } catch (IllegalStateException e) {
            throw ApiException.badRequest(e.getMessage());
        }
    }
}
