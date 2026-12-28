package bf.noodo.api.dto;

/**
 * Point de serie periodique d'un rapport (recettes, depenses, resultat net).
 * Proprietes utilisees :
 * - periode (String) : periode concernee (mois ou date)
 * - recettes (long) : total des recettes
 * - depenses (long) : total des depenses
 * - resultatNet (long) : recettes moins depenses
 */
public record RapportPointDto(String periode, long recettes, long depenses, long resultatNet) {}
