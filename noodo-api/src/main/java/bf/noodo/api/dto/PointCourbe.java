package bf.noodo.api.dto;

import java.time.LocalDate;

/**
 * Point d'evolution quotidien du cumul pour la courbe du tableau de bord.
 * Proprietes utilisees :
 * - jour (LocalDate) : jour de la courbe
 * - cumul (long) : cumul a cette date
 */
public record PointCourbe(LocalDate jour, long cumul) {}
