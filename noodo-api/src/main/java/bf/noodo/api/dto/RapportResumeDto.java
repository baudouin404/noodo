package bf.noodo.api.dto;

import java.time.LocalDate;

/**
 * Resume d'un rapport sur une periode (recettes, depenses, resultat net, nombre d'operations).
 * Proprietes utilisees :
 * - periode (String) : periode concernee (mois ou date)
 * - du (LocalDate) : borne inferieure de la periode
 * - au (LocalDate) : borne superieure de la periode
 * - fuseau (String) : fuseau horaire du compte
 * - destination (String) : destination comptable (ACTIVITE ou FOYER)
 * - recettes (long) : total des recettes
 * - depenses (long) : total des depenses
 * - resultatNet (long) : recettes moins depenses
 * - nombreOperations (long) : nombre d'operations de la periode
 */
public record RapportResumeDto(
        String periode,
        LocalDate du,
        LocalDate au,
        String fuseau,
        String destination,
        long recettes,
        long depenses,
        long resultatNet,
        long nombreOperations
) {}
