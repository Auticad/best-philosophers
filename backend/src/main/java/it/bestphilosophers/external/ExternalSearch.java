package it.bestphilosophers.external;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import it.bestphilosophers.config.AppProperties;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Ricerca su pochi siti ammessi, quando la base non basta: Wikipedia (it, en) e le voci Stanford e IEP gia' fra le nostre fonti.
 * Regole: solo https, solo gli host in elenco (anche dopo un reindirizzamento), al massimo quattro pagine per domanda,
 * niente parametri personali. Le pagine lette restano in memoria per 30 giorni.
 */
@Service
public class ExternalSearch {

    private static final Logger log = LoggerFactory.getLogger(ExternalSearch.class);
    private static final int MAX_BYTES = 3_000_000;
    private static final int PASSAGE_CHARS = 1100;

    public record Found(String title, String site, String url, String text) {
    }

    record Page(String title, String url, String text) {
    }

    private final AppProperties.External config;
    private final JdbcClient jdbc;
    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NEVER).build();

    public ExternalSearch(AppProperties props, JdbcClient jdbc) {
        this.config = props.external();
        this.jdbc = jdbc;
    }

    public boolean enabled() {
        return config.enabled();
    }

    /** encyclopedia = indirizzi Stanford o IEP collegati ai brani migliori della base. */
    public List<Found> search(String italian, String english, List<String> encyclopedia) {
        List<Page> pages = new ArrayList<>();
        encyclopedia.stream().distinct().limit(2).forEach(u -> add(pages, () -> article(u)));
        add(pages, () -> wikipedia("it.wikipedia.org", italian));
        add(pages, () -> wikipedia("en.wikipedia.org", english));
        Set<String> words = words(italian + " " + english);
        record Scored(Found found, double score) {
        }
        List<Scored> all = new ArrayList<>();
        for (Page p : pages) {
            for (String text : pieces(p.text())) {
                Set<String> w = words(text);
                w.retainAll(words);
                all.add(new Scored(new Found(p.title(), URI.create(p.url()).getHost(), p.url(), text), w.size()));
            }
        }
        // al massimo due brani per pagina, cosi' una voce lunghissima non esclude le altre
        List<Found> out = new ArrayList<>();
        all.stream().filter(s -> s.score() >= 2).sorted(Comparator.comparingDouble(Scored::score).reversed()).forEach(s -> {
            long same = out.stream().filter(f -> f.url().equals(s.found().url())).count();
            if (out.size() < 5 && same < 2) {
                out.add(s.found());
            }
        });
        return out;
    }

    private interface Loader {
        Page load() throws IOException, InterruptedException;
    }

    private static void add(List<Page> pages, Loader loader) {
        try {
            Page p = loader.load();
            if (p != null && !p.text().isBlank()) {
                pages.add(p);
            }
        } catch (IOException | RuntimeException e) {
            log.warn("Pagina esterna non letta: {}", e.toString());     // un sito fermo non blocca la risposta
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private Page wikipedia(String host, String query) throws IOException, InterruptedException {
        if (query == null || query.isBlank()) {
            return null;
        }
        String base = "https://" + host + "/w/api.php?format=json&formatversion=2&action=query";
        JsonNode hits = json.readTree(get(base + "&list=search&srlimit=1&srsearch=" + enc(query))).path("query").path("search");
        if (!hits.isArray() || hits.isEmpty()) {
            return null;
        }
        String title = hits.get(0).path("title").asString("");
        String url = "https://" + host + "/wiki/" + enc(title.replace(' ', '_'));
        Page cached = cached(url);
        if (cached != null) {
            return cached;
        }
        JsonNode page = json.readTree(get(base + "&prop=extracts&explaintext=1&redirects=1&titles=" + enc(title)))
                .path("query").path("pages").path(0);
        return store(new Page(title, url, page.path("extract").asString("")));
    }

    private Page article(String url) throws IOException, InterruptedException {
        Page cached = cached(url);
        return cached != null ? cached : store(parse(url, get(url)));
    }

    static Page parse(String url, String html) {
        Document d = Jsoup.parse(html, url);
        d.select("script,style,noscript,nav,header,footer,form,#toc,#bibliography,#academic-tools,#other-internet-resources,#related-entries").remove();
        Element main = d.selectFirst("#main-text, article, .entry-content, main");
        StringBuilder text = new StringBuilder();
        for (Element p : (main == null ? d.body() : main).select("p, blockquote, li")) {
            if (p.text().length() > 60) {
                text.append(p.text()).append("\n\n");
            }
        }
        Element h1 = d.selectFirst("h1");
        return new Page(h1 == null ? d.title() : h1.text(), url, text.toString());
    }

    private Page cached(String url) {
        return jdbc.sql("SELECT title, body FROM external_page WHERE url = ? AND fetched_at > now() - interval '30 days'").param(url)
                .query((rs, n) -> new Page(rs.getString(1), url, rs.getString(2))).optional().orElse(null);
    }

    private Page store(Page p) {
        jdbc.sql("""
                        INSERT INTO external_page (url, title, body) VALUES (?, ?, ?)
                        ON CONFLICT (url) DO UPDATE SET title = excluded.title, body = excluded.body, fetched_at = now()""")
                .params(p.url(), p.title(), p.text()).update();
        return p;
    }

    boolean allowed(URI u) {
        return "https".equals(u.getScheme()) && u.getPort() == -1 && u.getUserInfo() == null && u.getHost() != null
                && config.allowedHosts().contains(u.getHost().toLowerCase(Locale.ROOT));
    }

    private String get(String url) throws IOException, InterruptedException {
        URI u = URI.create(url);
        for (int hop = 0; hop < 3; hop++) {
            if (!allowed(u)) {
                throw new IOException("Sito non ammesso: " + u.getHost());
            }
            HttpResponse<InputStream> r = http.send(HttpRequest.newBuilder(u).timeout(Duration.ofSeconds(12))
                    .header("User-Agent", "BestPhilosophers/1.0 (uso personale; github.com/Auticad)").build(), HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream in = r.body()) {
                if (r.statusCode() >= 300 && r.statusCode() < 400) {
                    u = u.resolve(r.headers().firstValue("location").orElseThrow(() -> new IOException("Reindirizzamento vuoto")));
                    continue;
                }
                if (r.statusCode() != 200) {
                    throw new IOException(u.getHost() + " ha risposto " + r.statusCode());
                }
                return new String(in.readNBytes(MAX_BYTES), StandardCharsets.UTF_8);
            }
        }
        throw new IOException("Troppi reindirizzamenti");
    }

    static List<String> pieces(String text) {
        List<String> out = new ArrayList<>();
        StringBuilder b = new StringBuilder();
        for (String p : text.split("\\n+")) {
            String t = p.strip();
            if (t.length() < 60) {
                continue;
            }
            t = t.length() > PASSAGE_CHARS ? t.substring(0, PASSAGE_CHARS) : t;
            if (b.length() + t.length() > PASSAGE_CHARS && !b.isEmpty()) {
                out.add(b.toString().strip());
                b.setLength(0);
            }
            b.append(t).append('\n');
        }
        if (!b.isEmpty()) {
            out.add(b.toString().strip());
        }
        return out;
    }

    private static Set<String> words(String s) {
        Set<String> out = new LinkedHashSet<>();
        for (String w : Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            if (w.length() > 3) {
                out.add(w.length() > 6 ? w.substring(0, 6) : w);    // radice approssimata
            }
        }
        return new HashSet<>(out);
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
