package bf.noodo.epargne.service;

import bf.noodo.api.dto.NoeudDto;
import bf.noodo.api.dto.VersementDto;
import bf.noodo.commun.audit.AuditService;
import bf.noodo.commun.erreur.CodeErreur;
import bf.noodo.commun.erreur.IntrouvableException;
import bf.noodo.commun.erreur.RegleMetierException;
import bf.noodo.commun.offre.OffreGuard;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.epargne.api.NoeudCreationCmd;
import bf.noodo.epargne.api.NoeudModificationCmd;
import bf.noodo.epargne.api.VersementCmd;
import com.github.f4b6a3.uuid.UuidCreator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Service metier des noeuds d'epargne.
 * Role : cree, modifie, liste et cloture les noeuds, enregistre les versements, calcule le pourcentage d'atteinte
 * et applique les quotas d'offre (nombre de noeuds maximum).
 * Utilite : centraliser les regles des objectifs d'epargne.
 * Proprietes utilisees :
 * - jdbc (JdbcTemplate)
 * - offreGuard (OffreGuard)
 * - auditService (AuditService)
 */
@Service
public class NoeudService {

    private static final String NOEUD_SELECT = """
            SELECT n.id, n.nom, n.cible, COALESCE(v.epargne, 0) AS epargne,
                   COALESCE(v.pct, 0) AS pct, n.date_cible, n.statut
            FROM noeud n
            LEFT JOIN v_noeud_progression v ON v.id = n.id AND v.compte_id = n.compte_id
            WHERE n.compte_id = ?
            """;

    private record NoeudCourant(long cible, String statut) {}

    private final JdbcTemplate jdbc;
    private final OffreGuard offreGuard;
    private final AuditService auditService;

    public NoeudService(JdbcTemplate jdbc, OffreGuard offreGuard, AuditService auditService) {
        this.jdbc = jdbc;
        this.offreGuard = offreGuard;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<NoeudDto> lister(CurrentUser user) {
        return jdbc.query(NOEUD_SELECT + " ORDER BY n.cree_le DESC, n.id",
                NoeudService::mapperNoeud, user.compteId());
    }

    @Transactional
    public NoeudDto creer(NoeudCreationCmd cmd, CurrentUser user) {
        UUID compteId = user.compteId();
        jdbc.queryForObject("SELECT id FROM compte WHERE id = ? FOR UPDATE", UUID.class, compteId);
        offreGuard.verifier(compteId, "NOEUD");
        String nom = normaliserNom(cmd.nom());
        long cible = cmd.cible().longValueExact();
        UUID id = UuidCreator.getTimeOrderedEpoch();
        jdbc.update("""
                INSERT INTO noeud (id, compte_id, nom, cible, date_cible)
                VALUES (?, ?, ?, ?, ?)
                """, id, compteId, nom, cible, cmd.dateCible());
        auditService.tracer("CREER_NOEUD", "noeud", id);
        return lire(id, compteId);
    }

    @Transactional
    public NoeudDto modifier(UUID id, NoeudModificationCmd cmd, CurrentUser user) {
        UUID compteId = user.compteId();
        NoeudCourant noeud = lireCourant(id, compteId, true);
        verifierModifiable(noeud.statut());
        String nom = normaliserNom(cmd.nom());
        long cible = cmd.cible().longValueExact();
        jdbc.update("""
                UPDATE noeud
                SET nom = ?, cible = ?, date_cible = ?,
                    statut = CASE
                        WHEN (SELECT COALESCE(SUM(montant), 0) FROM versement
                              WHERE noeud_id = ? AND compte_id = ?) >= ? THEN 'ATTEINT'
                        ELSE 'EN_COURS'
                    END
                WHERE id = ? AND compte_id = ?
                """, nom, cible, cmd.dateCible(), id, compteId, cible, id, compteId);
        auditService.tracer("MODIFIER_NOEUD", "noeud", id);
        return lire(id, compteId);
    }

    @Transactional
    public VersementDto verser(UUID noeudId, VersementCmd cmd, CurrentUser user) {
        UUID compteId = user.compteId();
        NoeudCourant noeud = lireCourant(noeudId, compteId, true);
        verifierModifiable(noeud.statut());
        UUID versementId = UuidCreator.getTimeOrderedEpoch();
        jdbc.update("""
                INSERT INTO versement (id, compte_id, noeud_id, montant, moyen, date_versement)
                VALUES (?, ?, ?, ?, ?, ?)
                """, versementId, compteId, noeudId, cmd.montant().longValueExact(), cmd.moyen(), cmd.dateVersement());
        long epargne = jdbc.queryForObject("""
                SELECT COALESCE(SUM(montant), 0)
                FROM versement WHERE noeud_id = ? AND compte_id = ?
                """, Long.class, noeudId, compteId);
        String statut = epargne >= noeud.cible() ? "ATTEINT" : "EN_COURS";
        jdbc.update("UPDATE noeud SET statut = ? WHERE id = ? AND compte_id = ?",
                statut, noeudId, compteId);
        if ("ATTEINT".equals(statut) && !"ATTEINT".equals(noeud.statut())) {
            jdbc.update("""
                    INSERT INTO notification (id, compte_id, type, titre, corps, cible)
                    VALUES (?, ?, 'DEFI', 'Objectif d’épargne atteint !',
                            'Bravo, votre Nœud d’épargne a atteint sa cible.', '/epargne')
                    """, UuidCreator.getTimeOrderedEpoch(), compteId);
        }
        auditService.tracer("AJOUTER_VERSEMENT_NOEUD", "noeud", noeudId);
        return new VersementDto(versementId, cmd.montant().longValueExact(), cmd.moyen(), cmd.dateVersement());
    }

    @Transactional(readOnly = true)
    public List<VersementDto> listerVersements(UUID noeudId, CurrentUser user) {
        lireCourant(noeudId, user.compteId(), false);
        return jdbc.query("""
                SELECT id, montant, moyen, date_versement
                FROM versement
                WHERE noeud_id = ? AND compte_id = ?
                ORDER BY date_versement DESC, cree_le DESC, id
                """, (rs, rowNum) -> new VersementDto(
                rs.getObject("id", UUID.class),
                rs.getLong("montant"),
                rs.getString("moyen"),
                rs.getDate("date_versement").toLocalDate()
        ), noeudId, user.compteId());
    }

    @Transactional
    public NoeudDto cloturer(UUID id, CurrentUser user) {
        UUID compteId = user.compteId();
        NoeudCourant noeud = lireCourant(id, compteId, true);
        if ("SUSPENDU_OFFRE".equals(noeud.statut())) {
            throw new RegleMetierException(CodeErreur.NOEUD_SUSPENDU);
        }
        if (!"CLOS".equals(noeud.statut())) {
            jdbc.update("UPDATE noeud SET statut = 'CLOS' WHERE id = ? AND compte_id = ?", id, compteId);
            auditService.tracer("CLOTURER_NOEUD", "noeud", id);
        }
        return lire(id, compteId);
    }

    private NoeudCourant lireCourant(UUID id, UUID compteId, boolean verrouiller) {
        String sql = "SELECT cible, statut FROM noeud WHERE id = ? AND compte_id = ?"
                + (verrouiller ? " FOR UPDATE" : "");
        List<NoeudCourant> resultat = jdbc.query(sql,
                (rs, rowNum) -> new NoeudCourant(rs.getLong("cible"), rs.getString("statut")), id, compteId);
        if (resultat.isEmpty()) {
            throw new IntrouvableException(CodeErreur.INTROUVABLE);
        }
        return resultat.getFirst();
    }

    private void verifierModifiable(String statut) {
        if ("SUSPENDU_OFFRE".equals(statut)) {
            throw new RegleMetierException(CodeErreur.NOEUD_SUSPENDU);
        }
        if ("CLOS".equals(statut)) {
            throw new RegleMetierException(CodeErreur.NOEUD_CLOS);
        }
    }

    private String normaliserNom(String nom) {
        String normalise = nom.trim();
        int longueur = normalise.codePointCount(0, normalise.length());
        if (longueur < 2 || longueur > 60) {
            throw new RegleMetierException(CodeErreur.VALIDATION);
        }
        return normalise;
    }

    private NoeudDto lire(UUID id, UUID compteId) {
        List<NoeudDto> resultat = jdbc.query(NOEUD_SELECT + " AND n.id = ?",
                NoeudService::mapperNoeud, compteId, id);
        if (resultat.isEmpty()) {
            throw new IntrouvableException(CodeErreur.INTROUVABLE);
        }
        return resultat.getFirst();
    }

    private static NoeudDto mapperNoeud(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new NoeudDto(
                rs.getObject("id", UUID.class),
                rs.getString("nom"),
                rs.getLong("cible"),
                rs.getLong("epargne"),
                rs.getInt("pct"),
                rs.getDate("date_cible").toLocalDate(),
                rs.getString("statut")
        );
    }
}
