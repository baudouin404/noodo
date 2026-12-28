package bf.noodo.api.dto;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Tontine (montant de cotisation, frequence, membres, rang, statut, cumuls, tour courant).
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - nom (String) : nom affiche
 * - montantCotisation (long)
 * - frequence (String) : frequence de cotisation
 * - nbMembres (int) : nombre de membres
 * - monRang (int) : rang de l'utilisatrice dans la tontine
 * - dateDebut (LocalDate) : date de debut
 * - statut (String) : statut courant de l'objet
 * - cumulVerse (long) : cumul verse
 * - cumulRecu (long) : cumul recu
 * - tourCourant (int) : tour en cours
 */
public record TontineDto(
        UUID id,
        String nom,
        long montantCotisation,
        String frequence,
        int nbMembres,
        int monRang,
        LocalDate dateDebut,
        String statut,
        long cumulVerse,
        long cumulRecu,
        int tourCourant
) {}
