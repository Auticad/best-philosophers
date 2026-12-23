package it.bestphilosophers;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** Un solo database per tutte le prove: quello di BP_TEST_JDBC_URL oppure un container pgvector. */
final class TestDatabase {

    private static PostgreSQLContainer container;

    private TestDatabase() {
    }

    static synchronized void register(DynamicPropertyRegistry r) {
        String url = System.getenv("BP_TEST_JDBC_URL");
        if (url != null && !url.isBlank()) {
            r.add("spring.datasource.url", () -> url);
            r.add("spring.datasource.username", () -> System.getenv().getOrDefault("BP_TEST_DB_USER", "postgres"));
            r.add("spring.datasource.password", () -> System.getenv().getOrDefault("BP_TEST_DB_PASSWORD", "postgres"));
            return;
        }
        if (container == null) {
            container = new PostgreSQLContainer(DockerImageName.parse("pgvector/pgvector:pg17").asCompatibleSubstituteFor("postgres"));
            container.start();
        }
        r.add("spring.datasource.url", container::getJdbcUrl);
        r.add("spring.datasource.username", container::getUsername);
        r.add("spring.datasource.password", container::getPassword);
    }
}
