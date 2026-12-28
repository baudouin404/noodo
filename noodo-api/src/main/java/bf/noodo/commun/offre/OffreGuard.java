package bf.noodo.commun.offre;

import bf.noodo.commun.erreur.ApiException;
import bf.noodo.commun.erreur.CodeErreur;
import bf.noodo.commun.erreur.PremiumRequisException;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Contrôle des droits d'offre côté serveur (ALG-09, EX-19, 6.5).
 */
@Component
public class OffreGuard {

    private static final Set<String> PREMIUM_SEUL = Set.of(
            "BUDGET_PLAFOND", "EXPORT_EXCEL", "RAPPORT_DETAILLE", "EMPLOYE"
    );

    private final JdbcTemplate jdbc;

    public OffreGuard(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Vérifie que le compte peut consommer la ressource demandée selon son offre.
     */
    @Transactional(readOnly = true)
    public void verifier(UUID compteId, String ressource) {
        String offre = lireOffre(compteId);
        Integer limite = lireLimite(offre, ressource);
        if (PREMIUM_SEUL.contains(ressource) && limite != null && limite == 0) {
            throw new PremiumRequisException(ressource);
        }
        if (limite != null && compter(compteId, ressource) >= limite) {
            throw new ApiException(CodeErreur.LIMITE_OFFRE_ATTEINTE,
                    Map.of("ressource", ressource, "limite", limite));
        }
    }

    /**
     * Vérifie que le compte dispose de l'offre Premium.
     */
    @Transactional(readOnly = true)
    public void verifierPremium(UUID compteId, String ressource) {
        if (!"PREMIUM".equals(lireOffre(compteId))) {
            throw new PremiumRequisException(ressource);
        }
    }

    /**
     * Lit la limite statique par offre et ressource (mise en cache plateforme).
     */
    @Cacheable(cacheNames = "droitOffre", key = "#offre + ':' + #ressource")
    public Integer lireLimite(String offre, String ressource) {
        return jdbc.query(
                "SELECT limite FROM droit_offre WHERE offre = ? AND ressource = ?",
                rs -> rs.next() ? (Integer) rs.getObject("limite") : null,
                offre, ressource
        );
    }

    private String lireOffre(UUID compteId) {
        return jdbc.queryForObject("SELECT offre FROM compte WHERE id = ?", String.class, compteId);
    }

    private int compter(UUID compteId, String ressource) {
        String sql = switch (ressource) {
            case "NOEUD" -> "SELECT count(*) FROM noeud WHERE compte_id = ? AND statut = 'EN_COURS'";
            case "TONTINE" -> "SELECT count(*) FROM tontine WHERE compte_id = ? AND statut = 'ACTIVE'";
            case "DEFI_SEMAINE" -> "SELECT count(*) FROM defi WHERE compte_id = ? AND statut = 'ACTIF'";
            case "TACHE" -> "SELECT (SELECT count(*) FROM facture WHERE compte_id = ? AND NOT annulee AND id IN "
                    + "(SELECT id FROM v_facture_etat WHERE compte_id = ? AND etat IN "
                    + "('BROUILLON','A_PAYER','EN_RETARD','PARTIELLEMENT_PAYEE'))) + "
                    + "(SELECT count(*) FROM abonnement_metier WHERE compte_id = ? AND statut IN ('ACTIF','PAUSE'))";
            case "EMPLOYE" -> "SELECT count(*) FROM utilisateur WHERE compte_id = ? AND role = 'EMPLOYE' AND actif = true";
            default -> null;
        };
        if (sql == null) {
            return 0;
        }
        Integer count = "TACHE".equals(ressource)
                ? jdbc.queryForObject(sql, Integer.class, compteId, compteId, compteId)
                : jdbc.queryForObject(sql, Integer.class, compteId);
        return count != null ? count : 0;
    }
}
