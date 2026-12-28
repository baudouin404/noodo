package bf.noodo.api.dto;

import java.util.List;

/**
 * Rapport detaille complet : resume, comparaison, evolution et repartition par categorie.
 * Proprietes utilisees :
 * - resume (RapportResumeDto) : resume de la periode
 * - comparaison (RapportResumeDto) : resume de la periode precedente
 * - evolution (List<RapportPointDto>) : serie d'evolution
 * - categories (List<RapportCategorieDto>) : repartition par categorie
 */
public record RapportDetailleDto(
        RapportResumeDto resume,
        RapportResumeDto comparaison,
        List<RapportPointDto> evolution,
        List<RapportCategorieDto> categories
) {}
