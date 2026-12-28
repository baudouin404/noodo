package bf.noodo.api.dto;

import java.math.BigDecimal;

/**
 * Alerte de suivi budgetaire (type, categorie, pourcentage atteint).
 * Proprietes utilisees :
 * - type (String) : type metier (selon le contexte)
 * - categorie (String) : categorie associee
 * - pct (BigDecimal) : pourcentage atteint
 */
public record AlerteDto(String type, String categorie, BigDecimal pct) {}
