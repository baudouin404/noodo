package bf.noodo.budget.service;

import com.github.f4b6a3.uuid.UuidCreator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Evaluateurs des seuils de budget.
 * Role : calcule la consommation d'une categorie sur une periode, compare au plafond et au seuil,
 * et emet une notification si le seuil est franchi pour la premiere fois.
 * Utilite : alerte l'utilisatrice sans bloquer l'enregistrement des operations.
 * Proprietes utilisees :
 * - jdbc (JdbcTemplate)
 */
@Service
public class BudgetEvaluator {

    private record Consommation(UUID budgetId, String categorie, String periode, long plafond,
                                long consomme, int seuilPct, BigDecimal pct) {}

    private final JdbcTemplate jdbc;

    public BudgetEvaluator(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void evaluer(UUID compteId, UUID categorieId, String periode) {
        List<Consommation> budgets = jdbc.query("""
                SELECT v.id, c.nom, v.periode, v.plafond, v.consomme, v.seuil_pct, v.pct
                FROM v_budget_consommation v
                JOIN categorie c ON c.id = v.categorie_id AND c.compte_id = v.compte_id
                WHERE v.compte_id = ? AND v.categorie_id = ? AND v.periode = ?
                """, (rs, rowNum) -> new Consommation(
                rs.getObject("id", UUID.class),
                rs.getString("nom"),
                rs.getString("periode"),
                rs.getLong("plafond"),
                rs.getLong("consomme"),
                rs.getInt("seuil_pct"),
                rs.getBigDecimal("pct")), compteId, categorieId, periode);

        for (Consommation budget : budgets) {
            BigDecimal consommePct = BigDecimal.valueOf(budget.consomme()).multiply(BigDecimal.valueOf(100));
            if (consommePct.compareTo(BigDecimal.valueOf(budget.plafond())
                    .multiply(BigDecimal.valueOf(budget.seuilPct()))) >= 0) {
                emettreSiNouvelle(budget, compteId, "SEUIL", "BUDGET_SEUIL",
                        "Votre budget approche de sa limite");
            }
            if (consommePct.compareTo(BigDecimal.valueOf(budget.plafond())
                    .multiply(BigDecimal.valueOf(100))) >= 0) {
                emettreSiNouvelle(budget, compteId, "100", "BUDGET_100",
                        "Le plafond de votre budget est atteint");
            }
        }
    }

    private void emettreSiNouvelle(Consommation budget, UUID compteId, String seuil,
                                   String type, String titre) {
        UUID alerteId = UuidCreator.getTimeOrderedEpoch();
        List<UUID> inseree = jdbc.query("""
                INSERT INTO alerte (id, compte_id, budget_id, seuil)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (budget_id, seuil) DO NOTHING
                RETURNING id
                """, (rs, rowNum) -> rs.getObject("id", UUID.class),
                alerteId, compteId, budget.budgetId(), seuil);
        if (inseree.isEmpty()) {
            return;
        }

        String pct = budget.pct().stripTrailingZeros().toPlainString();
        String corps = "La catégorie « " + budget.categorie() + " » a consommé " + pct
                + " % de son plafond pour " + budget.periode() + ".";
        jdbc.update("""
                INSERT INTO notification (id, compte_id, type, titre, corps, cible)
                VALUES (?, ?, ?, ?, ?, ?)
                """, UuidCreator.getTimeOrderedEpoch(), compteId, type, titre, corps,
                "/budgets?periode=" + budget.periode());
    }
}
