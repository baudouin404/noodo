package bf.noodo.config;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * Classe de base des tests d'integration utilisant une base PostgreSQL dediee.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public abstract class BasePostgresIT {

    protected static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("noodo")
            .withUsername("noodo_owner")
            .withPassword("dev")
            .withCopyFileToContainer(
                    MountableFile.forHostPath("../ops/init_db.sql"),
                    "/opt/noodo/init_db.sql"
            )
            .withCopyFileToContainer(
                    MountableFile.forHostPath("../ops/docker-init-db.sh"),
                    "/docker-entrypoint-initdb.d/00_init.sh"
            );

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", () -> "noodo_app");
        registry.add("spring.datasource.password", () -> "dev");
        registry.add("spring.flyway.user", () -> "noodo_migration");
        registry.add("spring.flyway.password", () -> "dev");
    }
}
