package bf.noodo.api.dto;

/**
 * Droits et quotas d'offre (limites de noeuds/tontines/defis/taches, budgets, exports, employes).
 * Proprietes utilisees :
 * - noeudsMax (Integer) : quota de noeuds d'epargne
 * - tontinesMax (Integer) : quota de tontines
 * - defisMax (Integer) : quota de defis
 * - tachesMax (Integer) : quota de taches
 * - budgets (boolean) : acces aux budgets
 * - exportExcel (boolean) : acces aux exports
 * - employesMax (int) : quota d'employes
 * - rapportDetaille (boolean) : acces aux rapports detailles
 */
public record DroitsDto(
        Integer noeudsMax,
        Integer tontinesMax,
        Integer defisMax,
        Integer tachesMax,
        boolean budgets,
        boolean exportExcel,
        int employesMax,
        boolean rapportDetaille
) {}
