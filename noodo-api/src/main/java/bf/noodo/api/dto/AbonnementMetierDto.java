package bf.noodo.api.dto;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Abonnement metier recurrent d'un tiers (prestation, montant, jour de facturation, rappels).
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - tiers (TiersResumeDto) : tiers associe (client/fournisseur)
 * - prestation (String) : libelle de la prestation recurrente
 * - montant (long) : montant en FCFA
 * - dateDebut (LocalDate) : date de debut
 * - jourFacturation (int) : jour du mois de facturation
 * - statut (String) : statut courant de l'objet
 * - dernierRappel (LocalDate) : date du dernier rappel envoye
 * - rappelDu (boolean) : indique qu'un rappel est du
 */
public record AbonnementMetierDto(
        UUID id,
        TiersResumeDto tiers,
        String prestation,
        long montant,
        LocalDate dateDebut,
        int jourFacturation,
        String statut,
        LocalDate dernierRappel,
        boolean rappelDu
) {}
