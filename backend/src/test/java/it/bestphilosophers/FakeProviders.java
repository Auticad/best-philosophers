package it.bestphilosophers;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Finti Anthropic e OpenAI su HTTP vero: le prove controllano anche la forma esatta delle richieste. Nessuna rete, nessun costo. */
final class FakeProviders {

    static final JsonMapper JSON = JsonMapper.builder().build();

    final List<JsonNode> chats = new CopyOnWriteArrayList<>();
    final List<JsonNode> embeddings = new CopyOnWriteArrayList<>();
    final HttpServer server;
    volatile String gate = "{\"esito\":\"ok\",\"ricerca\":\"imperativo categorico di Kant\",\"inglese\":\"Kant categorical imperative\"}";
    volatile Function<JsonNode, String> reply = q -> "TITOLO: Prova\n## In breve\nLa regola deve valere per tutti [1]. Citazione inventata [99].";

    FakeProviders() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/v1/messages", x -> {
            JsonNode q = JSON.readTree(x.getRequestBody().readAllBytes());
            chats.add(q);
            StringBuilder sse = new StringBuilder("event: message_start\ndata: {\"type\":\"message_start\",\"message\":{\"usage\":{\"input_tokens\":1000,\"output_tokens\":1}}}\n\n");
            for (String part : parts(text(q, q.path("system").asString("")))) {
                sse.append("event: content_block_delta\ndata: ").append(JSON.writeValueAsString(Map.of("type", "content_block_delta", "index", 0,
                        "delta", Map.of("type", "text_delta", "text", part)))).append("\n\n");
            }
            sse.append("event: message_delta\ndata: {\"type\":\"message_delta\",\"usage\":{\"output_tokens\":200}}\n\nevent: message_stop\ndata: {\"type\":\"message_stop\"}\n\n");
            send(x, sse.toString(), "text/event-stream");
        });
        server.createContext("/v1/chat/completions", x -> {
            JsonNode q = JSON.readTree(x.getRequestBody().readAllBytes());
            chats.add(q);
            StringBuilder sse = new StringBuilder();
            for (String part : parts(text(q, q.path("messages").path(0).path("content").asString("")))) {
                sse.append("data: ").append(JSON.writeValueAsString(Map.of("choices", List.of(Map.of("delta", Map.of("content", part)))))).append("\n\n");
            }
            sse.append("data: {\"choices\":[],\"usage\":{\"prompt_tokens\":500,\"completion_tokens\":100}}\n\ndata: [DONE]\n\n");
            send(x, sse.toString(), "text/event-stream");
        });
        server.createContext("/v1/embeddings", x -> {
            JsonNode q = JSON.readTree(x.getRequestBody().readAllBytes());
            embeddings.add(q);
            List<Object> data = new ArrayList<>();
            int i = 0;
            for (JsonNode t : q.get("input")) {
                data.add(Map.of("index", i++, "embedding", vector(t.asString())));
            }
            send(x, JSON.writeValueAsString(Map.of("data", data, "usage", Map.of("prompt_tokens", 100 * i))), "application/json");
        });
        server.setExecutor(java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor());
        server.start();
    }

    String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    void reset() {
        chats.clear();
        embeddings.clear();
    }

    private String text(JsonNode q, String system) {
        return system.startsWith("Sei il controllo d'ingresso") ? gate : reply.apply(q);
    }

    private static List<String> parts(String s) {
        List<String> l = new ArrayList<>();
        for (int i = 0; i < s.length(); i += 7) {
            l.add(s.substring(i, Math.min(s.length(), i + 7)));
        }
        return l;
    }

    /** Vettore fatto di parole: somiglia per lessico, quanto basta per provare il percorso. */
    static float[] vector(String text) {
        float[] v = new float[1536];
        v[0] = 0.01f;
        for (String w : text.toLowerCase().split("[^\\p{L}]+")) {
            if (w.length() > 3) {
                v[1 + Math.floorMod(w.substring(0, Math.min(6, w.length())).hashCode(), 1535)] += 1;
            }
        }
        return v;
    }

    private static void send(HttpExchange x, String body, String type) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        x.getResponseHeaders().add("Content-Type", type);
        x.sendResponseHeaders(200, b.length);
        x.getResponseBody().write(b);
        x.close();
    }
}
