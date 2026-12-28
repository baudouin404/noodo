package bf.noodo.commun.securite;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import bf.noodo.commun.erreur.CodeErreur;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Valide le jeton Bearer ES256 et alimente SecurityContextHolder (5.1).
 */
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";
    private final JwtService jwtService;
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public JwtAuthFilter(JwtService jwtService, JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jwtService = jwtService;
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // Extraction du jeton depuis l'en-tete Authorization: Bearer <jwt>.
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            String token = header.substring(BEARER_PREFIX.length()).trim();
            var user = jwtService.verifier(token).orElse(null);
            if (user != null) {
                // Verification en base : version de session (revocation apres changement de mot de passe), activite et mot de passe provisoire.
                var account = jdbc.query("""
                        SELECT session_version, mdp_provisoire, actif
                        FROM utilisateur WHERE id=?
                        """, rs -> rs.next() ? new UserSession(
                        rs.getInt("session_version"), rs.getBoolean("mdp_provisoire"), rs.getBoolean("actif"))
                        : null, user.id());
                // Jeton obsolete ou compte desactive : on poursuit sans authentification, les endpoints proteges renverront 401.
                if (account == null || !account.actif() || account.sessionVersion() != user.sessionVersion()) {
                    chain.doFilter(request, response);
                    return;
                }
                // Mot de passe provisoire : seul le changement de mot de passe (ou la deconnexion) est autorise.
                if (account.mdpProvisoire() && !routeChangementMotDePasse(request, user.role())) {
                    HttpErrorWriter.write(response, objectMapper, CodeErreur.MDP_PROVISOIRE);
                    return;
                }
                var auth = new UsernamePasswordAuthenticationToken(
                        user,
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + user.role()))
                );
                // Le principal est directement CurrentUser ; l'autorite ROLE_<role> est utilisee par hasRole/@PreAuthorize.
                SecurityContextHolder.getContext().setAuthentication(auth);
                if (user.compteId() != null) {
                    MDC.put("compteId", user.compteId().toString());
                }
            }
        }
        chain.doFilter(request, response);
    }

    private static boolean routeChangementMotDePasse(HttpServletRequest request, String role) {
        String path = request.getRequestURI();
        if ("PUT".equals(request.getMethod())
                && "/api/v1/auth/mot-de-passe".equals(path)
                && !"ADMIN".equals(role) && !"SUPPORT".equals(role)) {
            return true;
        }
        if ("PUT".equals(request.getMethod())
                && "/api/v1/admin/auth/mot-de-passe".equals(path)
                && ("ADMIN".equals(role) || "SUPPORT".equals(role))) {
            return true;
        }
        return "POST".equals(request.getMethod()) && "/api/v1/auth/deconnexion".equals(path);
    }

    private record UserSession(int sessionVersion, boolean mdpProvisoire, boolean actif) {}
}
