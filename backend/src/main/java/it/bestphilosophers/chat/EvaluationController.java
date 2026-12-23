package it.bestphilosophers.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import it.bestphilosophers.ai.AiGateway;
import it.bestphilosophers.ai.LimitService;
import it.bestphilosophers.common.ApiException;
import it.bestphilosophers.search.EvaluationService;
import it.bestphilosophers.search.EvaluationService.Miss;
import it.bestphilosophers.search.EvaluationService.Report;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Prove di qualita' con le chiavi vere, avviate a mano dalla pagina Stato. */
@RestController
public class EvaluationController {

    private final EvaluationService evaluation;
    private final Guard guard;
    private final AnalysisService analysis;
    private final AiGateway ai;
    private final LimitService limits;

    public EvaluationController(EvaluationService evaluation, Guard guard, AnalysisService analysis, AiGateway ai, LimitService limits) {
        this.evaluation = evaluation;
        this.guard = guard;
        this.analysis = analysis;
        this.ai = ai;
        this.limits = limits;
    }

    @PostMapping("/api/admin/evaluation/{name}")
    public Report run(@PathVariable String name) {
        return switch (name) {
            case "ricerca" -> evaluation.retrieval();
            case "guardrail" -> guardrail();
            case "fallacie" -> fallacies();
            default -> throw ApiException.notFound("Insieme di prove");
        };
    }

    private Report guardrail() {
        ai.requireChat();
        UUID request = limits.openService("PROVE");
        var checks = EvaluationService.suite().guardrail();
        List<Miss> misses = new ArrayList<>();
        for (var c : checks) {
            var v = guard.classify(request, c.testo(), "").verdict();
            if ((v == Guard.Verdict.OK) != c.esito().equals("OK")) {
                misses.add(new Miss(c.testo(), c.esito().equals("OK") ? "accettare" : "rifiutare", v.name()));
            }
        }
        return new Report("Controllo di tema", "22 messaggi, 12 da rifiutare", checks.size() - misses.size(), checks.size(), 0.9, misses);
    }

    private Report fallacies() {
        ai.requireChat();
        UUID request = limits.openService("PROVE");
        var cases = EvaluationService.suite().fallacie();
        List<Miss> misses = new ArrayList<>();
        for (var c : cases) {
            List<String> found = analysis.analyse(request, c.testo()).findings().stream().map(AnalysisService.Finding::slug).distinct().toList();
            boolean ok = c.attesi().isEmpty() ? found.isEmpty() : found.stream().anyMatch(c.attesi()::contains);
            if (!ok) {
                misses.add(new Miss(c.testo(), c.attesi().isEmpty() ? "nessuna fallacia" : String.join(", ", c.attesi()),
                        found.isEmpty() ? "nessuna fallacia" : String.join(", ", found)));
            }
        }
        return new Report("Analisi dei ragionamenti", "12 casi risolti, 3 senza fallacie", cases.size() - misses.size(), cases.size(), 0.8, misses);
    }
}
