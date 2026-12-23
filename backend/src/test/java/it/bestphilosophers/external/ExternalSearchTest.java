package it.bestphilosophers.external;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.net.URI;
import java.util.List;
import java.util.Map;

import it.bestphilosophers.config.AppProperties;
import org.junit.jupiter.api.Test;

class ExternalSearchTest {

    final ExternalSearch search = new ExternalSearch(new AppProperties(
            new AppProperties.Ai("anthropic", "", "", "", "", "", "", "", "", "", Map.of(), BigDecimal.ONE), new AppProperties.Limits(BigDecimal.ONE, 1),
            new AppProperties.Bootstrap("a", ""), new AppProperties.Security(1, 1),
            new AppProperties.External(true, List.of("it.wikipedia.org", "plato.stanford.edu"))), null);

    @Test
    void soloSitiInElencoEInHttps() {
        assertThat(search.allowed(URI.create("https://it.wikipedia.org/wiki/Kant"))).isTrue();
        for (String no : List.of("http://it.wikipedia.org/", "https://it.wikipedia.org.esempio.com/", "https://esempio.com/it.wikipedia.org",
                "https://it.wikipedia.org@esempio.com/", "https://it.wikipedia.org:8443/", "https://127.0.0.1/", "https://postgres/", "file:///etc/passwd")) {
            assertThat(search.allowed(URI.create(no))).as(no).isFalse();
        }
    }

    @Test
    void dallaPaginaSiTieneSoloIlTesto() {
        var p = ExternalSearch.parse("https://plato.stanford.edu/entries/x/", """
                <html><body><nav><p>Menu che non deve comparire in nessun caso dentro al testo estratto.</p></nav><h1>Voce</h1>
                <div id="main-text"><p>Un paragrafo abbastanza lungo da essere tenuto, perché supera i sessanta caratteri.</p><script>x()</script></div>
                <div id="bibliography"><li>Un titolo di libro molto lungo che appartiene alla bibliografia della voce.</li></div></body></html>""");
        assertThat(p.title()).isEqualTo("Voce");
        assertThat(p.text()).contains("abbastanza lungo").doesNotContain("Menu").doesNotContain("bibliografia").doesNotContain("x()");
        assertThat(ExternalSearch.pieces("a".repeat(900) + "\n" + "b".repeat(900))).hasSize(2).allMatch(s -> s.length() <= 1101);
    }
}
