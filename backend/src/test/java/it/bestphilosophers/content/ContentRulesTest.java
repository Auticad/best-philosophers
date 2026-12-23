package it.bestphilosophers.content;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

/** Le regole sulla provenienza: una scheda che le viola non deve entrare. */
class ContentRulesTest {

    static final Set<String> KNOWN = Set.of("f1");

    static Card card(List<String> sectionSources, List<Card.Excerpt> excerpts) {
        var sections = List.of(new Card.Section("VITA", "v", "testo", sectionSources),
                new Card.Section("LOGICA", "l", "testo", List.of("f1")),
                new Card.Section("PENSIERO", "p", "testo", List.of("f1")));
        return new Card("x", "tesi", "1", "2", null, null, sections,
                List.of(new Card.Work("o", null, null, "riassunto", List.of("f1"))), excerpts, null,
                java.util.Collections.nCopies(3, new Card.Exercise("t", "s", "q", "a")));
    }

    static final Card.Excerpt OK = new Card.Excerpt("I, 1", "latino", "testo", "testo", "Traduzione del progetto", "f1");

    @Test
    void schedaCompletaAccettata() {
        assertThatCode(() -> ContentImporter.validate("f", card(List.of("f1"), List.of(OK)), false, KNOWN)).doesNotThrowAnyException();
    }

    @Test
    void sezioneSenzaFonteRifiutata() {
        assertThatThrownBy(() -> ContentImporter.validate("f", card(List.of(), null), false, KNOWN))
                .hasMessageContaining("non ha una fonte");
    }

    @Test
    void fonteSconosciutaRifiutata() {
        assertThatThrownBy(() -> ContentImporter.validate("f", card(List.of("inventata"), null), false, KNOWN))
                .hasMessageContaining("fonte sconosciuta");
    }

    @Test
    void estrattoDiAutoreProtettoRifiutato() {
        assertThatThrownBy(() -> ContentImporter.validate("f", card(List.of("f1"), List.of(OK)), true, KNOWN))
                .hasMessageContaining("niente estratti");
    }

    @Test
    void estrattoSenzaTraduttoreRifiutato() {
        var e = new Card.Excerpt("I, 1", "latino", "testo", "testo", null, "f1");
        assertThatThrownBy(() -> ContentImporter.validate("f", card(List.of("f1"), List.of(e)), false, KNOWN))
                .hasMessageContaining("traduttore");
    }
}
