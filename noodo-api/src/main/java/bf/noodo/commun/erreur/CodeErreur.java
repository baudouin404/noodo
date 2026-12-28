package bf.noodo.commun.erreur;

import org.springframework.http.HttpStatus;

/**
 * Catalogue des erreurs de la partie 8.4 du dossier technique.
 */
public enum CodeErreur {
    VALIDATION(HttpStatus.UNPROCESSABLE_ENTITY, "Certaines informations sont incorrectes."),
    NON_AUTHENTIFIE(HttpStatus.UNAUTHORIZED, "Veuillez vous reconnecter."),
    INTERDIT(HttpStatus.FORBIDDEN, "Vous n’avez pas accès à cette action."),
    INTROUVABLE(HttpStatus.NOT_FOUND, "Élément introuvable."),
    IDENTIFIANTS_INVALIDES(HttpStatus.UNAUTHORIZED, "Téléphone ou mot de passe incorrect."),
    COMPTE_BLOQUE(HttpStatus.LOCKED, "Trop d’essais. Réessayez dans {mm:ss}."),
    COMPTE_SUSPENDU(HttpStatus.FORBIDDEN, "Votre compte est suspendu. Contactez l’assistance."),
    TEL_DEJA_UTILISE(HttpStatus.CONFLICT, "Ce numéro est déjà utilisé."),
    CONSENTEMENT_REQUIS(HttpStatus.UNPROCESSABLE_ENTITY, "Le consentement obligatoire est nécessaire."),
    JETON_INVALIDE(HttpStatus.UNAUTHORIZED, "Session expirée."),
    JETON_REUTILISE(HttpStatus.UNAUTHORIZED, "Session invalide, reconnectez-vous."),
    MFA_INVALIDE(HttpStatus.UNAUTHORIZED, "Code de vérification incorrect."),
    MDP_ACTUEL_INCORRECT(HttpStatus.UNPROCESSABLE_ENTITY, "Le mot de passe actuel est incorrect."),
    MDP_PROVISOIRE(HttpStatus.FORBIDDEN, "Changez votre mot de passe provisoire avant de continuer."),
    CODE_INVALIDE(HttpStatus.UNPROCESSABLE_ENTITY, "Code incorrect."),
    CODE_EXPIRE(HttpStatus.GONE, "Ce code a expiré."),
    TROP_D_ESSAIS(HttpStatus.LOCKED, "Trop d’essais, demandez un nouveau code."),
    MONTANT_INVALIDE(HttpStatus.UNPROCESSABLE_ENTITY, "Le montant doit être entre 1 et 2 000 000 F."),
    DATE_INVALIDE(HttpStatus.UNPROCESSABLE_ENTITY, "La date n’est pas valide."),
    CATEGORIE_TYPE_INCOHERENT(HttpStatus.UNPROCESSABLE_ENTITY, "Cette catégorie ne convient pas à ce type."),
    CATEGORIE_EXISTANTE(HttpStatus.CONFLICT, "Cette catégorie existe déjà."),
    CATEGORIE_SYSTEME(HttpStatus.FORBIDDEN, "Cette catégorie est réservée."),
    OPERATION_DEJA_ANNULEE(HttpStatus.CONFLICT, "Cette opération est déjà annulée."),
    VERSION_CONFLIT(HttpStatus.CONFLICT, "Cette opération a changé. Rechargez-la avant de la corriger."),
    MOTIF_REQUIS(HttpStatus.UNPROCESSABLE_ENTITY, "Indiquez le motif de la correction."),
    OPERATION_LIEE_REGLEMENT(HttpStatus.CONFLICT, "Annulez plutôt le règlement de la facture."),
    OPERATION_IMMUABLE(HttpStatus.CONFLICT, "Une opération confirmée ne peut pas être modifiée."),
    OPERATION_NON_SUPPRIMABLE(HttpStatus.CONFLICT, "Une opération ne peut pas être supprimée."),
    TABLE_APPEND_ONLY(HttpStatus.CONFLICT, "Cet historique ne peut pas être modifié."),
    FICHIER_TROP_GROS(HttpStatus.PAYLOAD_TOO_LARGE, "Le fichier dépasse 3 Mo."),
    TYPE_NON_SUPPORTE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Format non accepté."),
    LIMITE_PIECES(HttpStatus.CONFLICT, "3 pièces maximum."),
    PIECE_INTROUVABLE(HttpStatus.NOT_FOUND, "Pièce introuvable."),
    FACTURE_NON_MODIFIABLE(HttpStatus.CONFLICT, "Cette facture ne peut plus être modifiée."),
    FACTURE_NON_BROUILLON(HttpStatus.CONFLICT, "Cette facture est déjà émise."),
    FACTURE_AVEC_REGLEMENT(HttpStatus.CONFLICT, "Cette facture a des règlements."),
    FACTURE_SOLDEE(HttpStatus.CONFLICT, "Cette facture est déjà soldée."),
    FACTURE_BROUILLON(HttpStatus.CONFLICT, "Émettez d’abord la facture."),
    REGLEMENT_SUPERIEUR_AU_RESTE(HttpStatus.UNPROCESSABLE_ENTITY, "Le montant dépasse le reste à payer. Réglez le reste."),
    REGLEMENT_DEJA_ANNULE(HttpStatus.CONFLICT, "Règlement déjà annulé."),
    ECHEANCE_INVALIDE(HttpStatus.UNPROCESSABLE_ENTITY, "L’échéance doit être après l’émission."),
    LIGNES_INVALIDES(HttpStatus.UNPROCESSABLE_ENTITY, "Vérifiez les lignes de la facture."),
    BUDGET_EXISTANT(HttpStatus.CONFLICT, "Un budget existe déjà pour cette catégorie et ce mois."),
    LIMITE_OFFRE_ATTEINTE(HttpStatus.PAYMENT_REQUIRED, "Limite de l’offre gratuite atteinte. Passez à Premium."),
    PREMIUM_REQUIS(HttpStatus.FORBIDDEN, "Cette fonction est réservée à Premium."),
    NOEUD_SUSPENDU(HttpStatus.CONFLICT, "Ce Nœud est en lecture seule (offre gratuite)."),
    TIERS_TYPE_INCOHERENT(HttpStatus.UNPROCESSABLE_ENTITY, "Ce tiers ne convient pas à ce type de facture."),
    REFERENCE_EXISTANTE(HttpStatus.CONFLICT, "Cette référence existe déjà pour ce fournisseur."),
    FACTURE_ACHAT(HttpStatus.CONFLICT, "Cette action concerne les factures clients."),
    PERIODE_INVALIDE(HttpStatus.UNPROCESSABLE_ENTITY, "Période invalide (366 jours max)."),
    NOEUD_CLOS(HttpStatus.CONFLICT, "Ce Nœud est clos."),
    RANG_INVALIDE(HttpStatus.UNPROCESSABLE_ENTITY, "Votre rang dépasse le nombre de membres."),
    TOUR_INVALIDE(HttpStatus.UNPROCESSABLE_ENTITY, "Tour invalide."),
    COTISATION_EXISTANTE(HttpStatus.CONFLICT, "Cotisation déjà enregistrée pour ce tour."),
    TONTINE_TERMINEE(HttpStatus.CONFLICT, "Tontine terminée."),
    DEFI_EXISTANT(HttpStatus.CONFLICT, "Un défi existe déjà cette semaine."),
    SEMAINE_INVALIDE(HttpStatus.UNPROCESSABLE_ENTITY, "La semaine doit commencer un lundi."),
    DEFI_NON_ACTIF(HttpStatus.CONFLICT, "Ce défi n’est plus actif."),
    LOT_TROP_GRAND(HttpStatus.PAYLOAD_TOO_LARGE, "50 opérations maximum par envoi."),
    CLE_IDEMPOTENCE_REQUISE(HttpStatus.BAD_REQUEST, "Clé d’idempotence manquante."),
    CONFLIT_INTROUVABLE(HttpStatus.NOT_FOUND, "Conflit introuvable."),
    DEMANDE_EXISTANTE(HttpStatus.CONFLICT, "Une demande est déjà en cours."),
    DEMANDE_NON_ANNULABLE(HttpStatus.CONFLICT, "Cette demande ne peut plus être annulée."),
    DEMANDE_EN_RETRACTATION(HttpStatus.CONFLICT, "Délai de rétractation en cours."),
    DEJA_PREMIUM(HttpStatus.CONFLICT, "Vous êtes déjà Premium."),
    EXPORT_PERSONNEL_INTERDIT(HttpStatus.FORBIDDEN, "L’export des données personnelles n’est pas disponible."),
    DEJA_TRAITE(HttpStatus.CONFLICT, "Déjà traité."),
    CLE_INCONNUE(HttpStatus.NOT_FOUND, "Réglage inconnu."),
    FONCTIONNALITE_INACTIVE(HttpStatus.NOT_IMPLEMENTED, "Fonction non disponible."),
    SIGNATURE_INVALIDE(HttpStatus.UNAUTHORIZED, "Signature invalide."),
    LIMITE_DEBIT(HttpStatus.TOO_MANY_REQUESTS, "Trop de demandes. Patientez."),
    ERREUR_INTERNE(HttpStatus.INTERNAL_SERVER_ERROR, "Une erreur est survenue. Réessayez."),
    IDEMPOTENCE_CONFLIT(HttpStatus.UNPROCESSABLE_ENTITY, "Même clé utilisée avec un autre contenu."),
    OPERATION_INTROUVABLE(HttpStatus.NOT_FOUND, "Opération introuvable."),
    FACTURE_INTROUVABLE(HttpStatus.NOT_FOUND, "Facture introuvable."),
    SESSION_INTROUVABLE(HttpStatus.NOT_FOUND, "Appareil introuvable."),
    TIERS_INTROUVABLE(HttpStatus.NOT_FOUND, "Client ou fournisseur introuvable."),
    ID_DEJA_UTILISE(HttpStatus.CONFLICT, "Cet identifiant est déjà utilisé.");

    private final HttpStatus httpStatus;
    private final String messageDefaut;

    CodeErreur(HttpStatus httpStatus, String messageDefaut) {
        this.httpStatus = httpStatus;
        this.messageDefaut = messageDefaut;
    }

    public HttpStatus httpStatus() {
        return httpStatus;
    }

    public String messageDefaut() {
        return messageDefaut;
    }
}
