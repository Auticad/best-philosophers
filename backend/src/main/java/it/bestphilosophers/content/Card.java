package it.bestphilosophers.content;

import java.util.List;

/** Contenuto di una scheda, uguale nel file YAML e nella risposta dell'API. */
public record Card(String slug, String thesis, String born, String died, String places, String language,
                   List<Section> sections, List<Work> works, List<Excerpt> excerpts, List<Relation> relations,
                   List<Exercise> exercises) {

    public record Section(String kind, String title, String body, List<String> sources) {
    }

    public record Work(String title, String originalTitle, String dating, String summary, List<String> sources) {
    }

    public record Excerpt(String locus, String lang, String original, String translation, String translator,
                          String source) {
    }

    /** toName e' vuoto nel file YAML e viene riempito dall'API. */
    public record Relation(String to, String toName, String kind, String description, List<String> sources) {
    }

    public record Exercise(String title, String situation, String question, String answer) {
    }

    public record Source(String key, String title, String author, String url, String license, String accessed) {
    }
}
