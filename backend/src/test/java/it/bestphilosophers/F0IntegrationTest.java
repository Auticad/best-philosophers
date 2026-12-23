package it.bestphilosophers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Prove su HTTP reale con PostgreSQL + pgvector: accesso, CSRF, blocco dei tentativi, stato, filosofi e schede (F0 e F1).
 * Database: BP_TEST_JDBC_URL (+ BP_TEST_DB_USER/PASSWORD) oppure un container pgvector con Testcontainers.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.bootstrap.admin-password=prova-admin-123", "app.ai.chat-provider=anthropic",
        "app.ai.anthropic-api-key=chiave-segreta-di-prova", "app.ai.openai-api-key=",
        "app.limits.weekly-max-eur=3", "app.limits.daily-max-requests=20"})
class F0IntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry r) {
        TestDatabase.register(r);
    }

    static final JsonMapper JSON = JsonMapper.builder().build();

    @LocalServerPort
    int port;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    it.bestphilosophers.content.ContentImporter importer;

    final CookieManager cookies = new CookieManager();
    final HttpClient http = HttpClient.newBuilder().cookieHandler(cookies).build();

    HttpResponse<String> get(String path) throws Exception {
        return http.send(HttpRequest.newBuilder(uri(path)).build(), HttpResponse.BodyHandlers.ofString());
    }

    HttpResponse<String> post(String path, String form, boolean csrf) throws Exception {
        var b = HttpRequest.newBuilder(uri(path)).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form));
        if (csrf) {
            get("/api/auth/me");
            cookies.getCookieStore().getCookies().stream().filter(c -> c.getName().equals("XSRF-TOKEN")).findFirst()
                    .ifPresent(c -> b.header("X-XSRF-TOKEN", c.getValue()));
        }
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    void login() throws Exception {
        assertThat(post("/api/auth/login", "username=admin&password=prova-admin-123", true).statusCode()).isEqualTo(200);
    }

    @Test
    void senzaAccessoNonSiLeggeNulla() throws Exception {
        assertThat(get("/api/status").statusCode()).isEqualTo(401);
        assertThat(get("/api/philosophers").statusCode()).isEqualTo(401);
        assertThat(get("/actuator/health").statusCode()).isEqualTo(200);
    }

    @Test
    void accessoSenzaTokenCsrfRifiutato() throws Exception {
        int stato = post("/api/auth/login", "username=admin&password=prova-admin-123", false).statusCode();
        assertThat(stato).isIn(401, 403);
        assertThat(get("/api/status").statusCode()).isEqualTo(401);
    }

    @Test
    void statoMostraConfigurazioneMaNonLeChiavi() throws Exception {
        login();
        String corpo = get("/api/status").body();
        assertThat(corpo).doesNotContain("chiave-segreta-di-prova");
        JsonNode s = JSON.readTree(corpo);
        assertThat(s.get("pgvector").asString()).isNotBlank();
        assertThat(s.get("chatProvider").asString()).isEqualTo("anthropic");
        assertThat(s.get("chatKey").asBoolean()).isTrue();
        assertThat(s.get("embeddingKey").asBoolean()).isFalse();
        assertThat(s.get("dailyMaxRequests").asInt()).isEqualTo(20);
        assertThat(s.get("weeklyMaxEur").asInt()).isEqualTo(3);
    }

    @Test
    void quarantadueFilosofiNoveProtetti() throws Exception {
        login();
        JsonNode l = JSON.readTree(get("/api/philosophers").body());
        assertThat(l.size()).isEqualTo(42);
        assertThat(l.get(0).get("name").asString()).isEqualTo("Eraclito");
        int protetti = 0;
        for (JsonNode p : l) {
            protetti += p.get("rightsProtected").asBoolean() ? 1 : 0;
        }
        assertThat(protetti).isEqualTo(9);
    }

    @Test
    void passwordSalvataComeHash() {
        String hash = jdbc.sql("SELECT password_hash FROM app_user WHERE username = 'admin'").query(String.class).single();
        assertThat(hash).startsWith("{bcrypt}").doesNotContain("prova-admin-123");
    }

    @Test
    void dopoCinqueErroriLAccessoSiBlocca() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(post("/api/auth/login", "username=estraneo&password=x", true).statusCode()).isEqualTo(401);
        }
        assertThat(post("/api/auth/login", "username=estraneo&password=x", true).statusCode()).isEqualTo(429);
    }

    @Test
    void uscitaChiudeLaSessione() throws Exception {
        login();
        assertThat(get("/api/status").statusCode()).isEqualTo(200);
        assertThat(post("/api/auth/logout", "", true).statusCode()).isEqualTo(204);
        assertThat(get("/api/status").statusCode()).isEqualTo(401);
    }

    @Test
    void schedePronteConFonti() throws Exception {
        login();
        int pronte = 0;
        for (JsonNode p : JSON.readTree(get("/api/philosophers").body())) {
            JsonNode d = JSON.readTree(get("/api/philosophers/" + p.get("slug").asString()).body());
            if (!p.get("ready").asBoolean()) {
                assertThat(d.get("card").isNull()).isTrue();
                continue;
            }
            pronte++;
            assertThat(d.get("cited").size()).isPositive();
            assertThat(d.get("card").get("works").size()).isEqualTo(3);
            assertThat(d.get("card").get("exercises").size()).isEqualTo(3);
            assertThat(d.get("card").get("excerpts").size()).isEqualTo(p.get("rightsProtected").asBoolean() ? 0 : 2);
        }
        assertThat(pronte).isEqualTo(42);
        assertThat(get("/api/philosophers/inesistente").statusCode()).isEqualTo(404);
    }

    @Test
    void ilDatabaseRifiutaEstrattiDiOpereProtette() {
        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO excerpt (philosopher_id, position, locus, lang, original, translation, translator, source_key)
                SELECT id, 1, 'x', 'x', 'x', 'x', 'x', 'sep-popper' FROM philosopher WHERE slug = 'popper'""").update())
                .hasMessageContaining("Opere protette");
    }

    @Test
    void reimportareNonCreaDoppioni() throws Exception {
        long prima = jdbc.sql("SELECT count(*) FROM section").query(Long.class).single();
        jdbc.sql("UPDATE philosopher SET content_hash = 'vecchio' WHERE slug = 'kant'").update();
        importer.run(null);
        assertThat(jdbc.sql("SELECT count(*) FROM section").query(Long.class).single()).isEqualTo(prima);
        assertThat(jdbc.sql("SELECT content_hash FROM philosopher WHERE slug = 'kant'").query(String.class).single()).hasSize(64);
    }

    @Test
    void esercizioDelGiornoStabileESenzaRisposta() throws Exception {
        login();
        String a = get("/api/exercises/today").body();
        JsonNode x = JSON.readTree(a);
        assertThat(x.get("slug").asString()).isNotBlank();
        assertThat(x.get("question").asString()).isNotBlank();
        assertThat(x.has("answer")).isFalse();
        assertThat(get("/api/exercises/today").body()).isEqualTo(a);
    }
}
