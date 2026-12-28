package bf.noodo.auth.service;

import bf.noodo.auth.depot.JetonRafraichissementRepository;
import bf.noodo.auth.domaine.JetonRafraichissementEntity;
import bf.noodo.commun.erreur.CodeErreur;
import bf.noodo.commun.erreur.NonAuthentifieException;
import bf.noodo.commun.idempotence.IdempotenceService;
import bf.noodo.commun.securite.NoodoProperties;
import bf.noodo.commun.temps.HorlogeMetier;
import com.github.f4b6a3.uuid.UuidCreator;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

/**
 * Gestion et rotation des jetons de rafraîchissement opaques (D-08, ALG-11).
 */
@Service
public class RefreshTokenService {

    public static final String COOKIE_NAME = "noodo_refresh";
    private static final SecureRandom RANDOM = new SecureRandom();

    public record JetonEmis(String valeurBrute, ResponseCookie cookie, UUID familleId) {}

    public record JetonRotate(UUID utilisateurId, JetonEmis nouveau) {}

    private final JetonRafraichissementRepository depot;
    private final NoodoProperties properties;
    private final HorlogeMetier horloge;

    public RefreshTokenService(JetonRafraichissementRepository depot,
                               NoodoProperties properties,
                               HorlogeMetier horloge) {
        this.depot = depot;
        this.properties = properties;
        this.horloge = horloge;
    }

    @Transactional
    public JetonEmis emettre(UUID utilisateurId, UUID familleId, String agent) {
        Instant maintenant = horloge.maintenantUtc();
        // 32 octets aleatoires encodes Base64 URL ; seul le SHA-256 est stocke en base (la valeur brute ne vit que dans le cookie).
        String brut = genererValeurOpaque();
        String hash = IdempotenceService.sha256(brut);
        Instant expireLe = maintenant.plus(properties.jwt().refreshTtl());
        String appareil = agent != null && agent.length() > 120 ? agent.substring(0, 120) : agent;
        depot.save(JetonRafraichissementEntity.creer(
                UuidCreator.getTimeOrderedEpoch(), utilisateurId, familleId, hash, appareil, expireLe, maintenant));
        return new JetonEmis(brut, construireCookie(brut, properties.jwt().refreshTtl().getSeconds()), familleId);
    }

    @Transactional(noRollbackFor = NonAuthentifieException.class)
    public JetonRotate rotation(String valeurCookie, String agent) {
        if (valeurCookie == null || valeurCookie.isBlank()) {
            throw new NonAuthentifieException(CodeErreur.JETON_INVALIDE);
        }
        Instant maintenant = horloge.maintenantUtc();
        JetonRafraichissementEntity existant = depot.findByHash(IdempotenceService.sha256(valeurCookie))
                .orElseThrow(() -> new NonAuthentifieException(CodeErreur.JETON_INVALIDE));
        if (existant.getExpireLe().isBefore(maintenant)) {
            throw new NonAuthentifieException(CodeErreur.JETON_INVALIDE);
        }
        // Reutilisation d'un jeton deja tourne : vol probable, toute la famille de jetons est revoquee (ALG-11).
        if (existant.getRevoqueLe() != null) {
            depot.revoquerFamille(existant.getFamilleId(), maintenant);
            throw new NonAuthentifieException(CodeErreur.JETON_REUTILISE);
        }
        // Rotation : emet un nouveau jeton dans la meme famille et revoque immediatement l'ancien.
        JetonEmis nouveau = emettre(existant.getUtilisateurId(), existant.getFamilleId(), agent);
        existant.revoquer(maintenant, null);
        depot.save(existant);
        return new JetonRotate(existant.getUtilisateurId(), nouveau);
    }

    @Transactional
    public void revoquer(String valeurCookie) {
        if (valeurCookie == null || valeurCookie.isBlank()) {
            return;
        }
        depot.findByHash(IdempotenceService.sha256(valeurCookie)).ifPresent(j -> {
            j.revoquer(horloge.maintenantUtc(), null);
            depot.save(j);
        });
    }

    public ResponseCookie cookieSuppression() {
        return construireCookie("", 0);
    }

    // Cookie de rafraichissement inaccessible au JavaScript (HttpOnly), SameSite=Strict et limite au chemin /api/v1/auth.
    private ResponseCookie construireCookie(String valeur, long maxAgeS) {
        return ResponseCookie.from(COOKIE_NAME, valeur)
                .httpOnly(true)
                .secure(properties.jwt().cookieSecure())
                .sameSite("Strict")
                .path("/api/v1/auth")
                .maxAge(maxAgeS)
                .build();
    }

    private static String genererValeurOpaque() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
