package bf.noodo.api.dto;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Noeud d'epargne (objectif) avec cible, epargne courante, pourcentage, date cible et statut.
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - nom (String) : nom affiche
 * - cible (long) : montant ou valeur cible
 * - epargne (long) : montant actuellement epargne
 * - pct (int) : pourcentage atteint
 * - dateCible (LocalDate) : date cible de l'objectif
 * - statut (String) : statut courant de l'objet
 */
public record NoeudDto(
        UUID id,
        String nom,
        long cible,
        long epargne,
        int pct,
        LocalDate dateCible,
        String statut
) {}
