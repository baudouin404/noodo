package bf.noodo.budget.service;

import bf.noodo.api.dto.BudgetDto;
import bf.noodo.api.dto.CategorieDto;
import bf.noodo.budget.api.BudgetCmd;
import bf.noodo.budget.api.ModificationBudgetCmd;
import bf.noodo.commun.audit.AuditService;
import bf.noodo.commun.erreur.CodeErreur;
import bf.noodo.commun.erreur.ConflitException;
import bf.noodo.commun.erreur.IntrouvableException;
import bf.noodo.commun.erreur.RegleMetierException;
import bf.noodo.commun.offre.OffreGuard;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.commun.temps.HorlogeMetier;
import bf.noodo.referentiel.depot.CategorieRepository;
import bf.noodo.referentiel.domaine.CategorieEntity;
import bf.noodo.referentiel.service.CategorieService;
import com.github.f4b6a3.uuid.UuidCreator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DateTimeException;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

/**
 * Service metier des budgets.
 * Role : valide la categorie et la periode, applique les quotas d'offre (OffreGuard), calcule la consommation
 * et le pourcentage, et expose les operations CRUD des budgets.
 * Utilite : centralise les regles de gestion des plafonds par categorie et par mois.
 * Proprietes utilisees :
 * - jdbc (JdbcTemplate)
 * - categories (CategorieRepository) : repartition par categorie
 * - offreGuard (OffreGuard)
 * - evaluator (BudgetEvaluator)
 * - auditService (AuditService)
 * - horloge (HorlogeMetier)
 */
@Service
public class BudgetService {

    private static final String BUDGET_SELECT = """
            SELECT v.id, c.id AS categorie_id, c.nom AS categorie_nom, c.type AS categorie_type,
                   c.systeme AS categorie_systeme, c.active AS categorie_active,
                   v.periode, v.plafond, v.consomme, v.pct, v.seuil_pct
            FROM v_budget_consommation v
            JOIN categorie c ON c.id = v.categorie_id AND c.compte_id = v.compte_id
            WHERE v.compte_id = ?
            """;

    private record BudgetRef(UUID categorieId, String periode, int seuilPct) {}

    private final JdbcTemplate jdbc;
    private final CategorieRepository categories;
    private final OffreGuard offreGuard;
    private final BudgetEvaluator evaluator;
    private final AuditService auditService;
    private final HorlogeMetier horloge;

    public BudgetService(JdbcTemplate jdbc, CategorieRepository categories, OffreGuard offreGuard,
                         BudgetEvaluator evaluator, AuditService auditService, HorlogeMetier horloge) {
        this.jdbc = jdbc;
        this.categories = categories;
        this.offreGuard = offreGuard;
        this.evaluator = evaluator;
        this.auditService = auditService;
        this.horloge = horloge;
    }

    @Transactional(readOnly = true)
    public List<BudgetDto> lister(String periode, CurrentUser user) {
        verifierPremium(user);
        String periodeValidee = normaliserPeriode(periode);
        return jdbc.query(BUDGET_SELECT + " AND v.periode = ? ORDER BY lower(c.nom)",
                BudgetService::mapper, user.compteId(), periodeValidee);
    }

    @Transactional(readOnly = true)
    public BudgetDto lireParId(UUID id, CurrentUser user) {
        verifierPremium(user);
        List<BudgetDto> resultat = jdbc.query(BUDGET_SELECT + " AND v.id = ?",
                BudgetService::mapper, user.compteId(), id);
        if (resultat.isEmpty()) {
            throw new IntrouvableException(CodeErreur.INTROUVABLE);
        }
        return resultat.getFirst();
    }

    @Transactional
    public BudgetDto creer(BudgetCmd cmd, CurrentUser user) {
        verifierPremium(user);
        CategorieEntity categorie = verifierCategorie(cmd.categorieId(), user.compteId());
        String periode = normaliserPeriode(cmd.periode());
        int seuilPct = cmd.seuilPct() != null ? cmd.seuilPct() : seuilDefaut(user.compteId());
        UUID id = UuidCreator.getTimeOrderedEpoch();
        List<UUID> insertion = jdbc.query("""
                INSERT INTO budget (id, compte_id, categorie_id, periode, plafond, seuil_pct)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT (compte_id, categorie_id, periode) DO NOTHING
                RETURNING id
                """, (rs, rowNum) -> rs.getObject("id", UUID.class),
                id, user.compteId(), categorie.getId(), periode, cmd.plafond(), seuilPct);
        if (insertion.isEmpty()) {
            throw new ConflitException(CodeErreur.BUDGET_EXISTANT);
        }
        evaluator.evaluer(user.compteId(), categorie.getId(), periode);
        auditService.tracer("CREER_BUDGET", "budget", id);
        return lire(id, periode, user.compteId());
    }

    @Transactional
    public BudgetDto modifier(UUID id, ModificationBudgetCmd cmd, CurrentUser user) {
        verifierPremium(user);
        BudgetRef ref = jdbc.query("""
                SELECT categorie_id, periode, seuil_pct
                FROM budget WHERE id = ? AND compte_id = ? FOR UPDATE
                """, rs -> rs.next()
                ? new BudgetRef(rs.getObject("categorie_id", UUID.class), rs.getString("periode"), rs.getInt("seuil_pct"))
                : null, id, user.compteId());
        if (ref == null) {
            throw new IntrouvableException(CodeErreur.INTROUVABLE);
        }
        int seuilPct = cmd.seuilPct() != null ? cmd.seuilPct() : ref.seuilPct();
        jdbc.update("UPDATE budget SET plafond = ?, seuil_pct = ? WHERE id = ? AND compte_id = ?",
                cmd.plafond(), seuilPct, id, user.compteId());
        evaluator.evaluer(user.compteId(), ref.categorieId(), ref.periode());
        auditService.tracer("MODIFIER_BUDGET", "budget", id);
        return lire(id, ref.periode(), user.compteId());
    }

    @Transactional
    public void supprimer(UUID id, CurrentUser user) {
        verifierPremium(user);
        int supprimes = jdbc.update("DELETE FROM budget WHERE id = ? AND compte_id = ?", id, user.compteId());
        if (supprimes == 0) {
            throw new IntrouvableException(CodeErreur.INTROUVABLE);
        }
        auditService.tracer("SUPPRIMER_BUDGET", "budget", id);
    }

    private BudgetDto lire(UUID id, String periode, UUID compteId) {
        List<BudgetDto> resultat = jdbc.query(BUDGET_SELECT + " AND v.periode = ? AND v.id = ?",
                BudgetService::mapper, compteId, periode, id);
        if (resultat.isEmpty()) {
            throw new IntrouvableException(CodeErreur.INTROUVABLE);
        }
        return resultat.getFirst();
    }

    private CategorieEntity verifierCategorie(UUID categorieId, UUID compteId) {
        CategorieEntity categorie = categories.findByIdAndCompteId(categorieId, compteId)
                .filter(CategorieEntity::isActive)
                .orElseThrow(() -> new IntrouvableException(CodeErreur.INTROUVABLE));
        if (!"DEPENSE".equals(categorie.getType())) {
            throw new RegleMetierException(CodeErreur.CATEGORIE_TYPE_INCOHERENT);
        }
        return categorie;
    }

    private int seuilDefaut(UUID compteId) {
        Integer seuil = jdbc.queryForObject("""
                SELECT COALESCE(
                    (SELECT seuil_budget_defaut FROM reglage_compte WHERE compte_id = ?),
                    80
                )
                """, Integer.class, compteId);
        return seuil != null ? seuil : 80;
    }

    private String normaliserPeriode(String periode) {
        try {
            return (periode == null || periode.isBlank())
                    ? YearMonth.from(horloge.aujourdHui()).toString()
                    : YearMonth.parse(periode).toString();
        } catch (DateTimeException e) {
            throw new RegleMetierException(CodeErreur.VALIDATION);
        }
    }

    private void verifierPremium(CurrentUser user) {
        offreGuard.verifierPremium(user.compteId(), "BUDGET_PLAFOND");
    }

    private static BudgetDto mapper(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        CategorieDto categorie = new CategorieDto(
                rs.getObject("categorie_id", UUID.class),
                rs.getString("categorie_nom"),
                rs.getString("categorie_type"),
                rs.getBoolean("categorie_systeme"),
                rs.getBoolean("categorie_active"));
        return new BudgetDto(
                rs.getObject("id", UUID.class),
                categorie,
                rs.getString("periode"),
                rs.getLong("plafond"),
                rs.getLong("consomme"),
                rs.getBigDecimal("pct"),
                rs.getInt("seuil_pct"));
    }
}
