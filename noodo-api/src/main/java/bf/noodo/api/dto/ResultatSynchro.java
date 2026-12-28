package bf.noodo.api.dto;

import java.util.UUID;

/**
 * Resultat du traitement d'un element de synchronisation (statut, code, etat serveur).
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - resultat (String) : resultat de synchronisation (creee, deja presente, conflit...)
 * - code (String) : code machine exploitable
 * - serveur (OperationDto) : etat serveur de reference en cas de conflit
 */
public record ResultatSynchro(UUID id, String resultat, String code, OperationDto serveur) {}
