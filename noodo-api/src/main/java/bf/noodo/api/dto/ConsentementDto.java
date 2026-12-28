package bf.noodo.api.dto;

import java.time.Instant;

/**
 * Consentement enregistre (type, acceptation, version du texte, date).
 * Proprietes utilisees :
 * - type (String) : type metier (selon le contexte)
 * - accepte (boolean) : indique si le consentement est accorde
 * - versionTexte (String) : version du texte de consentement
 * - donneLe (Instant) : date de recueil du consentement
 */
public record ConsentementDto(String type, boolean accepte, String versionTexte, Instant donneLe) {}
