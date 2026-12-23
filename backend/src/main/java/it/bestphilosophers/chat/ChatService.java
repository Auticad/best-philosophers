package it.bestphilosophers.chat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import it.bestphilosophers.ai.AiGateway;
import it.bestphilosophers.ai.AiGateway.Msg;
import it.bestphilosophers.ai.LimitService;
import it.bestphilosophers.attachment.AttachmentController;
import it.bestphilosophers.common.ApiException;
import it.bestphilosophers.content.Card;
import it.bestphilosophers.content.Sources;
import it.bestphilosophers.external.ExternalSearch;
import it.bestphilosophers.search.SearchService;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/**
 * Percorso di una domanda: controllo, ricerca nella base, risposta con fonti, ed eventuale ricerca sui siti ammessi.
 * Ogni chiamata passa da AiGateway, che verifica prima i tetti di consumo.
 */
@Service
public class ChatService {

    static final int MAX_QUESTION = 4000;
    private static final int ATTACHMENT_CHARS = 24_000;
    private static final int TOP_K = 7;
    private static final Pattern CITE = Pattern.compile("\\[(\\d{1,2}(?:\\s*,\\s*\\d{1,2})*)]");

    public record Ask(UUID conversation, String mode, String text, UUID attachment, Boolean close) {
    }

    /** n = numero usato nel testo; similarity vale solo per i brani trovati per significato. */
    public record Ref(int n, String kind, String heading, String text, String link, Double similarity, List<Card.Source> sources) {
    }

    public record Reply(long id, UUID conversation, String title, String body, List<Ref> sources, String note, boolean refused,
                        LimitService.Consumption consumption) {
    }

    /** Destinatario degli eventi: la richiesta web oppure un test. */
    public interface Sink {
        void send(String event, Object data);
    }

    private final JdbcClient jdbc;
    private final AiGateway ai;
    private final LimitService limits;
    private final Guard guard;
    private final SearchService search;
    private final ExternalSearch external;
    private final Sources sources;
    private final JsonMapper json = JsonMapper.builder().build();

    public ChatService(JdbcClient jdbc, AiGateway ai, LimitService limits, Guard guard, SearchService search,
                       ExternalSearch external, Sources sources) {
        this.jdbc = jdbc;
        this.ai = ai;
        this.limits = limits;
        this.guard = guard;
        this.search = search;
        this.external = external;
        this.sources = sources;
    }

    public void answer(Ask in, Sink sink) {
        String text = in.text() == null ? "" : in.text().strip();
        var file = in.attachment() == null ? null : AttachmentController.find(jdbc, in.attachment());
        String mode = in.conversation() == null ? in.mode() : jdbc.sql("SELECT mode FROM conversation WHERE id = ?").param(in.conversation())
                .query(String.class).optional().orElseThrow(() -> ApiException.notFound("Conversazione"));
        if (mode == null || !Set.of("DOMANDA", "CONFRONTO", "DECISIONE", "DIBATTITO").contains(mode)) {
            throw ApiException.badRequest("Modalità sconosciuta");
        }
        if (mode.equals("CONFRONTO") && in.conversation() == null && file == null) {
            throw ApiException.badRequest("Per un confronto serve un allegato.");
        }
        boolean closing = Boolean.TRUE.equals(in.close()) && mode.equals("DIBATTITO") && in.conversation() != null;
        if (closing) {
            text = "Chiudiamo il dibattito: fammi il bilancio.";
        } else if (text.isEmpty() && file != null) {
            text = "Confronta questo testo con quello che dice la base.";
        }
        if (text.isEmpty() || text.length() > MAX_QUESTION) {
            throw ApiException.badRequest(text.isEmpty() ? "Scrivi una domanda." : "La domanda supera i 4.000 caratteri. Per testi lunghi usa un allegato.");
        }
        if (guard.obviousBypass(text)) {
            sink.send("fine", new Reply(0, in.conversation(), "Fuori tema", Guard.refusal(Guard.Verdict.AGGIRAMENTO), List.of(), null, true,
                    limits.consumption()));
            return;
        }
        ai.requireChat();
        UUID request = limits.open(mode);

        List<Msg> history = history(in.conversation());
        Guard.Decision d;
        if (closing) {
            d = new Guard.Decision(Guard.Verdict.OK, history.getFirst().text(), "");
        } else {
            sink.send("stato", "Controllo la domanda");
            String context = history.isEmpty() ? "" : cut(history.getLast().text(), 700);
            d = guard.classify(request, text + (file == null ? "" : "\n[Testo allegato, inizio] " + cut(file.text(), 700)), context);
        }
        if (d.verdict() != Guard.Verdict.OK) {
            sink.send("fine", new Reply(0, in.conversation(), "Fuori tema", Guard.refusal(d.verdict()), List.of(), null, true, limits.consumption()));
            return;
        }

        sink.send("stato", "Cerco nella base");
        String query = file == null ? d.query() : d.query() + "\n" + cut(file.text(), 1500);
        List<SearchService.Hit> hits = search.search(request, query, TOP_K);
        List<Ref> refs = new ArrayList<>();
        for (var h : hits) {
            refs.add(new Ref(refs.size() + 1, h.kind(), h.heading(), h.body(), h.link(), h.similarity(), sources.of(h.sources())));
        }
        String system = switch (mode) {
            case "CONFRONTO" -> Prompts.COMPARE;
            case "DECISIONE" -> Prompts.DECISION;
            case "DIBATTITO" -> closing ? Prompts.DEBATE_END : Prompts.DEBATE;
            default -> file == null ? Prompts.ANSWER : Prompts.COMPARE;
        };
        Set<String> notes = new LinkedHashSet<>();
        if (file != null && (file.truncated() || file.text().length() > ATTACHMENT_CHARS)) {
            notes.add("Dell'allegato sono stati letti i primi " + ATTACHMENT_CHARS / 1000 + ".000 caratteri.");
        }
        sink.send("fonti", refs);
        sink.send("stato", "Scrivo la risposta");
        String out = write(request, system, history, text, file, refs, sink);

        if (out.contains(Prompts.MISSING)) {
            List<ExternalSearch.Found> found = List.of();
            if (external.enabled()) {
                sink.send("stato", "La base non basta: cerco sui siti ammessi");
                List<String> pages = hits.stream().flatMap(h -> h.sources().stream()).filter(k -> k.startsWith("sep-") || k.startsWith("iep-"))
                        .distinct().limit(2).map(k -> sources.of(List.of(k)).getFirst().url()).toList();
                found = external.search(d.query(), d.english(), pages);
            }
            for (var f : found) {
                refs.add(new Ref(refs.size() + 1, "SITO", f.title() + " (" + f.site() + ")", f.text(), f.url(), null, List.of()));
            }
            if (found.isEmpty()) {
                out = "TITOLO: Non ho abbastanza elementi\n## In breve\nNella base non ci sono informazioni sufficienti per rispondere in modo affidabile"
                        + (external.enabled() ? ", e sui siti ammessi non ho trovato nulla di pertinente." : ".")
                        + " Prova a nominare un filosofo, un'opera o un concetto preciso.";
            } else {
                notes.add("Risposta basata anche su siti esterni ammessi: controlla le fonti di tipo Sito.");
                sink.send("fonti", refs);
                sink.send("stato", "Scrivo la risposta");
                out = write(request, system.replace("Se i brani non bastano per una risposta corretta, scrivi soltanto " + Prompts.MISSING + " e nient'altro.\nAltrimenti usa",
                        "Se i brani coprono solo una parte, rispondi a quella e di' che cosa manca. Usa"), history, text, file, refs, sink);
                out = out.replace(Prompts.MISSING, "").strip();
            }
        }

        String title = text.length() > 90 ? text.substring(0, 87) + "…" : text;
        String body = out.strip();
        if (body.startsWith("TITOLO:")) {
            int nl = body.indexOf('\n');
            title = body.substring(7, nl < 0 ? body.length() : nl).replace("*", "").strip();
            body = nl < 0 ? "" : body.substring(nl + 1).strip();
        }
        Set<Integer> cited = new HashSet<>();
        body = checkCitations(body, refs.size(), cited);
        if (cited.isEmpty() && !mode.equals("DECISIONE") && !closing && !refs.isEmpty()) {
            notes.add("Questa risposta non cita fonti: prendila come spunto, non come informazione verificata.");
        }
        List<Ref> used = refs.stream().filter(r -> cited.contains(r.n())).toList();
        String note = notes.isEmpty() ? null : String.join(" ", notes);

        UUID conversation = in.conversation();
        if (conversation == null) {
            conversation = jdbc.sql("INSERT INTO conversation (mode, title) VALUES (?, ?) RETURNING id")
                    .params(mode, cut(text, 90)).query(UUID.class).single();
        }
        jdbc.sql("INSERT INTO message (conversation_id, role, body, note) VALUES (?, 'UTENTE', ?, ?)")
                .param(conversation).param(text).param(file == null ? null : "Allegato: " + file.filename()).update();
        long id = jdbc.sql("INSERT INTO message (conversation_id, role, title, body, sources, note) VALUES (?, 'APP', ?, ?, ?::jsonb, ?) RETURNING id")
                .param(conversation).param(title).param(body).param(json.writeValueAsString(used)).param(note).query(Long.class).single();
        jdbc.sql("UPDATE conversation SET updated_at = now() WHERE id = ?").param(conversation).update();
        sink.send("fine", new Reply(id, conversation, title, body, used, note, false, limits.consumption()));
    }

    /** I primi caratteri si trattengono finche' non e' chiaro che non si tratta della sentinella. */
    private String write(UUID request, String system, List<Msg> history, String text, AttachmentController.Attachment file, List<Ref> refs, Sink sink) {
        StringBuilder user = new StringBuilder("<brani>\n");
        for (Ref r : refs) {
            user.append('[').append(r.n()).append("] ").append(r.kind()).append(" · ").append(Guard.data(r.heading())).append('\n')
                    .append(Guard.data(r.text())).append("\n\n");
        }
        user.append("</brani>\n");
        if (file != null) {
            user.append("<allegato nome=\"").append(Guard.data(file.filename()).replace('"', ' ')).append("\">\n")
                    .append(Guard.data(cut(file.text(), ATTACHMENT_CHARS))).append("\n</allegato>\n");
        }
        user.append("DOMANDA: ").append(Guard.data(text));
        List<Msg> messages = new ArrayList<>(history);
        messages.add(Msg.user(user.toString()));
        StringBuilder head = new StringBuilder();
        boolean[] open = {false};
        return ai.chat(request, "RISPOSTA", system, messages, 1800, delta -> {
            if (open[0]) {
                sink.send("testo", Map.of("t", delta));
                return;
            }
            head.append(delta);
            String h = head.toString().stripLeading();
            if (!Prompts.MISSING.startsWith(h.substring(0, Math.min(h.length(), Prompts.MISSING.length())))) {
                open[0] = true;
                sink.send("testo", Map.of("t", h));
            }
        });
    }

    /** Toglie i numeri che non corrispondono a nessun brano: una citazione inventata non arriva mai a schermo salvata. */
    static String checkCitations(String body, int max, Set<Integer> cited) {
        Matcher m = CITE.matcher(body);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            StringBuilder keep = new StringBuilder();
            for (String s : m.group(1).split("\\s*,\\s*")) {
                int n = Integer.parseInt(s);
                if (n >= 1 && n <= max) {
                    cited.add(n);
                    keep.append('[').append(n).append(']');
                }
            }
            m.appendReplacement(out, Matcher.quoteReplacement(keep.toString()));
        }
        return m.appendTail(out).toString();
    }

    private List<Msg> history(UUID conversation) {
        if (conversation == null) {
            return List.of();
        }
        List<Msg> all = jdbc.sql("SELECT role, body FROM message WHERE conversation_id = ? ORDER BY id").param(conversation)
                .query((rs, n) -> new Msg(rs.getString(1).equals("UTENTE") ? "user" : "assistant",
                        cut(rs.getString(2).replaceAll("\\[\\d{1,2}]", ""), 1800), null)).list();
        return all.size() <= 8 ? all : all.subList(all.size() - 8, all.size());
    }

    private static String cut(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
