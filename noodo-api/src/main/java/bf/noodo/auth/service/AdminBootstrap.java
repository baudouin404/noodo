package bf.noodo.auth.service;

import bf.noodo.auth.depot.UtilisateurRepository;
import bf.noodo.auth.domaine.UtilisateurEntity;
import com.github.f4b6a3.uuid.UuidCreator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Initialiseur execute au demarrage (ApplicationRunner).
 * Role : cree le premier compte ADMIN a partir des variables noodo.bootstrap.admin.* si aucun ADMIN/SUPPORT n'existe,
 * en chiffrant le secret TOTP et en validant le format du telephone, du mot de passe et du secret.
 * Utilite : amorce une installation neuve sans jamais journaliser les identifiants.
 * Proprietes utilisees :
 * - utilisateurs (UtilisateurRepository)
 * - passwordEncoder (PasswordEncoder)
 * - secretCryptor (MfaSecretCryptor)
 * - telephone (String) : numero de telephone
 * - motDePasse (String) : mot de passe
 * - secretTotp (String)
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger LOGGER = LoggerFactory.getLogger(AdminBootstrap.class);
    private static final Pattern TELEPHONE = Pattern.compile("\\+226[0-9]{8}");
    private static final Pattern SECRET_TOTP = Pattern.compile("[A-Z2-7]{26,64}");
    private final UtilisateurRepository utilisateurs;
    private final PasswordEncoder passwordEncoder;
    private final MfaSecretCryptor secretCryptor;
    private final String telephone;
    private final String motDePasse;
    private final String secretTotp;

    public AdminBootstrap(UtilisateurRepository utilisateurs,
                          PasswordEncoder passwordEncoder,
                          MfaSecretCryptor secretCryptor,
                          @Value("${noodo.bootstrap.admin.telephone:}") String telephone,
                          @Value("${noodo.bootstrap.admin.password:}") String motDePasse,
                          @Value("${noodo.bootstrap.admin.totp-secret:}") String secretTotp) {
        this.utilisateurs = utilisateurs;
        this.passwordEncoder = passwordEncoder;
        this.secretCryptor = secretCryptor;
        this.telephone = telephone;
        this.motDePasse = motDePasse;
        this.secretTotp = secretTotp;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        // Idempotent : ne fait rien des qu'un ADMIN ou SUPPORT existe deja (redemarrages normaux).
        if (utilisateurs.countByRoleIn(List.of("ADMIN", "SUPPORT")) > 0) {
            return;
        }
        if (telephone.isBlank() && motDePasse.isBlank() && secretTotp.isBlank()) {
            LOGGER.warn("No administrator exists; bootstrap credentials are not configured.");
            return;
        }
        // Validation stricte : telephone burkinabe +226XXXXXXXX, mot de passe >= 20 caracteres, secret TOTP Base32.
        if (!TELEPHONE.matcher(telephone).matches()
                || motDePasse.length() < 20
                || !SECRET_TOTP.matcher(secretTotp).matches()) {
            throw new IllegalStateException("Bootstrap admin credentials are incomplete or invalid.");
        }
        if (utilisateurs.findByTelephone(telephone).isPresent()) {
            throw new IllegalStateException("The bootstrap telephone is already assigned to a non-admin account.");
        }
        utilisateurs.saveAndFlush(UtilisateurEntity.nouvelAdministrateur(
                UuidCreator.getTimeOrderedEpoch(),
                "Super administrateur NOODO",
                telephone,
                passwordEncoder.encode(motDePasse),
                secretCryptor.chiffrer(secretTotp),
                Instant.now()));
        // Aucun identifiant n'est journalise ; le secret TOTP est chiffre avant stockage.
        LOGGER.info("The first NOODO administrator account was created; credentials were not logged.");
    }
}
