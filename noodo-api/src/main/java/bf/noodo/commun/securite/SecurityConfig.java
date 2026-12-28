package bf.noodo.commun.securite;

import bf.noodo.commun.erreur.CodeErreur;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Configuration de sécurité Spring Security (5.8, 6.5, T-SEC-01..30).
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private static final String[] PUBLIC_ENDPOINTS = {
            "/api/v1/auth/inscription",
            "/api/v1/auth/connexion",
            "/api/v1/auth/rafraichir",
            "/api/v1/auth/mot-de-passe/reinitialiser",
            "/api/v1/admin/auth/connexion",
            "/actuator/health/**"
    };

    private static final String[] DEV_OPENAPI_ENDPOINTS = {
            "/api/v1/openapi.json",
            "/api/v1/openapi.json/**",
            "/swagger-ui.html",
            "/swagger-ui/**"
    };

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                            JwtService jwtService,
                                            JdbcTemplate jdbc,
                                            ObjectMapper objectMapper,
                                            NoodoProperties properties,
                                            Environment environment) throws Exception {
        boolean isDev = environment.acceptsProfiles(Profiles.of("dev"));
        return http
                // API stateless : pas de session serveur, authentification par Bearer + cookie refresh SameSite=Strict, CSRF desactive.
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                // Aucune HttpSession creee : chaque requete est authentifiee uniquement par son jeton.
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> configureAuthorization(a, properties, isDev))
                .exceptionHandling(ex -> configureExceptionHandling(ex, objectMapper, properties))
                // Filtre de correlation : genere/propage X-Request-Id dans le MDC et l'en-tete de reponse.
                .addFilterBefore(new RequestIdFilter(), UsernamePasswordAuthenticationFilter.class)
                // Filtre d'authentification : valide le jeton Bearer ES256 et alimente SecurityContextHolder.
                .addFilterBefore(new JwtAuthFilter(jwtService, jdbc, objectMapper), UsernamePasswordAuthenticationFilter.class)
                // Filtre de limitation de debit : 10 req/min/IP sur l'auth et 120 req/min/utilisatrice sur l'API.
                .addFilterBefore(new RateLimitFilter(objectMapper), UsernamePasswordAuthenticationFilter.class)
                .headers(h -> configureHeaders(h, isDev))
                .build();
    }

    private void configureAuthorization(
            org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry auth,
            NoodoProperties properties,
            boolean isDev) {
        // Endpoints ouverts sans jeton : inscription/connexion/refresh/reinitialisation, connexion admin et sondes de sante.
        auth.requestMatchers(PUBLIC_ENDPOINTS).permitAll();
        // Restriction stricte précédente (tous les autres endpoints, y compris OpenAPI/Swagger, exigeaient un jeton) :
        // .anyRequest().authenticated()
        // Exposition OpenAPI/Swagger uniquement lorsque le profil "dev" est actif (Phase 0 / 10.8.2) :
        if (isDev) {
            auth.requestMatchers(DEV_OPENAPI_ENDPOINTS).permitAll();
        }
        // Webhooks fournisseurs : refuses (403 FONCTIONNALITE_INACTIVE) sauf si noodo.paiements.actif=true.
        auth.requestMatchers("/api/v1/webhooks/**")
                .access((a, ctx) -> new AuthorizationDecision(properties.paiements().actif()))
                // Console d'administration : reservee aux roles ADMIN et SUPPORT.
                .requestMatchers("/api/v1/admin/**").hasAnyRole("ADMIN", "SUPPORT")
                .anyRequest().authenticated();
    }

    private void configureExceptionHandling(
            org.springframework.security.config.annotation.web.configurers.ExceptionHandlingConfigurer<HttpSecurity> ex,
            ObjectMapper objectMapper,
            NoodoProperties properties) {
        // Reponses d'erreur JSON uniformes (ErreurApi) au lieu des pages HTML par defaut de Spring Security.
        ex.authenticationEntryPoint((req, res, e) ->
                        HttpErrorWriter.write(res, objectMapper, CodeErreur.NON_AUTHENTIFIE))
                .accessDeniedHandler((req, res, e) -> {
                    CodeErreur code = req.getRequestURI().startsWith("/api/v1/webhooks/") && !properties.paiements().actif()
                            ? CodeErreur.FONCTIONNALITE_INACTIVE
                            : CodeErreur.INTERDIT;
                    HttpErrorWriter.write(res, objectMapper, code);
                });
    }

    private void configureHeaders(HeadersConfigurer<HttpSecurity> headers, boolean isDev) {
        // Restriction stricte précédente : default-src 'none'; frame-ancestors 'none'
        String csp = isDev
                ? "default-src 'self'; style-src 'self' 'unsafe-inline'; script-src 'self' 'unsafe-inline'; img-src 'self' data:; frame-ancestors 'none'"
                : "default-src 'none'; frame-ancestors 'none'";
        // En-tetes de securite : HSTS 1 an, CSP stricte (plus permissive en dev pour Swagger UI), Referrer-Policy no-referrer.
        headers.httpStrictTransportSecurity(x -> x.includeSubDomains(true).maxAgeInSeconds(31536000))
                .contentSecurityPolicy(c -> c.policyDirectives(csp))
                .referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER));
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(NoodoProperties properties) {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOrigins(properties.corsOrigins());
        cfg.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cfg.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key", "X-Request-Id"));
        cfg.setExposedHeaders(List.of("X-Request-Id", "Retry-After"));
        // withCredentials cote Angular : autorise l'envoi du cookie HttpOnly de refresh sur les requetes CORS.
        cfg.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cfg);
        return source;
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        // Argon2id : sel 16 octets, hash 32 octets, parallelisme 1, 19 Mio de memoire, 2 iterations (recommandations OWASP).
        return new Argon2PasswordEncoder(16, 32, 1, 19456, 2);
    }
}
