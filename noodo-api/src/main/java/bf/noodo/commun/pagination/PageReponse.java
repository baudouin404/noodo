package bf.noodo.commun.pagination;

import java.util.List;

/**
 * Enveloppe de pagination standard (partie 8.1).
 */
public record PageReponse<T>(List<T> contenu, int page, int taille, long total) {}
