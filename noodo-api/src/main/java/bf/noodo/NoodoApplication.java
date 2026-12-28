package bf.noodo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Point d'entree de l'API Spring Boot NOODO.
 * Role : demarre le contexte applicatif, le scan des composants et la configuration externalisee.
 * Utilite : lanceur unique utilise en local, dans Docker et pour les tests d'integration.
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@EnableScheduling
@EnableCaching
@ConfigurationPropertiesScan
public class NoodoApplication {

    public static void main(String[] args) {
        SpringApplication.run(NoodoApplication.class, args);
    }
}
