package it.bestphilosophers.search;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import it.bestphilosophers.ai.AiGateway;
import it.bestphilosophers.ai.LimitService;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import tools.jackson.databind.json.JsonMapper;

/** Misura la ricerca: quante volte un brano giusto compare fra i primi cinque. */
@Service
public class EvaluationService {

    /** Soglia decisa nel documento di progetto. */
    public static final double TARGET = 0.85;

    public record Question(String domanda, List<String> attesi) {
    }

    public record Check(String testo, String esito) {
    }

    public record Case(String testo, List<String> attesi) {
    }

    public record Suite(List<Question> ricerca, List<Check> guardrail, List<Case> fallacie) {
    }

    public record Miss(String input, String expected, String got) {
    }

    public record Report(String name, String method, int passed, int total, double target, List<Miss> misses) {
    }

    private final SearchService search;
    private final AiGateway ai;
    private final LimitService limits;

    public EvaluationService(SearchService search, AiGateway ai, LimitService limits) {
        this.search = search;
        this.ai = ai;
        this.limits = limits;
    }

    public static Suite suite() {
        try (InputStream in = new ClassPathResource("content/valutazione.yml").getInputStream()) {
            Map<String, Object> tree = new Yaml(new SafeConstructor(new LoaderOptions())).load(in);
            return JsonMapper.builder().build().convertValue(tree, Suite.class);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    public Report retrieval() {
        List<Question> questions = suite().ricerca();
        boolean semantic = search.semantic();
        List<float[]> vectors = null;
        if (semantic) {
            UUID request = limits.openService("PROVE");
            vectors = ai.embed(request, questions.stream().map(Question::domanda).toList());
        }
        List<Miss> misses = new java.util.ArrayList<>();
        for (int i = 0; i < questions.size(); i++) {
            Question q = questions.get(i);
            List<String> nodes = search.search(q.domanda(), semantic ? vectors.get(i) : null, 5).stream()
                    .map(SearchService.Hit::node).distinct().toList();
            if (nodes.stream().noneMatch(q.attesi()::contains)) {
                misses.add(new Miss(q.domanda(), String.join(", ", q.attesi()), String.join(", ", nodes)));
            }
        }
        return new Report("Ricerca", semantic ? "Significato e parole" : "Solo parole: manca la chiave OpenAI",
                questions.size() - misses.size(), questions.size(), TARGET, misses);
    }
}
