package bf.noodo.commun.securite;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;

/**
 * Utilisateur courant issu du SecurityContext (id, compteId, role, version de session).
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - compteId (UUID) : identifiant du compte commercial
 * - role (String) : role de l'utilisateur
 * - sessionVersion (int)
 */
public record CurrentUser(UUID id, UUID compteId, String role, int sessionVersion) {

    public CurrentUser(UUID id, UUID compteId, String role) {
        this(id, compteId, role, 0);
    }

    public boolean estProprietaire() {
        return "PROPRIETAIRE".equals(role);
    }

    public boolean estEmployee() {
        return "EMPLOYE".equals(role);
    }

    public boolean estAdmin() {
        return "ADMIN".equals(role) || "SUPPORT".equals(role);
    }

    public static CurrentUser orNull() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof CurrentUser user) {
            return user;
        }
        return null;
    }
}
