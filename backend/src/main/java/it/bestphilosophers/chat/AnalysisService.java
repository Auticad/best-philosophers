package it.bestphilosophers.chat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import it.bestphilosophers.ai.AiGateway;
import it.bestphilosophers.ai.LimitService;
import it.bestphilosophers.common.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Palestra: smonta un ragionamento in tesi, premesse, presupposti e fallacie del catalogo. */
@Service
public class AnalysisService {

    public record Finding(String slug, String name, String quote, String why, String legitimate) {
    }

    /** discarded = segnalazioni del modello scartate perche' fuori catalogo o con parole che nel testo non ci sono. */
    public record Analysis(String thesis, List<String> premises, List<String> assumptions, List<Finding> findings, String solid,
                           String better, List<String> questions, int discarded, LimitService.Consumption consumption) {
    }

    private final JdbcClient jdbc;
    private final AiGateway ai;
    private final LimitService limits;
    private final Guard guard;
    private final JsonMapper json = JsonMapper.builder().build();

    public AnalysisService(JdbcClient jdbc, AiGateway ai, LimitService limits, Guard guard) {
        this.jdbc = jdbc;
        this.ai = ai;
        this.limits = limits;
        this.guard = guard;
    }

    public Analysis analyse(String text) {
        String t = text == null ? "" : text.strip();
        if (t.length() < 20 || t.length() > 6000) {
            throw ApiException.badRequest("Incolla un testo da 20 a 6.000 caratteri.");
        }
        ai.requireChat();
        return analyse(limits.open("ANALISI"), t);
    }

    /** Qui non serve il controllo di tema: qualunque testo puo' contenere un ragionamento, e l'uscita e' solo un'analisi. */
    Analysis analyse(UUID request, String text) {
        Map<String, String[]> catalogue = new LinkedHashMap<>();
        jdbc.sql("SELECT slug, name, definition, legitimate FROM fallacy ORDER BY position")
                .query((rs, n) -> catalogue.put(rs.getString(1), new String[]{rs.getString(2), rs.getString(3), rs.getString(4)})).list();
        StringBuilder list = new StringBuilder();
        catalogue.forEach((slug, v) -> list.append("- ").append(slug).append(": ").append(v[1]).append(" Legittimo se: ").append(v[2]).append('\n'));
        String out = ai.chat(request, "ANALISI", Prompts.ANALYSIS.replace("%s", list), List.of(AiGateway.Msg.user("<testo>\n" + Guard.data(text) + "\n</testo>")),
                1800, null);
        JsonNode n;
        try {
            n = json.readTree(out.substring(out.indexOf('{'), out.lastIndexOf('}') + 1));
        } catch (RuntimeException e) {
            throw new ApiException(org.springframework.http.HttpStatus.BAD_GATEWAY, "L'analisi è arrivata incompleta. Riprova con un testo più breve.");
        }
        List<Finding> findings = new ArrayList<>();
        int discarded = 0;
        String plain = plain(text);
        for (JsonNode f : n.path("fallacie")) {
            String[] entry = catalogue.get(f.path("slug").asString(""));
            String quote = f.path("citazione").asString("").strip();
            if (entry == null || quote.length() < 3 || !plain.contains(plain(quote))) {
                discarded++;
                continue;
            }
            findings.add(new Finding(f.path("slug").asString(), entry[0], quote, f.path("perche").asString(""), entry[2]));
        }
        return new Analysis(n.path("tesi").asString(""), strings(n.path("premesse")), strings(n.path("presupposti")), findings,
                n.path("solido").asString(""), n.path("migliore").asString(""), strings(n.path("domande")), discarded, limits.consumption());
    }

    private static List<String> strings(JsonNode a) {
        List<String> out = new ArrayList<>();
        a.forEach(x -> out.add(x.asString("")));
        return out;
    }

    /** Confronto che ignora maiuscole, virgolette, apostrofi e spazi: le parole invece devono coincidere. */
    static String plain(String s) {
        return s.toLowerCase().replaceAll("[^\\p{L}\\p{N}]+", " ").strip();
    }
}
