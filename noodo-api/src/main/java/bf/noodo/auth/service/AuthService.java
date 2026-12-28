package bf.noodo.auth.service;

import bf.noodo.api.dto.TokenPair;
import bf.noodo.api.dto.UtilisateurDto;
import bf.noodo.commun.parametre.ReglageGlobalService;
import bf.noodo.auth.api.ConnexionCmd;
import bf.noodo.auth.api.InscriptionCmd;
import bf.noodo.auth.depot.UtilisateurRepository;
import bf.noodo.auth.domaine.UtilisateurEntity;
import bf.noodo.commun.audit.AuditService;
import bf.noodo.commun.erreur.CodeErreur;
import bf.noodo.commun.erreur.ConflitException;
import bf.noodo.commun.erreur.NoodoException;
import bf.noodo.commun.erreur.NonAuthentifieException;
import bf.noodo.commun.erreur.RegleMetierException;
import bf.noodo.commun.securite.JwtService;
import bf.noodo.commun.securite.NoodoProperties;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.commun.temps.HorlogeMetier;
import bf.noodo.compte.depot.CompteRepository;
import bf.noodo.compte.domaine.CompteEntity;
import com.github.f4b6a3.uuid.UuidCreator;
import org.springframework.http.ResponseCookie;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Authentification et cycle de vie des sessions utilisatrices (AUTH-01..04, ALG-10, ALG-11, RG-21).
 */
@Service
public class AuthService {

    public record SessionOuverte(TokenPair tokenPair, ResponseCookie refreshCookie) {}

    private final UtilisateurRepository utilisateurs;
    private final CompteRepository comptes;
    private final RefreshTokenService refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuditService auditService;
    private final HorlogeMetier horloge;
    private final NoodoProperties properties;
    private final JdbcTemplate jdbc;
    private final ReglageGlobalService reglagesGlobaux;
    private final String fauxHash;

    public AuthService(UtilisateurRepository utilisateurs,
                       CompteRepository comptes,
                       RefreshTokenService refreshTokens,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       AuditService auditService,
                       HorlogeMetier horloge,
                       NoodoProperties properties,
                       JdbcTemplate jdbc,
                       ReglageGlobalService reglagesGlobaux) {
        this.utilisateurs = utilisateurs;
        this.comptes = comptes;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.auditService = auditService;
        this.horloge = horloge;
        this.properties = properties;
        this.jdbc = jdbc;
        this.reglagesGlobaux = reglagesGlobaux;
        this.fauxHash = passwordEncoder.encode("noodo-dummy-constant-time");
    }

    /**
     * Crée un compte propriétaire, ses consentements, réglages et catégories système (AUTH-01, RG-29).
     */
    @Transactional
    public SessionOuverte inscrire(InscriptionCmd cmd, String ip, String agent) {
        verifierConsentementObligatoire(cmd);
        if (utilisateurs.findByTelephone(cmd.telephone()).isPresent()) {
            throw new ConflitException(CodeErreur.TEL_DEJA_UTILISE);
        }
        Instant maintenant = horloge.maintenantUtc();
        UUID compteId = UuidCreator.getTimeOrderedEpoch();
        UUID userId = UuidCreator.getTimeOrderedEpoch();
        comptes.saveAndFlush(CompteEntity.nouveauCompteUtilisatrice(compteId, cmd.nom(), cmd.activite(), maintenant));
        UtilisateurEntity user = utilisateurs.saveAndFlush(UtilisateurEntity.nouvelleProprietaire(
                userId, compteId, cmd.nom(), cmd.telephone(), passwordEncoder.encode(cmd.motDePasse()), maintenant));
        initialiserDonneesCompte(compteId, userId, cmd);
        auditService.tracerSecurite(userId, "CONNEXION_OK", cmd.telephone(), ip, agent);
        return ouvrirSession(user, agent);
    }

    /**
     * Authentifie une utilisatrice avec blocage après 5 échecs et émission du cookie refresh (AUTH-02, ALG-10).
     */
    // noRollbackFor : les echecs de connexion (compteur, audit, blocage) doivent etre persistes malgre l'exception.
    @Transactional(noRollbackFor = NoodoException.class)
    public SessionOuverte connecter(ConnexionCmd cmd, String ip, String agent) {
        Instant maintenant = horloge.maintenantUtc();
        UtilisateurEntity user = utilisateurs.findByTelephone(cmd.telephone()).orElse(null);
        if (user == null) {
            // Hachage factice pour conserver un temps de reponse constant et empecher l'enumeration des numeros.
            passwordEncoder.matches(cmd.motDePasse(), fauxHash);
            auditService.tracerSecurite(null, "CONNEXION_ECHEC", cmd.telephone(), ip, agent);
            throw new NonAuthentifieException(CodeErreur.IDENTIFIANTS_INVALIDES);
        }
        // Le back-office possede son propre endpoint /admin/auth : les comptes ADMIN/SUPPORT sont refuses ici.
        if (user.getRole().equals("ADMIN") || user.getRole().equals("SUPPORT")) {
            passwordEncoder.matches(cmd.motDePasse(), fauxHash);
            auditService.tracerSecurite(user.getId(), "CONNEXION_ECHEC", cmd.telephone(), ip, agent);
            throw new NonAuthentifieException(CodeErreur.IDENTIFIANTS_INVALIDES);
        }
        verifierCompteActif(user, maintenant);
        // Mot de passe invalide : incremente le compteur d'echecs et applique le blocage temporaire si le seuil est atteint.
        if (!passwordEncoder.matches(cmd.motDePasse(), user.getMdpHash())) {
            enregistrerEchec(user, maintenant, cmd.telephone(), ip, agent);
            throw new NonAuthentifieException(CodeErreur.IDENTIFIANTS_INVALIDES);
        }
        user.enregistrerSucces(maintenant);
        utilisateurs.save(user);
        auditService.tracerSecurite(user.getId(), "CONNEXION_OK", cmd.telephone(), ip, agent);
        return ouvrirSession(user, agent);
    }

    /**
     * Renouvelle le jeton d'accès avec rotation et détection de réutilisation (AUTH-03, ALG-11).
     */
    @Transactional(noRollbackFor = NonAuthentifieException.class)
    public SessionOuverte rafraichir(String valeurCookie, String ip, String agent) {
        RefreshTokenService.JetonRotate rotated = refreshTokens.rotation(valeurCookie, agent);
        UtilisateurEntity user = utilisateurs.findById(rotated.utilisateurId())
                .orElseThrow(() -> new NonAuthentifieException(CodeErreur.JETON_INVALIDE));
        verifierCompteActif(user, horloge.maintenantUtc());
        if ((user.getRole().equals("ADMIN") || user.getRole().equals("SUPPORT"))
                && (!user.isMfaActif() || user.getMfaSecret() == null)) {
            throw new NonAuthentifieException(CodeErreur.JETON_INVALIDE);
        }
        String token = jwtService.emettreAccessToken(
                user.getId(), user.getCompteId(), user.getRole(), user.getSessionVersion());
        int expiresIn = (int) properties.jwt().accessTtl().getSeconds();
        return new SessionOuverte(new TokenPair(token, expiresIn, toDto(user)), rotated.nouveau().cookie());
    }

    /**
     * Révoque le jeton de rafraîchissement courant et renvoie le cookie de suppression (AUTH-04).
     */
    @Transactional
    public ResponseCookie deconnecter(String valeurCookie, UUID utilisateurId, String ip, String agent) {
        refreshTokens.revoquer(valeurCookie);
        auditService.tracerSecurite(utilisateurId, "SESSION_REVOQUEE", null, ip, agent);
        return refreshTokens.cookieSuppression();
    }

    @Transactional
    public SessionOuverte changerMotDePasse(String motDePasseActuel, String nouveauMotDePasse,
                                             String ip, String agent) {
        CurrentUser current = CurrentUser.orNull();
        if (current == null || current.estAdmin()) {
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
        user.changerMotDePasse(passwordEncoder.encode(nouveauMotDePasse));
        // Invalide les jetons d'acces (session_version) puis revoque tous les refresh tokens de l'utilisateur.
        user.invaliderSessions();
        utilisateurs.save(user);
        jdbc.update("UPDATE jeton_rafraichissement SET revoque_le=COALESCE(revoque_le, ?) " +
                        "WHERE utilisateur_id=?",
                java.sql.Timestamp.from(horloge.maintenantUtc()), user.getId());
        auditService.tracerSecurite(user.getId(), "MDP_CHANGE", user.getTelephone(), ip, agent);
        return ouvrirSession(user, agent);
    }

    private void verifierConsentementObligatoire(InscriptionCmd cmd) {
        boolean ok = cmd.consentements().stream()
                .anyMatch(c -> "TRAITEMENT".equals(c.type()) && Boolean.TRUE.equals(c.accepte()));
        if (!ok) {
            throw new RegleMetierException(CodeErreur.CONSENTEMENT_REQUIS);
        }
    }

    private void initialiserDonneesCompte(UUID compteId, UUID userId, InscriptionCmd cmd) {
        // set_config(..., true) fixe noodo.compte_id pour la transaction courante afin que les politiques RLS autorisent les insertions.
        jdbc.queryForObject("SELECT set_config('noodo.compte_id', ?, true)", String.class, compteId.toString());
        for (InscriptionCmd.ConsentementCmd c : cmd.consentements()) {
            jdbc.update("INSERT INTO consentement (id, compte_id, utilisateur_id, type, accepte, version_texte) VALUES (?, ?, ?, ?, ?, ?)",
                    UuidCreator.getTimeOrderedEpoch(), compteId, userId, c.type(), c.accepte(), c.versionTexte());
        }
        jdbc.update("INSERT INTO reglage_compte (compte_id, heure_rapport, seuil_budget_defaut) VALUES (?, ?, ?)",
                compteId,
                java.sql.Time.valueOf(java.time.LocalTime.parse(reglagesGlobaux.valeur("rapport.heure_defaut"))),
                reglagesGlobaux.entier("budget.seuil_defaut"));
        creerCategoriesSysteme(compteId);
    }

    private void creerCategoriesSysteme(UUID compteId) {
        // Categories systeme minimales creees pour chaque nouveau compte (non supprimables par l'utilisatrice).
        jdbc.update("INSERT INTO categorie (id, compte_id, nom, type, systeme) VALUES (?, ?, ?, ?, true)",
                UuidCreator.getTimeOrderedEpoch(), compteId, "Règlements clients", "RECETTE");
        jdbc.update("INSERT INTO categorie (id, compte_id, nom, type, systeme) VALUES (?, ?, ?, ?, true)",
                UuidCreator.getTimeOrderedEpoch(), compteId, "Règlements fournisseurs", "DEPENSE");
        jdbc.update("INSERT INTO categorie (id, compte_id, nom, type, systeme) VALUES (?, ?, ?, ?, true)",
                UuidCreator.getTimeOrderedEpoch(), compteId, "Tontine", "DEPENSE");
    }

    private void verifierCompteActif(UtilisateurEntity user, Instant maintenant) {
        if (!user.isActif()) {
            throw new RegleMetierException(CodeErreur.COMPTE_SUSPENDU);
        }
        if (user.getCompteId() != null) {
            boolean suspendu = comptes.findById(user.getCompteId()).map(CompteEntity::estSuspendu).orElse(false);
            if (suspendu) {
                throw new RegleMetierException(CodeErreur.COMPTE_SUSPENDU);
            }
        }
        if (user.getBloqueJusqua() != null && user.getBloqueJusqua().isAfter(maintenant)) {
            int retryS = (int) Math.max(1, Duration.between(maintenant, user.getBloqueJusqua()).getSeconds());
            throw new NonAuthentifieException(CodeErreur.COMPTE_BLOQUE, retryS);
        }
    }

    private void enregistrerEchec(UtilisateurEntity user, Instant maintenant, String tel, String ip, String agent) {
        int echecsMax = reglagesGlobaux.entier("auth.echecs_max");
        long blocageMinutes = reglagesGlobaux.entier("auth.blocage_minutes");
        user.enregistrerEchec(maintenant, echecsMax, blocageMinutes);
        utilisateurs.save(user);
        String evt = user.getEchecsConsecutifs() >= echecsMax ? "COMPTE_BLOQUE" : "CONNEXION_ECHEC";
        auditService.tracerSecurite(user.getId(), evt, tel, ip, agent);
    }

    private SessionOuverte ouvrirSession(UtilisateurEntity user, String agent) {
        // Jeton d'acces court en memoire cote client + refresh token opaque stocke uniquement hache en base dans un cookie HttpOnly.
        String token = jwtService.emettreAccessToken(
                user.getId(), user.getCompteId(), user.getRole(), user.getSessionVersion());
        RefreshTokenService.JetonEmis refresh = refreshTokens.emettre(user.getId(), UuidCreator.getTimeOrderedEpoch(), agent);
        int expiresIn = (int) properties.jwt().accessTtl().getSeconds();
        return new SessionOuverte(new TokenPair(token, expiresIn, toDto(user)), refresh.cookie());
    }

    private static UtilisateurDto toDto(UtilisateurEntity u) {
        return new UtilisateurDto(u.getId(), u.getNom(), u.getTelephone(), u.getRole(), u.getCompteId(), u.isMdpProvisoire());
    }
}
