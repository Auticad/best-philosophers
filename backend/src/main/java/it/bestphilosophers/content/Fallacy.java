package it.bestphilosophers.content;

import java.util.List;

/** Voce del catalogo, uguale nel file YAML e nella risposta dell'API. legitimate = quando il ragionamento e' corretto. */
public record Fallacy(String slug, String name, String aka, String family, String definition, String example, String why,
                      String reply, String legitimate, List<String> sources) {
}
