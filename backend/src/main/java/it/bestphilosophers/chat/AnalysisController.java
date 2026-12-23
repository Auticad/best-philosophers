package it.bestphilosophers.chat;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AnalysisController {

    public record Text(String text) {
    }

    private final AnalysisService analysis;

    public AnalysisController(AnalysisService analysis) {
        this.analysis = analysis;
    }

    @PostMapping("/api/analysis")
    public AnalysisService.Analysis analyse(@RequestBody Text t) {
        return analysis.analyse(t.text());
    }
}
