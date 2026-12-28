package bf.noodo.auth.service;

import bf.noodo.commun.parametre.ReglageGlobalService;
import bf.noodo.api.dto.TokenPair;
import bf.noodo.api.dto.UtilisateurDto;
import bf.noodo.auth.api.AdminConnexionCmd;
import bf.noodo.auth.depot.UtilisateurRepository;
import bf.noodo.auth.domaine.UtilisateurEntity;
import bf.noodo.commun.audit.AuditService;
import bf.noodo.commun.erreur.CodeErreur;
import bf.noodo.commun.erreur.NoodoException;
import bf.noodo.commun.erreur.NonAuthentifieException;
import bf.noodo.commun.erreur.RegleMetierException;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.commun.securite.JwtService;
import bf.noodo.commun.securite.NoodoProperties;
import bf.noodo.commun.temps.HorlogeMetier;
import com.github.f4b6a3.uuid.UuidCreator;
import org.springframework.http.ResponseCookie;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/**
 * Service d'authentification des administrateurs et du support.
 * Role : verifie le telephone, le mot de passe et le code TOTP, gere le changement de mot de passe
 * et expose l'indicateur motDePasseDefinitif utilise par les controleurs @PreAuthorize.
 * Utilite : impose le MFA et le changement du mot de passe provisoire avant toute operation d'administration.
 * Proprietes utilisees :
 * - utilisateurs (UtilisateurRepository)
 * - passwordEncoder (PasswordEncoder)
 * - secretCryptor (MfaSecretCryptor)
 * - totp (MfaTotpService)
 * - refreshTokens (RefreshTokenService)
 * - jwtService (JwtService)
 * - auditService (AuditService)
 * - horloge (HorlogeMetier)
 * - properties (NoodoProperties)
 * - reglagesGlobaux (ReglageGlobalService)
 * - fauxHash (String)
 */
@Service
public class AdminAuthService {

    /**
     * Commande/DTO interne SessionOuverte utilise par l'API.
     * Proprietes utilisees :
     * - tokenPair (TokenPair)
     * - refreshCookie (ResponseCookie)
     */
    public record SessionOuverte(TokenPair tokenPair, ResponseCookie refreshCookie) {}

    private final UtilisateurRepository utilisateurs;
    private final PasswordEncoder passwordEncoder;
    private final MfaSecretCryptor secretCryptor;
    private final MfaTotpService totp;
    private final RefreshTokenService refreshTokens;
    private final JwtService jwtService;
    private final AuditService auditService;
    private final HorlogeMetier horloge;
    private final NoodoProperties properties;
    private final ReglageGlobalService reglagesGlobaux;
    private final String fauxHash;

    public AdminAuthService(UtilisateurRepository utilisateurs,
                            PasswordEncoder passwordEncoder,
                            MfaSecretCryptor secretCryptor,
                            MfaTotpService totp,
                            RefreshTokenService refreshTokens,
                            JwtService jwtService,
                            AuditService auditService,
                            HorlogeMetier horloge,
                            NoodoProperties properties,
                            ReglageGlobalService reglagesGlobaux) {
        this.utilisateurs = utilisateurs;
        this.passwordEncoder = passwordEncoder;
        this.secretCryptor = secretCryptor;
        this.totp = totp;
        this.refreshTokens = refreshTokens;
        this.jwtService = jwtService;
        this.auditService = auditService;
        this.horloge = horloge;
        this.properties = properties;
        this.reglagesGlobaux = reglagesGlobaux;
        this.fauxHash = passwordEncoder.encode("noodo-dummy-constant-time");
    }

    @Transactional(noRollbackFor = NoodoException.class)
    public SessionOuverte connecter(AdminConnexionCmd cmd, String ip, String agent) {
        Instant maintenant = horloge.maintenantUtc();
        UtilisateurEntity user = utilisateurs.findByTelephone(cmd.telephone()).orElse(null);
        // Compte inconnu ou role non admin : hachage factice pour un temps de reponse constant.
        if (user == null || !user.getRole().equals("ADMIN") && !user.getRole().equals("SUPPORT")) {
            passwordEncoder.matches(cmd.motDePasse(), fauxHash);
            auditService.tracerSecurite(user != null ? user.getId() : null,
                    "CONNEXION_ECHEC", cmd.telephone(), ip, agent);
            throw new NonAuthentifieException(CodeErreur.IDENTIFIANTS_INVALIDES);
        }
        verifierCompteActif(user, maintenant);
        if (!passwordEncoder.matches(cmd.motDePasse(), user.getMdpHash())) {
            enregistrerEchec(user, maintenant, cmd.telephone(), ip, agent, "CONNEXION_ECHEC");
            throw new NonAuthentifieException(CodeErreur.IDENTIFIANTS_INVALIDES);
        }
        // Second facteur obligatoire : secret TOTP dechiffre puis code verifie a +/- 1 pas de 30 s.
        if (!user.isMfaActif() || user.getMfaSecret() == null
                || !totp.verifier(secretCryptor.dechiffrer(user.getMfaSecret()), cmd.codeMfa(), maintenant)) {
            enregistrerEchec(user, maintenant, cmd.telephone(), ip, agent, "MFA_ECHEC");
            throw new NonAuthentifieException(CodeErreur.MFA_INVALIDE);
        }
        user.enregistrerSucces(maintenant);
        utilisateurs.save(user);
        auditService.tracerSecurite(user.getId(), "CONNEXION_OK", cmd.telephone(), ip, agent);
        return ouvrirSession(user, agent);
    }

    // Utilise par @PreAuthorize sur les endpoints admin : le mot de passe provisoire doit etre change avant toute action.
    public boolean motDePasseDefinitif() {
        CurrentUser current = CurrentUser.orNull();
        return current != null && current.estAdmin()
                && utilisateurs.findById(current.id()).map(user -> !user.isMdpProvisoire()).orElse(false);
    }

    @Transactional
    public void changerMotDePasse(String motDePasseActuel, String nouveauMotDePasse, String ip, String agent) {
        CurrentUser current = CurrentUser.orNull();
        if (current == null || !current.estAdmin()) {
            throw new RegleMetierException(CodeErreur.INTERDIT);
        }
        UtilisateurEntity user = utilisateurs.findById(current.id())
                .orElseThrow(() -> new NonAuthentifieException(CodeErreur.JETON_INVALIDE));
        if (!passwordEncoder.matches(motDePasseActuel, user.getMdpHash())) {
            throw new RegleMetierException(CodeErreur.MDP_ACTUEL_INCORRECT);
        }
        if (passwordEncoder.matches(nouveauMotDePasse, user.getMdpHash())) {
            throw new RegleMetierException(CodeErreur.VALIDATION);
        }
        // Efface le drapeau mdp_provisoire : les operations d'administration deviennent alors autorisees.
        user.changerMotDePasse(passwordEncoder.encode(nouveauMotDePasse));
        utilisateurs.save(user);
        auditService.tracerSecurite(user.getId(), "MDP_CHANGE", user.getTelephone(), ip, agent);
    }

    private void verifierCompteActif(UtilisateurEntity user, Instant maintenant) {
        if (!user.isActif()) {
            throw new RegleMetierException(CodeErreur.COMPTE_SUSPENDU);
        }
        if (user.getBloqueJusqua() != null && user.getBloqueJusqua().isAfter(maintenant)) {
            int retryS = (int) Math.max(1, Duration.between(maintenant, user.getBloqueJusqua()).getSeconds());
            throw new NonAuthentifieException(CodeErreur.COMPTE_BLOQUE, retryS);
        }
    }

    private void enregistrerEchec(UtilisateurEntity user, Instant maintenant, String telephone,
                                  String ip, String agent, String evenement) {
        int echecsMax = reglagesGlobaux.entier("auth.echecs_max");
        long blocageMinutes = reglagesGlobaux.entier("auth.blocage_minutes");
        user.enregistrerEchec(maintenant, echecsMax, blocageMinutes);
        utilisateurs.save(user);
        String finalEvenement = user.getEchecsConsecutifs() >= echecsMax ? "COMPTE_BLOQUE" : evenement;
        auditService.tracerSecurite(user.getId(), finalEvenement, telephone, ip, agent);
    }

    private SessionOuverte ouvrirSession(UtilisateurEntity user, String agent) {
        String token = jwtService.emettreAccessToken(
                user.getId(), null, user.getRole(), user.getSessionVersion());
        RefreshTokenService.JetonEmis refresh = refreshTokens.emettre(
                user.getId(), UuidCreator.getTimeOrderedEpoch(), agent);
        int expiresIn = (int) properties.jwt().accessTtl().getSeconds();
        UtilisateurDto dto = new UtilisateurDto(
                user.getId(), user.getNom(), user.getTelephone(), user.getRole(), null, user.isMdpProvisoire());
        return new SessionOuverte(new TokenPair(token, expiresIn, dto), refresh.cookie());
    }
}
