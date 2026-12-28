package bf.noodo.auth.api;

import bf.noodo.api.dto.TokenPair;
import bf.noodo.auth.service.AuthService;
import bf.noodo.auth.service.RefreshTokenService;
import bf.noodo.commun.securite.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints d'authentification et gestion de session (AUTH-01..04).
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    public record ChangerMotDePasseCmd(@NotBlank String motDePasseActuel,
                                       @NotBlank @Size(min = 12, max = 128) String nouveauMotDePasse) {}

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/inscription")
    public ResponseEntity<TokenPair> inscription(@Valid @RequestBody InscriptionCmd cmd, HttpServletRequest request) {
        AuthService.SessionOuverte s = authService.inscrire(cmd, request.getRemoteAddr(), request.getHeader("User-Agent"));
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.SET_COOKIE, s.refreshCookie().toString())
                .body(s.tokenPair());
    }

    @PostMapping("/connexion")
    public ResponseEntity<TokenPair> connexion(@Valid @RequestBody ConnexionCmd cmd, HttpServletRequest request) {
        AuthService.SessionOuverte s = authService.connecter(cmd, request.getRemoteAddr(), request.getHeader("User-Agent"));
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, s.refreshCookie().toString())
                .body(s.tokenPair());
    }

    @PostMapping("/rafraichir")
    public ResponseEntity<TokenPair> rafraichir(
            @CookieValue(name = RefreshTokenService.COOKIE_NAME, required = false) String refreshCookie,
            HttpServletRequest request) {
        AuthService.SessionOuverte s = authService.rafraichir(
                refreshCookie, request.getRemoteAddr(), request.getHeader("User-Agent"));
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, s.refreshCookie().toString())
                .body(s.tokenPair());
    }

    @PutMapping("/mot-de-passe")
    @PreAuthorize("hasAnyRole('PROPRIETAIRE','EMPLOYE')")
    public ResponseEntity<TokenPair> changerMotDePasse(
            @Valid @RequestBody ChangerMotDePasseCmd cmd, HttpServletRequest request) {
        AuthService.SessionOuverte session = authService.changerMotDePasse(
                cmd.motDePasseActuel(), cmd.nouveauMotDePasse(),
                request.getRemoteAddr(), request.getHeader("User-Agent"));
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, session.refreshCookie().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(session.tokenPair());
    }

    @PostMapping("/deconnexion")
    @PreAuthorize("hasAnyRole('PROPRIETAIRE','EMPLOYE','ADMIN','SUPPORT')")
    public ResponseEntity<Void> deconnexion(
            @CookieValue(name = RefreshTokenService.COOKIE_NAME, required = false) String refreshCookie,
            HttpServletRequest request) {
        CurrentUser user = CurrentUser.orNull();
        ResponseCookie clear = authService.deconnecter(
                refreshCookie, user != null ? user.id() : null, request.getRemoteAddr(), request.getHeader("User-Agent"));
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, clear.toString()).build();
    }
}
