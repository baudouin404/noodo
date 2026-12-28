package bf.noodo.compte.service;

import bf.noodo.api.dto.AbonnementDto;
import bf.noodo.api.dto.DemandeDonneesDto;
import bf.noodo.commun.audit.AuditService;
import bf.noodo.commun.erreur.CodeErreur;
import bf.noodo.commun.erreur.RegleMetierException;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.commun.temps.HorlogeMetier;
import com.github.f4b6a3.uuid.UuidCreator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

/**
 * Service metier des demandes reglementaires et commerciales du compte.
 * Role : cree et suit les demandes de donnees (export/suppression) et les demandes d'abonnement PREMIUM,
 * avec verification du role proprietaire.
 * Utilite : assurer la tracabilite et les echeances RGPD ainsi que le circuit de validation premium.
 * Proprietes utilisees :
 * - jdbc (JdbcTemplate)
 * - audit (AuditService)
 * - horloge (HorlogeMetier)
 */
@Service
public class CompteWorkflowService {

    private static final ZoneId ZONE_METIER = ZoneId.of("Africa/Ouagadougou");
    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final HorlogeMetier horloge;

    public CompteWorkflowService(JdbcTemplate jdbc, AuditService audit, HorlogeMetier horloge) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.horloge = horloge;
    }

    @Transactional(readOnly = true)
    public List<DemandeDonneesDto> demandesDonnees(CurrentUser user) {
        verifierProprietaire(user);
        return jdbc.query("""
                SELECT id,type,statut,echeance,cree_le,motif_traitement
                FROM demande_donnees
                WHERE compte_id=? ORDER BY cree_le DESC LIMIT 50
                """, (rs, row) -> new DemandeDonneesDto(
                rs.getObject("id", UUID.class), rs.getString("type"), rs.getString("statut"),
                rs.getObject("echeance", LocalDate.class), rs.getTimestamp("cree_le").toInstant(),
                rs.getString("motif_traitement")), user.compteId());
    }

    @Transactional
    public DemandeDonneesDto demanderSuppression(CurrentUser user) {
        verifierProprietaire(user);
        String statutCompte = jdbc.query("""
                SELECT statut FROM compte WHERE id=? FOR UPDATE
                """, rs -> rs.next() ? rs.getString("statut") : null, user.compteId());
        Boolean enCours = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM demande_donnees
                    WHERE compte_id=? AND type='SUPPRESSION'
                      AND statut IN ('RECUE','EN_RETRACTATION','EN_COURS')
                )
                """, Boolean.class, user.compteId());
        if (Boolean.TRUE.equals(enCours)) {
            throw new RegleMetierException(CodeErreur.DEMANDE_EXISTANTE);
        }
        if (!"ACTIF".equals(statutCompte)) {
            throw new RegleMetierException(CodeErreur.COMPTE_SUSPENDU);
        }
        UUID id = UuidCreator.getTimeOrderedEpoch();
        LocalDate creeLe = LocalDate.ofInstant(horloge.maintenantUtc(), ZONE_METIER);
        jdbc.update("""
                INSERT INTO demande_donnees (id,compte_id,type,statut,echeance)
                VALUES (?,?,'SUPPRESSION','RECUE',?)
                """, id, user.compteId(), creeLe.plusDays(30));
        jdbc.update("UPDATE compte SET statut='SUPPRESSION_DEMANDEE' WHERE id=?", user.compteId());
        audit.tracer("DEMANDE_SUPPRESSION_CREEE", "DEMANDE_DONNEES", id);
        return jdbc.queryForObject("""
                SELECT id,type,statut,echeance,cree_le,motif_traitement
                FROM demande_donnees WHERE id=?
                """, (rs, row) -> new DemandeDonneesDto(
                rs.getObject("id", UUID.class), rs.getString("type"), rs.getString("statut"),
                rs.getObject("echeance", LocalDate.class), rs.getTimestamp("cree_le").toInstant(),
                rs.getString("motif_traitement")), id);
    }

    @Transactional
    public void annulerDemandeSuppression(UUID id, CurrentUser user) {
        verifierProprietaire(user);
        int changes = jdbc.update("""
                UPDATE demande_donnees SET statut='ANNULEE'
                WHERE id=? AND compte_id=? AND type='SUPPRESSION'
                  AND statut IN ('RECUE','EN_RETRACTATION')
                """, id, user.compteId());
        if (changes != 1) {
            throw new RegleMetierException(CodeErreur.DEMANDE_NON_ANNULABLE);
        }
        jdbc.update("UPDATE compte SET statut='ACTIF' WHERE id=? AND statut='SUPPRESSION_DEMANDEE'",
                user.compteId());
        audit.tracer("DEMANDE_SUPPRESSION_ANNULEE", "DEMANDE_DONNEES", id);
    }

    @Transactional(readOnly = true)
    public List<AbonnementDto> abonnements(CurrentUser user) {
        verifierProprietaire(user);
        return jdbc.query("""
                SELECT id,statut,debut,fin,prix_fcfa,motif_refus,cree_le
                FROM abonnement WHERE compte_id=? ORDER BY cree_le DESC LIMIT 20
                """, (rs, row) -> new AbonnementDto(
                rs.getObject("id", UUID.class), rs.getString("statut"),
                rs.getTimestamp("debut") == null ? null : rs.getTimestamp("debut").toInstant(),
                rs.getTimestamp("fin") == null ? null : rs.getTimestamp("fin").toInstant(),
                rs.getInt("prix_fcfa"), rs.getString("motif_refus"),
                rs.getTimestamp("cree_le").toInstant()), user.compteId());
    }

    @Transactional
    public AbonnementDto demanderPremium(CurrentUser user) {
        verifierProprietaire(user);
        String statutCompte = jdbc.query("""
                SELECT statut FROM compte WHERE id=? FOR UPDATE
                """, rs -> rs.next() ? rs.getString("statut") : null, user.compteId());
        if (!"ACTIF".equals(statutCompte)) {
            throw new RegleMetierException(CodeErreur.COMPTE_SUSPENDU);
        }
        Instant maintenant = horloge.maintenantUtc();
        Boolean abonnementActif = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM abonnement
                    WHERE compte_id=? AND statut='ACTIF' AND fin>?
                )
                """, Boolean.class, user.compteId(), java.sql.Timestamp.from(maintenant));
        if (Boolean.TRUE.equals(abonnementActif)) {
            throw new RegleMetierException(CodeErreur.DEJA_PREMIUM);
        }
        Boolean enAttente = jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM abonnement WHERE compte_id=? AND statut='EN_ATTENTE')
                """, Boolean.class, user.compteId());
        if (Boolean.TRUE.equals(enAttente)) {
            throw new RegleMetierException(CodeErreur.DEMANDE_EXISTANTE);
        }
        jdbc.update("UPDATE compte SET offre='GRATUIT' WHERE id=? AND offre='PREMIUM'",
                user.compteId());
        UUID id = UuidCreator.getTimeOrderedEpoch();
        jdbc.update("""
                INSERT INTO abonnement (id,compte_id,statut,prix_fcfa)
                VALUES (?,?,'EN_ATTENTE',1000)
                """, id, user.compteId());
        audit.tracer("DEMANDE_PREMIUM_CREEE", "ABONNEMENT", id);
        return jdbc.queryForObject("""
                SELECT id,statut,debut,fin,prix_fcfa,motif_refus,cree_le
                FROM abonnement WHERE id=?
                """, (rs, row) -> new AbonnementDto(
                rs.getObject("id", UUID.class), rs.getString("statut"),
                rs.getTimestamp("debut") == null ? null : rs.getTimestamp("debut").toInstant(),
                rs.getTimestamp("fin") == null ? null : rs.getTimestamp("fin").toInstant(),
                rs.getInt("prix_fcfa"), rs.getString("motif_refus"),
                rs.getTimestamp("cree_le").toInstant()), id);
    }

    private static void verifierProprietaire(CurrentUser user) {
        if (user == null || !user.estProprietaire() || user.compteId() == null) {
            throw new RegleMetierException(CodeErreur.INTERDIT);
        }
    }
}
