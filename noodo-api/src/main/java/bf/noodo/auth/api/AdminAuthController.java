package bf.noodo.auth.api;

import bf.noodo.auth.service.AdminAuthService;
import bf.noodo.api.dto.TokenPair;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controleur REST d'authentification du back-office (/api/v1/admin/auth).
 * Role : expose la connexion administrateur (telephone + mot de passe + code TOTP) et le changement de mot de passe.
 * Utilite : ouvre une session administrateur avec MFA obligatoire et duree de vie limitee.
 * Proprietes utilisees :
 * - adminAuthService (AdminAuthService)
 */
@RestController
@RequestMapping("/api/v1/admin/auth")
public class AdminAuthController {

    /**
     * Commande de changement de mot de passe (mot de passe actuel et nouveau mot de passe).
     * Proprietes utilisees :
     * - motDePasseActuel (String) : mot de passe actuel pour verification
     * - nouveauMotDePasse (String) : nouveau mot de passe choisi
     */
    public record ChangerMotDePasseCmd(@NotBlank String motDePasseActuel,
                                       @NotBlank @Size(min = 12, max = 128) String nouveauMotDePasse) {}

    private final AdminAuthService adminAuthService;

    public AdminAuthController(AdminAuthService adminAuthService) {
        this.adminAuthService = adminAuthService;
    }

    @PostMapping("/connexion")
    public ResponseEntity<TokenPair> connexion(@Valid @RequestBody AdminConnexionCmd cmd,
                                                HttpServletRequest request) {
        AdminAuthService.SessionOuverte session = adminAuthService.connecter(
                cmd, request.getRemoteAddr(), request.getHeader("User-Agent"));
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, session.refreshCookie().toString())
                .body(session.tokenPair());
    }

    @PutMapping("/mot-de-passe")
    @PreAuthorize("hasAnyRole('ADMIN','SUPPORT')")
    public ResponseEntity<Void> changerMotDePasse(@Valid @RequestBody ChangerMotDePasseCmd cmd,
                                                   HttpServletRequest request) {
        adminAuthService.changerMotDePasse(cmd.motDePasseActuel(), cmd.nouveauMotDePasse(),
                request.getRemoteAddr(), request.getHeader("User-Agent"));
        return ResponseEntity.noContent().build();
    }
}
