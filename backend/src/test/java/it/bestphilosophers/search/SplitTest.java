package it.bestphilosophers.search;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SplitTest {

    @Test
    void nonPerdeTestoENonSuperaLaMisura() {
        String text = ("Una frase di prova che si ripete. ".repeat(80)).strip() + "\n\n" + "x".repeat(3000) + "\n\nFine.";
        var parts = PassageIndexer.split(text, 1400);
        assertThat(parts).allMatch(p -> p.length() <= 1400);
        assertThat(String.join("", parts).replaceAll("\\s", "")).isEqualTo(text.replaceAll("\\s", ""));
    }
}
