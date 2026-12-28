package bf.noodo.commun.securite;

import bf.noodo.commun.erreur.CodeErreur;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Limitation de débit (D-16) : 10 req/min/IP pour l'authentification, 120 req/min/utilisatrice pour l'API.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    private static final int AUTH_LIMIT_PER_MIN = 10;
    private static final int API_LIMIT_PER_MIN = 120;
    private static final long WINDOW_MS = 60_000L;

    private final ObjectMapper objectMapper;
    private final Map<String, WindowCounter> counters = new ConcurrentHashMap<>();

    public RateLimitFilter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String uri = request.getRequestURI();
        if (!uri.startsWith("/api/")) {
            chain.doFilter(request, response);
            return;
        }
        // Deux quotas distincts : endpoints d'authentification (par IP) et API metier (par utilisatrice authentifiee).
        boolean isAuth = uri.startsWith("/api/v1/auth/") || uri.startsWith("/api/v1/admin/auth/");
        int limit = isAuth ? AUTH_LIMIT_PER_MIN : API_LIMIT_PER_MIN;
        String key = (isAuth ? "auth:" : "api:") + extractClientKey(request, isAuth);
        // Fenetre fixe de 60 s par cle (auth:ip ou api:u), compteur atomique partage entre threads.
        long now = System.currentTimeMillis();
        WindowCounter counter = counters.compute(key, (k, existing) ->
                (existing == null || now - existing.windowStart >= WINDOW_MS) ? new WindowCounter(now) : existing);

        if (counter.count.incrementAndGet() > limit) {
            // 429 avec Retry-After calcule sur le temps restant de la fenetre courante.
            int retryAfter = (int) Math.max(1L, (WINDOW_MS - (now - counter.windowStart)) / 1000L);
            HttpErrorWriter.write(response, objectMapper, CodeErreur.LIMITE_DEBIT, retryAfter);
            return;
        }
        purgeIfFull(now);
        chain.doFilter(request, response);
    }

    // Purge opportuniste pour borner la memoire si de nombreuses IP distinctes sont vues.
    private void purgeIfFull(long now) {
        if (counters.size() > 10_000) {
            counters.entrySet().removeIf(e -> now - e.getValue().windowStart >= WINDOW_MS);
        }
    }

    private String extractClientKey(HttpServletRequest request, boolean ipOnly) {
        if (!ipOnly) {
            CurrentUser current = CurrentUser.orNull();
            if (current != null) {
                return "u:" + current.id();
            }
        }
        // Derriere nginx/ALB, l'adresse reelle se trouve dans le premier element de X-Forwarded-For.
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return "ip:" + xff.split(",")[0].trim();
        }
        return "ip:" + request.getRemoteAddr();
    }

    private static final class WindowCounter {
        final long windowStart;
        final AtomicInteger count = new AtomicInteger(0);

        WindowCounter(long windowStart) {
            this.windowStart = windowStart;
        }
    }
}
