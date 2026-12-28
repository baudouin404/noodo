package bf.noodo.api.dto;

/**
 * Synthese des creances clients et dettes fournisseurs, avec retards.
 * Proprietes utilisees :
 * - creancesClients (long) : total des creances clients
 * - creancesEnRetard (long) : creances clients en retard
 * - nbFacturesVenteEnRetard (int) : nombre de factures de vente en retard
 * - dettesFournisseurs (long) : total des dettes fournisseurs
 * - dettesEnRetard (long) : dettes fournisseurs en retard
 * - nbFacturesAchatEnRetard (int) : nombre de factures d'achat en retard
 */
public record FactureSyntheseDto(
        long creancesClients,
        long creancesEnRetard,
        int nbFacturesVenteEnRetard,
        long dettesFournisseurs,
        long dettesEnRetard,
        int nbFacturesAchatEnRetard
) {}
