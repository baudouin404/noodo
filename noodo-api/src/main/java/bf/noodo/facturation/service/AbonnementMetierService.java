package bf.noodo.facturation.service;

import bf.noodo.api.dto.AbonnementMetierDto;
import bf.noodo.api.dto.TiersResumeDto;
import bf.noodo.commun.audit.AuditService;
import bf.noodo.commun.erreur.CodeErreur;
import bf.noodo.commun.erreur.IntrouvableException;
import bf.noodo.commun.erreur.RegleMetierException;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.commun.temps.HorlogeMetier;
import bf.noodo.facturation.api.CreationAbonnementMetierCmd;
import bf.noodo.facturation.api.ModificationAbonnementMetierCmd;
import bf.noodo.tiers.depot.TiersRepository;
import bf.noodo.tiers.domaine.TiersEntity;
import com.github.f4b6a3.uuid.UuidCreator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

/**
 * Facturation récurrente (F19) : enregistre les prestations récurrentes vendues
 * aux clients et rappelle quand facturer. Aucune facture n'est créée automatiquement.
 */
@Service
public class AbonnementMetierService {

    private static final String SELECT_BASE = """
            SELECT a.id, a.tiers_id, t.nom AS tiers_nom, t.type AS tiers_type,
                   a.prestation, a.montant, a.date_debut, a.jour_facturation,
                   a.statut, a.dernier_rappel
            FROM abonnement_metier a
            JOIN tiers t ON t.id = a.tiers_id AND t.compte_id = a.compte_id
            WHERE a.compte_id = ?
            """;

    private final JdbcTemplate jdbc;
    private final TiersRepository tiers;
    private final AuditService auditService;
    private final HorlogeMetier horloge;

    public AbonnementMetierService(JdbcTemplate jdbc, TiersRepository tiers,
                                   AuditService auditService, HorlogeMetier horloge) {
        this.jdbc = jdbc;
        this.tiers = tiers;
        this.auditService = auditService;
        this.horloge = horloge;
    }

    @Transactional(readOnly = true)
    public List<AbonnementMetierDto> lister(String statut, CurrentUser user) {
        LocalDate aujourdHui = horloge.aujourdHui();
        String sql = SELECT_BASE
                + ((statut != null && !statut.isBlank()) ? " AND a.statut = ?" : "")
                + " ORDER BY a.jour_facturation ASC, lower(t.nom) ASC";
        if (statut != null && !statut.isBlank()) {
            return jdbc.query(sql, (rs, i) -> mapper(rs, aujourdHui), user.compteId(), statut);
        }
        return jdbc.query(sql, (rs, i) -> mapper(rs, aujourdHui), user.compteId());
    }

    @Transactional(readOnly = true)
    public List<AbonnementMetierDto> aRappeler(CurrentUser user) {
        return lister("ACTIF", user).stream()
                .filter(AbonnementMetierDto::rappelDu)
                .toList();
    }

    @Transactional
    public AbonnementMetierDto creer(CreationAbonnementMetierCmd cmd, CurrentUser user) {
        TiersEntity client = tiers.findByIdAndCompteId(cmd.tiersId(), user.compteId())
                .orElseThrow(() -> new IntrouvableException(CodeErreur.TIERS_INTROUVABLE));
        if (!"CLIENT".equals(client.getType()) || client.isArchive()) {
            throw new RegleMetierException(CodeErreur.TIERS_TYPE_INCOHERENT);
        }
        String prestation = cmd.prestation().trim();
        if (prestation.length() < 2 || prestation.length() > 80) {
            throw new RegleMetierException(CodeErreur.VALIDATION);
        }
        UUID id = UuidCreator.getTimeOrderedEpoch();
        jdbc.update("""
                INSERT INTO abonnement_metier
                    (id, compte_id, tiers_id, prestation, montant, date_debut, jour_facturation, statut)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'ACTIF')
                """, id, user.compteId(), client.getId(), prestation, cmd.montant(),
                Date.valueOf(cmd.dateDebut()), cmd.jourFacturation());
        auditService.tracer("CREER_ABONNEMENT_METIER", "abonnement_metier", id);
        return lire(id, user.compteId());
    }

    @Transactional
    public AbonnementMetierDto modifier(UUID id, ModificationAbonnementMetierCmd cmd, CurrentUser user) {
        AbonnementMetierDto existant = lire(id, user.compteId());
        String statut = (cmd.statut() == null || cmd.statut().isBlank()) ? existant.statut() : cmd.statut();
        String prestation = cmd.prestation().trim();
        if (prestation.length() < 2 || prestation.length() > 80) {
            throw new RegleMetierException(CodeErreur.VALIDATION);
        }
        jdbc.update("""
                UPDATE abonnement_metier
                SET prestation = ?, montant = ?, jour_facturation = ?, statut = ?
                WHERE id = ? AND compte_id = ?
                """, prestation, cmd.montant(), cmd.jourFacturation(), statut, id, user.compteId());
        auditService.tracer("MODIFIER_ABONNEMENT_METIER", "abonnement_metier", id);
        return lire(id, user.compteId());
    }

    @Transactional
    public AbonnementMetierDto changerStatut(UUID id, String statut, CurrentUser user) {
        lire(id, user.compteId());
        if (!("ACTIF".equals(statut) || "PAUSE".equals(statut) || "TERMINE".equals(statut))) {
            throw new RegleMetierException(CodeErreur.VALIDATION);
        }
        jdbc.update("UPDATE abonnement_metier SET statut = ? WHERE id = ? AND compte_id = ?",
                statut, id, user.compteId());
        auditService.tracer("STATUT_ABONNEMENT_METIER", "abonnement_metier", id);
        return lire(id, user.compteId());
    }

    @Transactional
    public AbonnementMetierDto marquerRappelEnvoye(UUID id, CurrentUser user) {
        AbonnementMetierDto existant = lire(id, user.compteId());
        LocalDate aujourdHui = horloge.aujourdHui();
        jdbc.update("UPDATE abonnement_metier SET dernier_rappel = ? WHERE id = ? AND compte_id = ?",
                Date.valueOf(aujourdHui), id, user.compteId());
        String titre = "Prestation à facturer : " + existant.tiers().nom();
        String corps = existant.prestation() + " (" + existant.montant()
                + " F) — pensez à créer la facture manuellement.";
        jdbc.update("""
                INSERT INTO notification (id, compte_id, type, titre, corps, cible)
                VALUES (?, ?, 'SYSTEME', ?, ?, '/factures?tab=recurrents')
                """, UuidCreator.getTimeOrderedEpoch(), user.compteId(), titre, corps);
        auditService.tracer("RAPPEL_ABONNEMENT_METIER", "abonnement_metier", id);
        return lire(id, user.compteId());
    }

    private AbonnementMetierDto lire(UUID id, UUID compteId) {
        LocalDate aujourdHui = horloge.aujourdHui();
        List<AbonnementMetierDto> rows = jdbc.query(SELECT_BASE + " AND a.id = ?",
                (rs, i) -> mapper(rs, aujourdHui), compteId, id);
        if (rows.isEmpty()) {
            throw new IntrouvableException(CodeErreur.INTROUVABLE);
        }
        return rows.getFirst();
    }

    static boolean estRappelDu(String statut, LocalDate dateDebut, int jourFacturation,
                               LocalDate dernierRappel, LocalDate aujourdHui) {
        if (!"ACTIF".equals(statut)) {
            return false;
        }
        if (aujourdHui.isBefore(dateDebut)) {
            return false;
        }
        YearMonth moisCourant = YearMonth.from(aujourdHui);
        LocalDate echeanceMois = moisCourant.atDay(Math.min(jourFacturation, moisCourant.lengthOfMonth()));
        if (aujourdHui.isBefore(echeanceMois)) {
            return false;
        }
        return dernierRappel == null || YearMonth.from(dernierRappel).isBefore(moisCourant);
    }

    private static AbonnementMetierDto mapper(java.sql.ResultSet rs, LocalDate aujourdHui)
            throws java.sql.SQLException {
        Date dDebut = rs.getDate("date_debut");
        Date dRappel = rs.getDate("dernier_rappel");
        LocalDate dateDebut = dDebut.toLocalDate();
        LocalDate dernierRappel = dRappel != null ? dRappel.toLocalDate() : null;
        int jourFacturation = rs.getInt("jour_facturation");
        String statut = rs.getString("statut");
        boolean rappelDu = estRappelDu(statut, dateDebut, jourFacturation, dernierRappel, aujourdHui);
        TiersResumeDto tiers = new TiersResumeDto(
                rs.getObject("tiers_id", UUID.class),
                rs.getString("tiers_nom"),
                rs.getString("tiers_type"));
        return new AbonnementMetierDto(
                rs.getObject("id", UUID.class),
                tiers,
                rs.getString("prestation"),
                rs.getLong("montant"),
                dateDebut,
                jourFacturation,
                statut,
                dernierRappel,
                rappelDu);
    }
}
