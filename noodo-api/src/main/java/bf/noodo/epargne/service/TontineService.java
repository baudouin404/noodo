package bf.noodo.epargne.service;

import bf.noodo.api.dto.CotisationDto;
import bf.noodo.api.dto.TontineDto;
import bf.noodo.commun.audit.AuditService;
import bf.noodo.commun.erreur.CodeErreur;
import bf.noodo.commun.erreur.ConflitException;
import bf.noodo.commun.erreur.IntrouvableException;
import bf.noodo.commun.erreur.RegleMetierException;
import bf.noodo.commun.offre.OffreGuard;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.commun.temps.HorlogeMetier;
import bf.noodo.journal.depot.OperationRepository;
import bf.noodo.journal.domaine.OperationEntity;
import bf.noodo.referentiel.depot.CategorieRepository;
import bf.noodo.referentiel.domaine.CategorieEntity;
import com.github.f4b6a3.uuid.UuidCreator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Tontines (F14) : gestion des groupes de tontine, cotisations versées/reçues
 * et limites d'offre (GRATUIT = 1 active, PREMIUM = illimité).
 */
@Service
public class TontineService {

    private record TontineCourante(long montantCotisation, int nbMembres, String statut, String nom) {}

    private final JdbcTemplate jdbc;
    private final OffreGuard offreGuard;
    private final OperationRepository operations;
    private final CategorieRepository categories;
    private final AuditService auditService;
    private final HorlogeMetier horloge;

    public TontineService(JdbcTemplate jdbc, OffreGuard offreGuard,
                          OperationRepository operations, CategorieRepository categories,
                          AuditService auditService, HorlogeMetier horloge) {
        this.jdbc = jdbc;
        this.offreGuard = offreGuard;
        this.operations = operations;
        this.categories = categories;
        this.auditService = auditService;
        this.horloge = horloge;
    }

    @Transactional(readOnly = true)
    public List<TontineDto> lister(CurrentUser user) {
        UUID compteId = user.compteId();
        return jdbc.query("""
                SELECT t.id, t.nom, t.montant_cotisation, t.frequence, t.nb_membres,
                       t.mon_rang, t.date_debut, t.statut,
                       COALESCE(SUM(c.montant) FILTER (WHERE c.sens = 'VERSEE'), 0) AS cumul_verse,
                       COALESCE(SUM(c.montant) FILTER (WHERE c.sens = 'RECUE'), 0) AS cumul_recu,
                       COALESCE(MAX(c.tour), 0) AS tour_courant
                FROM tontine t
                LEFT JOIN cotisation c ON c.tontine_id = t.id AND c.compte_id = t.compte_id
                WHERE t.compte_id = ?
                GROUP BY t.id
                ORDER BY t.cree_le DESC, t.id
                """, (rs, i) -> new TontineDto(
                rs.getObject("id", UUID.class),
                rs.getString("nom"),
                rs.getLong("montant_cotisation"),
                rs.getString("frequence"),
                rs.getInt("nb_membres"),
                rs.getInt("mon_rang"),
                rs.getDate("date_debut").toLocalDate(),
                rs.getString("statut"),
                rs.getLong("cumul_verse"),
                rs.getLong("cumul_recu"),
                rs.getInt("tour_courant")), compteId);
    }

    @Transactional
    public TontineDto creer(String nom, long montantCotisation, String frequence,
                            int nbMembres, int monRang, LocalDate dateDebut, CurrentUser user) {
        UUID compteId = user.compteId();
        if (monRang > nbMembres) {
            throw new RegleMetierException(CodeErreur.RANG_INVALIDE);
        }
        String nomNettoye = nom.trim();
        if (nomNettoye.length() < 2 || nomNettoye.length() > 80) {
            throw new RegleMetierException(CodeErreur.VALIDATION);
        }

        jdbc.queryForObject("SELECT id FROM compte WHERE id = ? FOR UPDATE", UUID.class, compteId);
        offreGuard.verifier(compteId, "TONTINE");

        UUID id = UuidCreator.getTimeOrderedEpoch();
        jdbc.update("""
                INSERT INTO tontine (id, compte_id, nom, montant_cotisation, frequence, nb_membres, mon_rang, date_debut)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, id, compteId, nomNettoye, montantCotisation, frequence,
                nbMembres, monRang, Date.valueOf(dateDebut));
        auditService.tracer("CREER_TONTINE", "tontine", id);
        return lireDto(id, compteId);
    }

    @Transactional(readOnly = true)
    public List<CotisationDto> listerCotisations(UUID tontineId, CurrentUser user) {
        lireCourante(tontineId, user.compteId(), false);
        return jdbc.query("""
                SELECT id, tour, sens, montant, moyen
                FROM cotisation
                WHERE compte_id = ? AND tontine_id = ?
                ORDER BY tour ASC, sens ASC
                """, (rs, i) -> new CotisationDto(
                rs.getObject("id", UUID.class),
                rs.getInt("tour"),
                rs.getString("sens"),
                rs.getLong("montant"),
                rs.getString("moyen")), user.compteId(), tontineId);
    }

    @Transactional
    public CotisationDto enregistrerCotisation(UUID tontineId, int tour, String sens,
                                               long montant, String moyen, UUID categorieId,
                                               LocalDate dateOperation, CurrentUser user) {
        UUID compteId = user.compteId();
        TontineCourante tontine = lireCourante(tontineId, compteId, true);
        if ("TERMINEE".equals(tontine.statut())) {
            throw new ConflitException(CodeErreur.TONTINE_TERMINEE);
        }
        if ("SUSPENDUE_OFFRE".equals(tontine.statut())) {
            throw new RegleMetierException(CodeErreur.NOEUD_SUSPENDU);
        }
        if (tour < 1 || tour > tontine.nbMembres()) {
            throw new RegleMetierException(CodeErreur.TOUR_INVALIDE);
        }
        Integer existante = jdbc.queryForObject("""
                SELECT COUNT(*) FROM cotisation
                WHERE compte_id = ? AND tontine_id = ? AND tour = ? AND sens = ?
                """, Integer.class, compteId, tontineId, tour, sens);
        if (existante != null && existante > 0) {
            throw new ConflitException(CodeErreur.COTISATION_EXISTANTE);
        }

        String typeOp = "VERSEE".equals(sens) ? "DEPENSE" : "RECETTE";
        CategorieEntity categorie = categories.findByIdAndCompteId(categorieId, compteId)
                .filter(CategorieEntity::isActive)
                .orElseThrow(() -> new IntrouvableException(CodeErreur.INTROUVABLE));
        if (!typeOp.equals(categorie.getType())) {
            throw new RegleMetierException(CodeErreur.CATEGORIE_TYPE_INCOHERENT);
        }

        LocalDate dateOp = dateOperation != null ? dateOperation : horloge.aujourdHui();
        Instant maintenant = horloge.maintenantUtc();
        UUID opId = UuidCreator.getTimeOrderedEpoch();
        String libelle = ("VERSEE".equals(sens) ? "Cotisation " : "Lot tontine ") + tontine.nom() + " (T" + tour + ")";
        if (libelle.length() > 80) {
            libelle = libelle.substring(0, 80);
        }
        OperationEntity operation = operations.saveAndFlush(OperationEntity.creer(
                opId, compteId, typeOp, montant, categorie.getId(), moyen, dateOp,
                libelle, null, null, null, user.id(), "WEB", maintenant));
        jdbc.update("""
                INSERT INTO operation_historique (compte_id, operation_id, evenement, acteur_id)
                VALUES (?, ?, 'CREEE', ?)
                """, compteId, operation.getId(), user.id());

        UUID cotisationId = UuidCreator.getTimeOrderedEpoch();
        jdbc.update("""
                INSERT INTO cotisation (id, compte_id, tontine_id, tour, sens, montant, moyen, operation_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, cotisationId, compteId, tontineId, tour, sens, montant, moyen, operation.getId());
        auditService.tracer("AJOUTER_COTISATION_TONTINE", "tontine", tontineId);
        return new CotisationDto(cotisationId, tour, sens, montant, moyen);
    }

    @Transactional
    public TontineDto cloturer(UUID tontineId, CurrentUser user) {
        UUID compteId = user.compteId();
        TontineCourante tontine = lireCourante(tontineId, compteId, true);
        if (!"TERMINEE".equals(tontine.statut())) {
            jdbc.update("UPDATE tontine SET statut = 'TERMINEE' WHERE id = ? AND compte_id = ?",
                    tontineId, compteId);
            auditService.tracer("CLOTURER_TONTINE", "tontine", tontineId);
        }
        return lireDto(tontineId, compteId);
    }

    private TontineCourante lireCourante(UUID id, UUID compteId, boolean verrouiller) {
        String sql = "SELECT montant_cotisation, nb_membres, statut, nom FROM tontine WHERE id = ? AND compte_id = ?"
                + (verrouiller ? " FOR UPDATE" : "");
        List<TontineCourante> rows = jdbc.query(sql, (rs, i) -> new TontineCourante(
                rs.getLong("montant_cotisation"),
                rs.getInt("nb_membres"),
                rs.getString("statut"),
                rs.getString("nom")), id, compteId);
        if (rows.isEmpty()) {
            throw new IntrouvableException(CodeErreur.INTROUVABLE);
        }
        return rows.getFirst();
    }

    private TontineDto lireDto(UUID id, UUID compteId) {
        List<TontineDto> rows = jdbc.query("""
                SELECT t.id, t.nom, t.montant_cotisation, t.frequence, t.nb_membres,
                       t.mon_rang, t.date_debut, t.statut,
                       COALESCE(SUM(c.montant) FILTER (WHERE c.sens = 'VERSEE'), 0) AS cumul_verse,
                       COALESCE(SUM(c.montant) FILTER (WHERE c.sens = 'RECUE'), 0) AS cumul_recu,
                       COALESCE(MAX(c.tour), 0) AS tour_courant
                FROM tontine t
                LEFT JOIN cotisation c ON c.tontine_id = t.id AND c.compte_id = t.compte_id
                WHERE t.compte_id = ? AND t.id = ?
                GROUP BY t.id
                """, (rs, i) -> new TontineDto(
                rs.getObject("id", UUID.class),
                rs.getString("nom"),
                rs.getLong("montant_cotisation"),
                rs.getString("frequence"),
                rs.getInt("nb_membres"),
                rs.getInt("mon_rang"),
                rs.getDate("date_debut").toLocalDate(),
                rs.getString("statut"),
                rs.getLong("cumul_verse"),
                rs.getLong("cumul_recu"),
                rs.getInt("tour_courant")), compteId, id);
        if (rows.isEmpty()) {
            throw new IntrouvableException(CodeErreur.INTROUVABLE);
        }
        return rows.getFirst();
    }
}
