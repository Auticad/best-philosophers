package it.bestphilosophers.content;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Porta le schede dai file YAML al database, a ogni avvio e solo se il file e' cambiato.
 * Una scheda incompleta o senza fonti ferma l'avvio con un messaggio che dice quale file e quale regola.
 */
@Component
public class ContentImporter implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ContentImporter.class);
    private static final Set<String> KINDS = Set.of("VITA", "LOGICA", "PENSIERO");

    private final JdbcClient jdbc;
    private final TransactionTemplate tx;
    private final JsonMapper mapper = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();

    public ContentImporter(JdbcClient jdbc, TransactionTemplate tx) {
        this.jdbc = jdbc;
        this.tx = tx;
    }

    record SourceFile(List<Card.Source> sources) {
    }

    record FallacyFile(List<Fallacy> fallacies) {
    }

    record QuizFile(List<Quiz> questions) {
    }

    record Quiz(String id, String area, String question, List<String> options, String explanation, List<String> sources, String link) {
    }

    static final String OWN = "modifica-personale";
    private static final PathMatchingResourcePatternResolver FILES = new PathMatchingResourcePatternResolver();

    @Override
    public void run(ApplicationArguments args) throws IOException {
        List<Card.Source> sources = parse(FILES.getResource("classpath:content/fonti.yml"), SourceFile.class).sources();
        Resource[] files = FILES.getResources("classpath:content/filosofi/*.yml");
        int changed = tx.execute(status -> {
            sources.forEach(this::saveSource);
            int n = 0;
            for (Resource f : files) {
                n += importFile(f) ? 1 : 0;
            }
            importFallacies();
            importQuiz();
            return n;
        });
        log.info("Schede: {} nei file, {} aggiornate", files.length, changed);
    }

    private boolean importFile(Resource file) {
        String hash = sha256(read(file));
        Card card = parse(file, Card.class);
        String name = file.getFilename();
        var row = jdbc.sql("SELECT id, content_hash, rights_protected FROM philosopher WHERE slug = ?").param(card.slug())
                .query().listOfRows().stream().findFirst()
                .orElseThrow(() -> new IllegalStateException(name + ": filosofo sconosciuto '" + card.slug() + "'"));
        // una scheda modificata da te resta com'e' anche quando il file cambia: la nuova versione arriva col ripristino
        if (hash.equals(row.get("content_hash")) || edited("FILOSOFO", card.slug())) {
            return false;
        }
        Set<String> known = knownSources();
        validate(name, card, (Boolean) row.get("rights_protected"), known);
        save((Integer) row.get("id"), card, hash);
        return true;
    }

    private boolean edited(String kind, String slug) {
        return jdbc.sql("SELECT count(*) FROM content_edit WHERE kind = ? AND slug = ?").params(kind, slug)
                .query(Integer.class).single() > 0;
    }

    private void importFallacies() {
        Set<String> known = knownSources();
        List<Fallacy> all = fallacies();
        int position = 0;
        for (Fallacy f : all) {
            position++;
            validate("fallacie.yml", f, known);
            if (!edited("FALLACIA", f.slug())) {
                save(f, position, hashOf(f));
            }
        }
        jdbc.sql("DELETE FROM fallacy WHERE NOT slug = ANY (?)").param(array(all.stream().map(Fallacy::slug).toList())).update();
    }

    private void importQuiz() {
        Set<String> known = knownSources();
        List<Quiz> all = parse(FILES.getResource("classpath:content/quiz.yml"), QuizFile.class).questions();
        int position = 0;
        for (Quiz q : all) {
            String file = "quiz.yml, " + q.id();
            need(file, "domanda", q.question());
            need(file, "spiegazione", q.explanation());
            rule(file, q.options() != null && new HashSet<>(q.options()).size() == 4, "servono quattro risposte diverse");
            cited(file, "domanda", q.sources(), known);
            jdbc.sql("""
                            INSERT INTO quiz_question (id, position, area, question, options, explanation, source_keys, link)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                            ON CONFLICT (id) DO UPDATE SET position = excluded.position, area = excluded.area,
                                question = excluded.question, options = excluded.options, explanation = excluded.explanation,
                                source_keys = excluded.source_keys, link = excluded.link""")
                    .param(q.id()).param(++position).param(q.area()).param(q.question().strip()).param(array(q.options()))
                    .param(q.explanation().strip()).param(array(q.sources())).param(q.link()).update();
        }
        jdbc.sql("DELETE FROM quiz_question WHERE NOT id = ANY (?)").param(array(all.stream().map(Quiz::id).toList())).update();
    }

    private Set<String> knownSources() {
        return new HashSet<>(jdbc.sql("SELECT key FROM source").query(String.class).list());
    }

    List<Fallacy> fallacies() {
        return parse(FILES.getResource("classpath:content/fallacie.yml"), FallacyFile.class).fallacies();
    }

    Fallacy originalFallacy(String slug) {
        return fallacies().stream().filter(f -> f.slug().equals(slug)).findFirst()
                .orElseThrow(() -> it.bestphilosophers.common.ApiException.notFound("Contenuto"));
    }

    Card originalCard(String slug) {
        return parse(cardFile(slug), Card.class);
    }

    String cardHash(String slug) {
        return sha256(read(cardFile(slug)));
    }

    private static Resource cardFile(String slug) {
        Resource r = FILES.getResource("classpath:content/filosofi/" + slug + ".yml");
        if (!slug.matches("[a-z-]+") || !r.exists()) {
            throw it.bestphilosophers.common.ApiException.notFound("Contenuto");
        }
        return r;
    }

    static String hashOf(Fallacy f) {
        return sha256(f.toString());
    }

    static void validate(String file, Fallacy f, Set<String> known) {
        String where = file + ", " + f.slug();
        need(where, "nome", f.name());
        need(where, "famiglia", f.family());
        need(where, "definizione", f.definition());
        need(where, "esempio", f.example());
        need(where, "spiegazione", f.why());
        need(where, "risposta", f.reply());
        need(where, "caso legittimo", f.legitimate());
        cited(where, f.name(), f.sources(), known);
    }

    void save(Fallacy f, int position, String hash) {
        jdbc.sql("""
                        INSERT INTO fallacy (slug, position, name, aka, family, definition, example, why, reply, legitimate,
                                             source_keys, content_hash)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (slug) DO UPDATE SET position = excluded.position, name = excluded.name, aka = excluded.aka,
                            family = excluded.family, definition = excluded.definition, example = excluded.example,
                            why = excluded.why, reply = excluded.reply, legitimate = excluded.legitimate,
                            source_keys = excluded.source_keys, content_hash = excluded.content_hash""")
                .param(f.slug()).param(position).param(f.name()).param(f.aka()).param(f.family()).param(f.definition().strip())
                .param(f.example().strip()).param(f.why().strip()).param(f.reply().strip()).param(f.legitimate().strip())
                .param(array(f.sources())).param(hash).update();
    }

    /** Regole di contenuto. Il database ne ripete le piu' importanti con vincoli e trigger. */
    static void validate(String file, Card c, boolean rightsProtected, Set<String> known) {
        need(file, "tesi", c.thesis());
        need(file, "nascita", c.born());
        need(file, "morte", c.died());
        rule(file, c.sections() != null && c.works() != null && !c.works().isEmpty(), "mancano sezioni o opere");
        Set<String> kinds = new HashSet<>();
        for (var s : c.sections()) {
            kinds.add(s.kind());
            need(file, "testo di " + s.title(), s.body());
            cited(file, s.title(), s.sources(), known);
        }
        rule(file, kinds.equals(KINDS), "servono le sezioni VITA, LOGICA e PENSIERO");
        for (var w : c.works()) {
            need(file, "riassunto di " + w.title(), w.summary());
            cited(file, w.title(), w.sources(), known);
        }
        for (var r : orEmpty(c.relations())) {
            cited(file, "legame con " + r.to(), r.sources(), known);
        }
        rule(file, !(rightsProtected && !orEmpty(c.excerpts()).isEmpty()), "opere protette: niente estratti");
        for (var e : orEmpty(c.excerpts())) {
            need(file, "punto esatto dell'estratto", e.locus());
            need(file, "testo originale", e.original());
            need(file, "traduzione", e.translation());
            need(file, "traduttore", e.translator());
            cited(file, e.locus(), e.source() == null ? List.of() : List.of(e.source()), known);
        }
        rule(file, orEmpty(c.exercises()).size() >= 3, "servono almeno tre esercizi");
    }

    private static void cited(String file, String what, List<String> keys, Set<String> known) {
        rule(file, keys != null && !keys.isEmpty(), "'" + what + "' non ha una fonte");
        keys.forEach(k -> rule(file, known.contains(k), "'" + what + "' cita la fonte sconosciuta '" + k + "'"));
    }

    private static void need(String file, String what, String value) {
        rule(file, value != null && !value.isBlank(), "manca " + what);
    }

    private static void rule(String file, boolean ok, String message) {
        if (!ok) {
            throw new IllegalStateException(file + ": " + message);
        }
    }

    private static <T> List<T> orEmpty(List<T> l) {
        return l == null ? List.of() : l;
    }

    private void saveSource(Card.Source s) {
        jdbc.sql("""
                        INSERT INTO source (key, title, author, url, license, accessed) VALUES (?, ?, ?, ?, ?, ?)
                        ON CONFLICT (key) DO UPDATE SET title = excluded.title, author = excluded.author,
                            url = excluded.url, license = excluded.license, accessed = excluded.accessed""")
                .params(s.key(), s.title(), s.author(), s.url(), s.license(), LocalDate.parse(s.accessed())).update();
    }

    void save(int id, Card c, String hash) {
        for (String table : List.of("section", "work", "excerpt", "exercise")) {
            jdbc.sql("DELETE FROM " + table + " WHERE philosopher_id = ?").param(id).update();
        }
        jdbc.sql("DELETE FROM relation WHERE from_id = ?").param(id).update();
        jdbc.sql("""
                        UPDATE philosopher SET thesis = ?, born = ?, died = ?, places = ?, language = ?, content_hash = ?
                        WHERE id = ?""")
                .params(c.thesis(), c.born(), c.died(), c.places(), c.language(), hash, id).update();
        int p = 0;
        for (var s : c.sections()) {
            jdbc.sql("INSERT INTO section (philosopher_id, kind, position, title, body, source_keys) VALUES (?, ?, ?, ?, ?, ?)")
                    .params(id, s.kind(), ++p, s.title(), s.body().strip(), array(s.sources())).update();
        }
        p = 0;
        for (var w : c.works()) {
            jdbc.sql("""
                            INSERT INTO work (philosopher_id, position, title, original_title, dating, summary, source_keys)
                            VALUES (?, ?, ?, ?, ?, ?, ?)""")
                    .param(id).param(++p).param(w.title()).param(w.originalTitle()).param(w.dating())
                    .param(w.summary().strip()).param(array(w.sources())).update();
        }
        p = 0;
        for (var e : orEmpty(c.excerpts())) {
            jdbc.sql("""
                            INSERT INTO excerpt (philosopher_id, position, locus, lang, original, translation, translator, source_key)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?)""")
                    .params(id, ++p, e.locus(), e.lang(), e.original().strip(), e.translation().strip(), e.translator(),
                            e.source()).update();
        }
        for (var r : orEmpty(c.relations())) {
            int n = jdbc.sql("""
                            INSERT INTO relation (from_id, to_id, kind, description, source_keys)
                            SELECT ?, id, ?, ?, ? FROM philosopher WHERE slug = ?""")
                    .params(id, r.kind(), r.description().strip(), array(r.sources()), r.to()).update();
            rule(c.slug(), n == 1, "legame con un filosofo sconosciuto: " + r.to());
        }
        p = 0;
        for (var x : c.exercises()) {
            jdbc.sql("""
                            INSERT INTO exercise (philosopher_id, position, title, situation, question, answer)
                            VALUES (?, ?, ?, ?, ?, ?)""")
                    .params(id, ++p, x.title(), x.situation().strip(), x.question().strip(), x.answer().strip()).update();
        }
    }

    static String[] array(List<String> l) {
        return l.toArray(String[]::new);
    }

    <T> T parse(Resource file, Class<T> type) {
        try {
            Map<String, Object> tree = new Yaml(new SafeConstructor(new LoaderOptions())).load(read(file));
            return mapper.convertValue(tree, type);
        } catch (RuntimeException e) {
            throw new IllegalStateException(file.getFilename() + ": file non leggibile, " + e.getMessage(), e);
        }
    }

    private static String read(Resource file) {
        try (InputStream in = file.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
