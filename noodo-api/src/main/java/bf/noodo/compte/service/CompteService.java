package bf.noodo.compte.service;

import bf.noodo.api.dto.CompteDto;
import bf.noodo.api.dto.ConsentementDto;
import bf.noodo.api.dto.DroitsDto;
import bf.noodo.api.dto.EmployeDto;
import bf.noodo.api.dto.ProfilDto;
import bf.noodo.api.dto.ReglageCompteDto;
import bf.noodo.api.dto.UtilisateurDto;
import bf.noodo.auth.depot.UtilisateurRepository;
import bf.noodo.commun.audit.AuditService;
import bf.noodo.commun.erreur.CodeErreur;
import bf.noodo.commun.erreur.ConflitException;
import bf.noodo.commun.erreur.IntrouvableException;
import bf.noodo.commun.erreur.RegleMetierException;
import bf.noodo.commun.offre.OffreGuard;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.compte.api.ActivationEmployeCmd;
import bf.noodo.compte.api.CompteModificationCmd;
import bf.noodo.compte.api.EmployeCreationCmd;
import bf.noodo.compte.api.ProfilModificationCmd;
import bf.noodo.compte.api.ReglageCompteModificationCmd;
import com.github.f4b6a3.uuid.UuidCreator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Service metier du profil, du compte et des employes.
 * Role : lit et modifie le profil, le compte et ses reglages, calcule les droits d'offre, gere les consentements
 * et cree/active les employes avec les controles de role et de quota.
 * Utilite : centralise les regles de gestion du compte et de ses utilisateurs.
 * Proprietes utilisees :
 * - jdbc (JdbcTemplate)
 * - utilisateurs (UtilisateurRepository)
 * - passwordEncoder (PasswordEncoder)
 * - offreGuard (OffreGuard)
 * - auditService (AuditService)
 */
@Service
public class CompteService {

    private final JdbcTemplate jdbc;
    private final UtilisateurRepository utilisateurs;
    private final PasswordEncoder passwordEncoder;
    private final OffreGuard offreGuard;
    private final AuditService auditService;

    public CompteService(JdbcTemplate jdbc, UtilisateurRepository utilisateurs, PasswordEncoder passwordEncoder,
                         OffreGuard offreGuard, AuditService auditService) {
        this.jdbc = jdbc;
        this.utilisateurs = utilisateurs;
        this.passwordEncoder = passwordEncoder;
        this.offreGuard = offreGuard;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public ProfilDto lireProfil(CurrentUser user) {
        ProfilUtilisateur utilisateur = lireUtilisateur(user);
        CompteDto compte = lireCompte(user.compteId());
        return new ProfilDto(
                new UtilisateurDto(utilisateur.id(), utilisateur.nom(), utilisateur.telephone(), utilisateur.role(),
                        user.compteId(), utilisateur.mdpProvisoire()),
                compte,
                droits(compte.offre())
        );
    }

    @Transactional
    public ProfilDto modifierProfil(ProfilModificationCmd cmd, CurrentUser user) {
        ProfilUtilisateur courant = lireUtilisateur(user);
        boolean telephoneModifie = !Objects.equals(courant.telephone(), cmd.telephone());
        if (telephoneModifie) {
            if (cmd.motDePasseActuel() == null
                    || !passwordEncoder.matches(cmd.motDePasseActuel(), courant.mdpHash())) {
                throw new RegleMetierException(CodeErreur.MDP_ACTUEL_INCORRECT);
            }
            boolean telephoneUtilise = Boolean.TRUE.equals(jdbc.queryForObject(
                    "SELECT EXISTS (SELECT 1 FROM utilisateur WHERE telephone = ? AND id <> ?)",
                    Boolean.class, cmd.telephone(), user.id()));
            if (telephoneUtilise) {
                throw new ConflitException(CodeErreur.TEL_DEJA_UTILISE);
            }
        }
        int misAJour = jdbc.update(
                "UPDATE utilisateur SET nom = ?, telephone = ? WHERE id = ? AND compte_id = ?",
                cmd.nom().trim(), cmd.telephone(), user.id(), user.compteId());
        if (misAJour != 1) {
            throw new IntrouvableException();
        }
        auditService.tracer("MODIFIER_PROFIL", "utilisateur", user.id(),
                Map.of("telephoneModifie", telephoneModifie), null);
        return lireProfil(user);
    }

    @Transactional(readOnly = true)
    public List<ConsentementDto> listerConsentements(CurrentUser user) {
        return jdbc.query(
                "SELECT type, accepte, version_texte, donne_le FROM consentement " +
                        "WHERE compte_id = ? AND utilisateur_id = ? AND accepte = true ORDER BY donne_le DESC",
                (rs, rowNum) -> new ConsentementDto(
                        rs.getString("type"), rs.getBoolean("accepte"), rs.getString("version_texte"),
                        rs.getTimestamp("donne_le").toInstant()),
                user.compteId(), user.id());
    }

    @Transactional
    public CompteDto modifierCompte(CompteModificationCmd cmd, CurrentUser user) {
        try {
            ZoneId.of(cmd.fuseau());
        } catch (DateTimeException e) {
            throw new RegleMetierException(CodeErreur.VALIDATION);
        }
        String nomCommerce = cmd.nomCommerce() == null || cmd.nomCommerce().isBlank()
                ? null : cmd.nomCommerce().trim();
        int misAJour = jdbc.update(
                "UPDATE compte SET nom_commerce = ?, activite = ?, fuseau = ? WHERE id = ?",
                nomCommerce, cmd.activite().trim(), cmd.fuseau(), user.compteId());
        if (misAJour != 1) {
            throw new IntrouvableException();
        }
        auditService.tracer("MODIFIER_COMPTE", "compte", user.compteId());
        return lireCompte(user.compteId());
    }

    @Transactional(readOnly = true)
    public ReglageCompteDto lireReglages(CurrentUser user) {
        return jdbc.query(
                "SELECT heure_rapport, rapport_actif, seuil_budget_defaut, alertes_retard_actives " +
                        "FROM reglage_compte WHERE compte_id = ?",
                (rs, rowNum) -> new ReglageCompteDto(
                        rs.getTime("heure_rapport").toLocalTime().toString(),
                        rs.getBoolean("rapport_actif"),
                        rs.getInt("seuil_budget_defaut"),
                        rs.getBoolean("alertes_retard_actives")),
                user.compteId()).stream().findFirst().orElseThrow(IntrouvableException::new);
    }

    @Transactional
    public ReglageCompteDto modifierReglages(ReglageCompteModificationCmd cmd, CurrentUser user) {
        int misAJour = jdbc.update(
                "UPDATE reglage_compte SET heure_rapport = ?::time, rapport_actif = ?, " +
                        "seuil_budget_defaut = ?, alertes_retard_actives = ? WHERE compte_id = ?",
                cmd.heureRapport(), cmd.rapportActif(), cmd.seuilBudgetDefaut(),
                cmd.alertesRetardActives(), user.compteId());
        if (misAJour != 1) {
            throw new IntrouvableException();
        }
        auditService.tracer("MODIFIER_REGLAGES_COMPTE", "compte", user.compteId());
        return lireReglages(user);
    }

    @Transactional(readOnly = true)
    public List<EmployeDto> listerEmployes(CurrentUser user) {
        return jdbc.query(
                "SELECT id, nom, telephone, actif, mdp_provisoire FROM utilisateur " +
                        "WHERE compte_id = ? AND role = 'EMPLOYE' ORDER BY cree_le DESC",
                (rs, rowNum) -> new EmployeDto(
                        rs.getObject("id", UUID.class), rs.getString("nom"), rs.getString("telephone"),
                        rs.getBoolean("actif"), rs.getBoolean("mdp_provisoire")),
                user.compteId());
    }

    @Transactional
    public EmployeDto creerEmploye(EmployeCreationCmd cmd, CurrentUser user) {
        verrouillerCompte(user.compteId());
        offreGuard.verifier(user.compteId(), "EMPLOYE");
        if (utilisateurs.findByTelephone(cmd.telephone()).isPresent()) {
            throw new ConflitException(CodeErreur.TEL_DEJA_UTILISE);
        }
        UUID id = UuidCreator.getTimeOrderedEpoch();
        jdbc.update(
                "INSERT INTO utilisateur (id, compte_id, role, nom, telephone, mdp_hash, mdp_provisoire, actif) " +
                        "VALUES (?, ?, 'EMPLOYE', ?, ?, ?, false, true)",
                id, user.compteId(), cmd.nom().trim(), cmd.telephone(), passwordEncoder.encode(cmd.motDePasse()));
        auditService.tracer("CREER_EMPLOYE", "utilisateur", id);
        return new EmployeDto(id, cmd.nom().trim(), cmd.telephone(), true, false);
    }

    @Transactional
    public EmployeDto definirActivation(UUID id, ActivationEmployeCmd cmd, CurrentUser user) {
        verrouillerCompte(user.compteId());
        List<Boolean> etats = jdbc.query(
                "SELECT actif FROM utilisateur WHERE id = ? AND compte_id = ? AND role = 'EMPLOYE'",
                (rs, rowNum) -> rs.getBoolean("actif"), id, user.compteId());
        boolean actifActuel = etats.stream().findFirst().orElseThrow(IntrouvableException::new);
        boolean actif = cmd.actif();
        if (!actifActuel && actif) {
            offreGuard.verifier(user.compteId(), "EMPLOYE");
        }
        if (actifActuel != actif) {
            jdbc.update("UPDATE utilisateur SET actif = ? WHERE id = ? AND compte_id = ? AND role = 'EMPLOYE'",
                    actif, id, user.compteId());
            auditService.tracer(actif ? "ACTIVER_EMPLOYE" : "DESACTIVER_EMPLOYE", "utilisateur", id);
        }
        EmployeDto employe = jdbc.query(
                "SELECT id, nom, telephone, actif, mdp_provisoire FROM utilisateur " +
                        "WHERE id = ? AND compte_id = ? AND role = 'EMPLOYE'",
                (rs, rowNum) -> new EmployeDto(
                        rs.getObject("id", UUID.class), rs.getString("nom"), rs.getString("telephone"),
                        rs.getBoolean("actif"), rs.getBoolean("mdp_provisoire")),
                id, user.compteId()).stream().findFirst().orElseThrow(IntrouvableException::new);
        return employe;
    }

    private void verrouillerCompte(UUID compteId) {
        jdbc.queryForObject("SELECT id FROM compte WHERE id = ? FOR UPDATE", UUID.class, compteId);
    }

    private ProfilUtilisateur lireUtilisateur(CurrentUser user) {
        return jdbc.query(
                "SELECT id, nom, telephone, role, mdp_hash, mdp_provisoire FROM utilisateur " +
                        "WHERE id = ? AND compte_id = ?",
                (rs, rowNum) -> new ProfilUtilisateur(
                        rs.getObject("id", UUID.class), rs.getString("nom"), rs.getString("telephone"),
                        rs.getString("role"), rs.getString("mdp_hash"), rs.getBoolean("mdp_provisoire")),
                user.id(), user.compteId()).stream().findFirst().orElseThrow(IntrouvableException::new);
    }

    private CompteDto lireCompte(UUID compteId) {
        return jdbc.query(
                "SELECT id, nom_commerce, activite, offre, fuseau FROM compte WHERE id = ?",
                (rs, rowNum) -> new CompteDto(
                        rs.getObject("id", UUID.class), rs.getString("nom_commerce"), rs.getString("activite"),
                        rs.getString("offre"), rs.getString("fuseau")),
                compteId).stream().findFirst().orElseThrow(IntrouvableException::new);
    }

    private DroitsDto droits(String offre) {
        return new DroitsDto(
                offreGuard.lireLimite(offre, "NOEUD"),
                offreGuard.lireLimite(offre, "TONTINE"),
                offreGuard.lireLimite(offre, "DEFI_SEMAINE"),
                offreGuard.lireLimite(offre, "TACHE"),
                autorise(offre, "BUDGET_PLAFOND"),
                autorise(offre, "EXPORT_EXCEL"),
                max(offre, "EMPLOYE"),
                autorise(offre, "RAPPORT_DETAILLE")
        );
    }

    private boolean autorise(String offre, String ressource) {
        Integer limite = offreGuard.lireLimite(offre, ressource);
        return limite == null || limite > 0;
    }

    private int max(String offre, String ressource) {
        Integer limite = offreGuard.lireLimite(offre, ressource);
        return limite != null ? limite : Integer.MAX_VALUE;
    }

    private record ProfilUtilisateur(UUID id, String nom, String telephone, String role, String mdpHash,
                                     boolean mdpProvisoire) {}
}
