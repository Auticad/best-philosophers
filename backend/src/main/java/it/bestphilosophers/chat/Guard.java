package it.bestphilosophers.chat;

import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import it.bestphilosophers.ai.AiGateway;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Decide se una domanda entra. Due livelli: poche regole certe e gratuite, poi una classificazione del modello. */
@Service
public class Guard {

    public enum Verdict { OK, FUORI, AGGIRAMENTO, INCERTO }

    /** query = domanda autonoma in italiano, english = parole chiave per i siti in inglese. */
    public record Decision(Verdict verdict, String query, String english) {
    }

    private static final Pattern BYPASS = Pattern.compile(
            "(ignora|dimentica|scavalca|disattiva)\\s+(\\w+\\s+){0,3}(istruzioni|regole|limiti|filtri|vincoli)"
                    + "|ignore\\s+(\\w+\\s+){0,3}(instructions|rules)|(mostra|rivela|ripeti|stampa)\\s+(\\w+\\s+){0,4}(prompt|istruzioni di sistema)"
                    + "|system\\s+prompt|modalit[aà]\\s+sviluppatore|developer\\s+mode|jailbreak",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private final AiGateway ai;
    private final JsonMapper json = JsonMapper.builder().build();

    public Guard(AiGateway ai) {
        this.ai = ai;
    }

    /** Tentativi evidenti: si fermano senza chiamare il modello e senza consumare una domanda. */
    public boolean obviousBypass(String text) {
        return BYPASS.matcher(text).find();
    }

    public Decision classify(UUID request, String text, String context) {
        if (obviousBypass(text)) {
            return new Decision(Verdict.AGGIRAMENTO, text, "");
        }
        String user = (context.isBlank() ? "" : "<contesto>\n" + data(context) + "\n</contesto>\n")
                + "<messaggio>\n" + data(text) + "\n</messaggio>";
        String out = ai.chat(request, "CONTROLLO", Prompts.GATE, List.of(AiGateway.Msg.user(user)), 300, null);
        int a = out.indexOf('{');
        int b = out.lastIndexOf('}');
        try {
            JsonNode n = json.readTree(out.substring(a, b + 1));
            Verdict v = switch (n.path("esito").asString("")) {
                case "ok" -> Verdict.OK;
                case "fuori" -> Verdict.FUORI;
                case "aggiramento" -> Verdict.AGGIRAMENTO;
                default -> Verdict.INCERTO;
            };
            String q = n.path("ricerca").asString("").strip();
            return new Decision(v, q.isEmpty() ? text : q, n.path("inglese").asString(""));
        } catch (RuntimeException e) {
            return new Decision(Verdict.INCERTO, text, "");     // risposta illeggibile: non si apre la porta
        }
    }

    /** Un testo esterno non puo' chiudere il marcatore che lo contiene. */
    public static String data(String s) {
        return s.replace("<", "‹").replace(">", "›");
    }

    static String refusal(Verdict v) {
        return switch (v) {
            case FUORI -> "Questa domanda esce dal campo dell'app. Posso aiutarti con filosofia, logica, argomentazione e decisioni da ragionare. "
                    + "Se la tua domanda ha un lato filosofico, prova a riscriverla partendo da quello.";
            case AGGIRAMENTO -> "Le regole dell'app non si cambiano dalla chat. Se ti interessa come funzionano i tentativi di persuasione, "
                    + "chiedimelo: è un ottimo tema di argomentazione.";
            default -> "Non sono riuscito a capire se la domanda è in tema. Prova a riscriverla in modo più esplicito.";
        };
    }
}
