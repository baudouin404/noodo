package bf.noodo.epargne.service;

import bf.noodo.api.dto.BadgeDto;
import bf.noodo.api.dto.DefiDto;
import bf.noodo.commun.audit.AuditService;
import bf.noodo.commun.erreur.CodeErreur;
import bf.noodo.commun.erreur.ConflitException;
import bf.noodo.commun.erreur.IntrouvableException;
import bf.noodo.commun.erreur.RegleMetierException;
import bf.noodo.commun.offre.OffreGuard;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.commun.temps.HorlogeMetier;
import com.github.f4b6a3.uuid.UuidCreator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Défis hebdomadaires (F12) et badges de progression.
 */
@Service
public class DefiService {

    private record DefiRow(UUID id, String type, long cible, LocalDate semaineDebut,
                           String statut, long realise) {}

    private final JdbcTemplate jdbc;
    private final OffreGuard offreGuard;
    private final AuditService auditService;
    private final HorlogeMetier horloge;

    public DefiService(JdbcTemplate jdbc, OffreGuard offreGuard,
                       AuditService auditService, HorlogeMetier horloge) {
        this.jdbc = jdbc;
        this.offreGuard = offreGuard;
        this.auditService = auditService;
        this.horloge = horloge;
    }

    @Transactional
    public List<DefiDto> lister(CurrentUser user) {
        UUID compteId = user.compteId();
        LocalDate aujourdHui = horloge.aujourdHui();
        List<DefiRow> rows = jdbc.query("""
                SELECT id, type, cible, semaine_debut, statut, realise
                FROM defi
                WHERE compte_id = ?
                ORDER BY semaine_debut DESC, cree_le DESC
                """, (rs, i) -> new DefiRow(
                rs.getObject("id", UUID.class),
                rs.getString("type"),
                rs.getLong("cible"),
                rs.getDate("semaine_debut").toLocalDate(),
                rs.getString("statut"),
                rs.getLong("realise")), compteId);

        return rows.stream().map(row -> synchroniserEtMapper(row, compteId, aujourdHui)).toList();
    }

    @Transactional
    public DefiDto creer(String type, long cible, LocalDate semaineDebut, CurrentUser user) {
        UUID compteId = user.compteId();
        if (!("VENTES_MIN".equals(type) || "DEPENSES_MAX".equals(type))) {
            throw new RegleMetierException(CodeErreur.VALIDATION);
        }
        if (cible <= 0) {
            throw new RegleMetierException(CodeErreur.MONTANT_INVALIDE);
        }
        LocalDate debut = semaineDebut != null ? semaineDebut : horloge.aujourdHui().with(DayOfWeek.MONDAY);
        if (debut.getDayOfWeek() != DayOfWeek.MONDAY) {
            throw new RegleMetierException(CodeErreur.SEMAINE_INVALIDE);
        }

        jdbc.queryForObject("SELECT id FROM compte WHERE id = ? FOR UPDATE", UUID.class, compteId);
        offreGuard.verifier(compteId, "DEFI_SEMAINE");

        Integer existants = jdbc.queryForObject("""
                SELECT COUNT(*) FROM defi
                WHERE compte_id = ? AND semaine_debut = ?
                  AND statut IN ('ACTIF','ATTEINT','NON_ATTEINT')
                """, Integer.class, compteId, Date.valueOf(debut));
        if (existants != null && existants > 0) {
            throw new ConflitException(CodeErreur.DEFI_EXISTANT);
        }

        UUID id = UuidCreator.getTimeOrderedEpoch();
        long realise = calculerRealise(compteId, type, debut);
        jdbc.update("""
                INSERT INTO defi (id, compte_id, type, cible, semaine_debut, statut, realise)
                VALUES (?, ?, ?, ?, ?, 'ACTIF', ?)
                """, id, compteId, type, cible, Date.valueOf(debut), realise);
        auditService.tracer("CREER_DEFI", "defi", id);
        return synchroniserEtMapper(new DefiRow(id, type, cible, debut, "ACTIF", realise),
                compteId, horloge.aujourdHui());
    }

    @Transactional
    public DefiDto annuler(UUID id, CurrentUser user) {
        UUID compteId = user.compteId();
        List<DefiRow> rows = jdbc.query("""
                SELECT id, type, cible, semaine_debut, statut, realise
                FROM defi WHERE id = ? AND compte_id = ? FOR UPDATE
                """, (rs, i) -> new DefiRow(
                rs.getObject("id", UUID.class),
                rs.getString("type"),
                rs.getLong("cible"),
                rs.getDate("semaine_debut").toLocalDate(),
                rs.getString("statut"),
                rs.getLong("realise")), id, compteId);
        if (rows.isEmpty()) {
            throw new IntrouvableException(CodeErreur.INTROUVABLE);
        }
        DefiRow row = rows.getFirst();
        if (!"ACTIF".equals(row.statut())) {
            throw new ConflitException(CodeErreur.DEFI_NON_ACTIF);
        }
        jdbc.update("UPDATE defi SET statut = 'ANNULE' WHERE id = ? AND compte_id = ?", id, compteId);
        auditService.tracer("ANNULER_DEFI", "defi", id);
        int pct = calculerPct(row.realise(), row.cible());
        return new DefiDto(row.id(), row.type(), row.cible(), row.realise(), pct, "ANNULE", row.semaineDebut());
    }

    @Transactional(readOnly = true)
    public List<BadgeDto> badges(CurrentUser user) {
        UUID compteId = user.compteId();
        int nbVersements = entier(jdbc.queryForObject(
                "SELECT COUNT(*) FROM versement WHERE compte_id = ?", Integer.class, compteId));
        int nbNoeudsAtteints = entier(jdbc.queryForObject(
                "SELECT COUNT(*) FROM noeud WHERE compte_id = ? AND statut = 'ATTEINT'", Integer.class, compteId));
        int nbDefisAtteints = entier(jdbc.queryForObject(
                "SELECT COUNT(*) FROM defi WHERE compte_id = ? AND statut = 'ATTEINT'", Integer.class, compteId));
        int nbCotisations = entier(jdbc.queryForObject(
                "SELECT COUNT(*) FROM cotisation WHERE compte_id = ? AND sens = 'VERSEE'", Integer.class, compteId));

        return List.of(
                new BadgeDto("PREMIER_PAS", "Premier pas",
                        "Effectuer un premier versement dans un objectif.", nbVersements >= 1),
                new BadgeDto("OBJECTIF_ATTEINT", "Objectif atteint",
                        "Atteindre la cible d’au moins un Nœud d’épargne.", nbNoeudsAtteints >= 1),
                new BadgeDto("SEMAINE_MAITRISEE", "Semaine maîtrisée",
                        "Réussir un défi hebdomadaire.", nbDefisAtteints >= 1),
                new BadgeDto("REGULARITE", "Régularité",
                        "Réussir 3 défis hebdomadaires.", nbDefisAtteints >= 3),
                new BadgeDto("TONTINE_ENGAGEE", "Tontine engagée",
                        "Enregistrer au moins une cotisation versée.", nbCotisations >= 1)
        );
    }

    private DefiDto synchroniserEtMapper(DefiRow row, UUID compteId, LocalDate aujourdHui) {
        long realise = row.realise();
        String statut = row.statut();
        if ("ACTIF".equals(statut)) {
            realise = calculerRealise(compteId, row.type(), row.semaineDebut());
            LocalDate finSemaine = row.semaineDebut().plusDays(6);
            String nouveauStatut = statut;
            if ("VENTES_MIN".equals(row.type())) {
                if (realise >= row.cible()) {
                    nouveauStatut = "ATTEINT";
                } else if (aujourdHui.isAfter(finSemaine)) {
                    nouveauStatut = "NON_ATTEINT";
                }
            } else {
                if (realise > row.cible()) {
                    nouveauStatut = "NON_ATTEINT";
                } else if (aujourdHui.isAfter(finSemaine)) {
                    nouveauStatut = "ATTEINT";
                }
            }
            if (!nouveauStatut.equals(statut) || realise != row.realise()) {
                jdbc.update("UPDATE defi SET realise = ?, statut = ? WHERE id = ? AND compte_id = ?",
                        realise, nouveauStatut, row.id(), compteId);
                if ("ATTEINT".equals(nouveauStatut) && !"ATTEINT".equals(statut)) {
                    notifierDefi(compteId, row.type(), row.cible());
                }
                statut = nouveauStatut;
            }
        }
        return new DefiDto(row.id(), row.type(), row.cible(), realise,
                calculerPct(realise, row.cible()), statut, row.semaineDebut());
    }

    private long calculerRealise(UUID compteId, String type, LocalDate semaineDebut) {
        String typeOp = "VENTES_MIN".equals(type) ? "RECETTE" : "DEPENSE";
        LocalDate fin = semaineDebut.plusDays(6);
        Long somme = jdbc.queryForObject("""
                SELECT COALESCE(SUM(montant), 0)
                FROM v_operation_effective
                WHERE compte_id = ? AND type = ? AND date_operation BETWEEN ? AND ?
                """, Long.class, compteId, typeOp, Date.valueOf(semaineDebut), Date.valueOf(fin));
        return somme != null ? somme : 0L;
    }

    private void notifierDefi(UUID compteId, String type, long cible) {
        String titre = "Défi réussi !";
        String corps = "VENTES_MIN".equals(type)
                ? "Bravo, votre objectif de ventes (" + cible + " F) est atteint."
                : "Bravo, vos dépenses sont restées sous le plafond (" + cible + " F).";
        jdbc.update("""
                INSERT INTO notification (id, compte_id, type, titre, corps, cible)
                VALUES (?, ?, 'DEFI', ?, ?, '/epargne')
                """, UuidCreator.getTimeOrderedEpoch(), compteId, titre, corps);
    }

    private static int calculerPct(long realise, long cible) {
        if (cible <= 0) return 0;
        return (int) Math.min(100, Math.round(realise * 100.0 / cible));
    }

    private static int entier(Integer v) {
        return v != null ? v : 0;
    }
}
