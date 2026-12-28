package bf.noodo.api.dto;

/**
 * Agregat du profil : utilisateur, compte et droits d'offre.
 * Proprietes utilisees :
 * - utilisateur (UtilisateurDto) : utilisateur authentifie
 * - compte (CompteDto) : compte commercial
 * - droits (DroitsDto) : droits et quotas de l'offre
 */
public record ProfilDto(UtilisateurDto utilisateur, CompteDto compte, DroitsDto droits) {}
