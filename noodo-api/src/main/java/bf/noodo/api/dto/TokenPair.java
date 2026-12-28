package bf.noodo.api.dto;

/**
 * Reponse de session contenant le jeton d'acces, sa duree de vie et l'utilisateur authentifie.
 * Proprietes utilisees :
 * - accessToken (String) : jeton d'acces JWT ES256
 * - expiresIn (int) : duree de validite du jeton en secondes
 * - utilisateur (UtilisateurDto) : utilisateur authentifie
 */
public record TokenPair(String accessToken, int expiresIn, UtilisateurDto utilisateur) {}
