package it.bestphilosophers.ai;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;

import it.bestphilosophers.common.ApiException;
import it.bestphilosophers.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Unico punto da cui partono le chiamate a pagamento: qui si prenota il costo, si chiama e si registra il consumo.
 * Chat con Anthropic o OpenAI secondo CHAT_PROVIDER, embedding sempre con OpenAI. Le chiavi non finiscono nei log.
 */
@Service
public class AiGateway {

    private static final Logger log = LoggerFactory.getLogger(AiGateway.class);
    /** Stima per eccesso dei token di un testo italiano (il conteggio reale arriva a fine chiamata). */
    private static final int CHARS_PER_TOKEN = 2;
    private static final int IMAGE_TOKENS = 6000;

    public record Image(byte[] data, String mime) {
    }

    /** role: user oppure assistant. */
    public record Msg(String role, String text, Image image) {
        public static Msg user(String text) {
            return new Msg("user", text, null);
        }
    }

    private final AppProperties.Ai ai;
    private final LimitService limits;
    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();

    public AiGateway(AppProperties props, LimitService limits) {
        this.ai = props.ai();
        this.limits = limits;
    }

    public void requireChat() {
        if (!ai.hasChatKey()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Manca la chiave " + (ai.anthropicChat() ? "Anthropic" : "OpenAI")
                    + ": aggiungila nella cartella secrets e riavvia.");
        }
    }

    public boolean canEmbed() {
        return ai.hasOpenaiKey();
    }

    /** Testo completo. Se onDelta non e' nullo riceve i pezzi man mano che arrivano. */
    public String chat(UUID request, String kind, String system, List<Msg> messages, int maxOutput, Consumer<String> onDelta) {
        requireChat();
        int chars = system.length();
        int images = 0;
        for (Msg m : messages) {
            chars += m.text().length();
            images += m.image() == null ? 0 : 1;
        }
        int maxInput = chars / CHARS_PER_TOKEN + images * IMAGE_TOKENS + 200;
        String provider = ai.chatProvider();
        var res = limits.reserve(request, kind, provider, ai.chatModel(), maxInput, maxOutput);
        int[] used = {-1, -1};
        StringBuilder text = new StringBuilder();
        boolean called = true;
        try {
            HttpRequest req = ai.anthropicChat() ? anthropic(system, messages, maxOutput) : openai(system, messages, maxOutput);
            HttpResponse<Stream<String>> r = http.send(req, HttpResponse.BodyHandlers.ofLines());
            try (Stream<String> lines = r.body()) {
                if (r.statusCode() != 200) {
                    called = false;
                    throw refused(provider, r.statusCode(), String.join(" ", lines.limit(20).toList()));
                }
                for (String line : (Iterable<String>) lines::iterator) {
                    if (!line.startsWith("data:")) {
                        continue;
                    }
                    String data = line.substring(5).strip();
                    if (data.isEmpty() || data.equals("[DONE]")) {
                        continue;
                    }
                    String delta = ai.anthropicChat() ? readAnthropic(json.readTree(data), used) : readOpenai(json.readTree(data), used);
                    if (!delta.isEmpty()) {
                        text.append(delta);
                        if (onDelta != null) {
                            onDelta.accept(delta);
                        }
                    }
                }
            }
            return text.toString();
        } catch (ConnectException | HttpConnectTimeoutException e) {
            called = false;      // mai arrivata al fornitore: nessun costo
            throw unreachable(provider);
        } catch (IOException e) {
            log.warn("Chiamata a {} interrotta: {}", provider, e.toString());
            throw unreachable(provider);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw unreachable(provider);
        } finally {
            // Se il fornitore non ha comunicato i token (interruzione a meta') vale la stima per eccesso.
            limits.settle(res, !called ? 0 : used[0] >= 0 ? used[0] : maxInput,
                    !called ? 0 : used[1] >= 0 ? used[1] : Math.min(maxOutput, text.length() / 2 + 1));
        }
    }

    public List<float[]> embed(UUID request, List<String> texts) {
        if (!canEmbed()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Manca la chiave OpenAI per la ricerca per significato.");
        }
        int maxInput = texts.stream().mapToInt(String::length).sum() / CHARS_PER_TOKEN + 50;
        var res = limits.reserve(request, "EMBEDDING", "openai", ai.embeddingModel(), maxInput, 0);
        int used = 0;
        try {
            HttpResponse<String> r = http.send(post(ai.openaiBaseUrl() + "/v1/embeddings", Map.of("model", ai.embeddingModel(), "input", texts))
                    .header("Authorization", "Bearer " + ai.openaiApiKey()).build(), HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() != 200) {
                throw refused("openai", r.statusCode(), r.body());
            }
            JsonNode body = json.readTree(r.body());
            used = body.path("usage").path("prompt_tokens").asInt(maxInput);
            float[][] out = new float[texts.size()][];
            for (JsonNode d : body.get("data")) {
                JsonNode v = d.get("embedding");
                float[] f = new float[v.size()];
                for (int i = 0; i < f.length; i++) {
                    f[i] = (float) v.get(i).asDouble();
                }
                out[d.get("index").asInt()] = f;
            }
            return List.of(out);
        } catch (IOException e) {
            throw unreachable("openai");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw unreachable("openai");
        } finally {
            limits.settle(res, used, 0);
        }
    }

    // --- formati dei due fornitori

    private HttpRequest anthropic(String system, List<Msg> messages, int maxOutput) {
        List<Object> list = new ArrayList<>();
        for (Msg m : messages) {
            Object content = m.image() == null ? m.text() : List.of(
                    Map.of("type", "image", "source", Map.of("type", "base64", "media_type", m.image().mime(), "data", base64(m.image()))),
                    Map.of("type", "text", "text", m.text()));
            list.add(Map.of("role", m.role(), "content", content));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", ai.anthropicModel());
        body.put("max_tokens", maxOutput);
        body.put("system", system);
        body.put("messages", list);
        body.put("stream", true);
        if ("disabled".equals(ai.anthropicThinking())) {
            body.put("thinking", Map.of("type", "disabled"));
        }
        return post(ai.anthropicBaseUrl() + "/v1/messages", body).header("x-api-key", ai.anthropicApiKey())
                .header("anthropic-version", "2023-06-01").build();
    }

    private HttpRequest openai(String system, List<Msg> messages, int maxOutput) {
        List<Object> list = new ArrayList<>();
        list.add(Map.of("role", "system", "content", system));
        for (Msg m : messages) {
            Object content = m.image() == null ? m.text() : List.of(Map.of("type", "text", "text", m.text()),
                    Map.of("type", "image_url", "image_url", Map.of("url", "data:" + m.image().mime() + ";base64," + base64(m.image()))));
            list.add(Map.of("role", m.role(), "content", content));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", ai.openaiModel());
        body.put("max_completion_tokens", maxOutput);
        if (ai.openaiReasoningEffort() != null && !ai.openaiReasoningEffort().isBlank()) {
            body.put("reasoning_effort", ai.openaiReasoningEffort());
        }
        body.put("messages", list);
        body.put("stream", true);
        body.put("stream_options", Map.of("include_usage", true));
        return post(ai.openaiBaseUrl() + "/v1/chat/completions", body).header("Authorization", "Bearer " + ai.openaiApiKey()).build();
    }

    private static String readAnthropic(JsonNode n, int[] used) {
        switch (n.path("type").asString("")) {
            case "message_start" -> {
                JsonNode u = n.path("message").path("usage");
                used[0] = u.path("input_tokens").asInt(0) + u.path("cache_read_input_tokens").asInt(0)
                        + u.path("cache_creation_input_tokens").asInt(0);
            }
            case "message_delta" -> used[1] = n.path("usage").path("output_tokens").asInt(used[1]);
            case "content_block_delta" -> {
                return n.path("delta").path("text").asString("");
            }
            case "error" -> throw refused("anthropic", 529, n.path("error").path("type").asString(""));
            default -> {
                // ping, inizio e fine dei blocchi: niente da mostrare
            }
        }
        return "";
    }

    private static String readOpenai(JsonNode n, int[] used) {
        JsonNode u = n.path("usage");
        if (u.isObject()) {
            used[0] = u.path("prompt_tokens").asInt(0);
            used[1] = u.path("completion_tokens").asInt(0);
        }
        JsonNode c = n.path("choices");
        return c.isArray() && !c.isEmpty() ? c.get(0).path("delta").path("content").asString("") : "";
    }

    private HttpRequest.Builder post(String url, Object body) {
        return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(2)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body), StandardCharsets.UTF_8));
    }

    private static String base64(Image i) {
        return Base64.getEncoder().encodeToString(i.data());
    }

    private static ApiException refused(String provider, int status, String detail) {
        log.warn("{} ha risposto {}: {}", provider, status, detail.length() > 400 ? detail.substring(0, 400) : detail);
        String name = provider.equals("openai") ? "OpenAI" : "Anthropic";
        String message = switch (status) {
            case 401, 403 -> name + " rifiuta la chiave: controlla il file in secrets e riavvia.";
            case 404 -> name + " non trova il modello configurato.";
            case 429 -> name + " segnala troppe richieste o credito esaurito. Riprova più tardi o controlla il credito.";
            default -> name + " non ha accettato la richiesta (errore " + status + "). Riprova tra poco.";
        };
        return new ApiException(HttpStatus.BAD_GATEWAY, message);
    }

    private static ApiException unreachable(String provider) {
        return new ApiException(HttpStatus.BAD_GATEWAY,
                (provider.equals("openai") ? "OpenAI" : "Anthropic") + " non risponde. Controlla la connessione e riprova.");
    }
}
