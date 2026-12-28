package bf.noodo.compte.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Entite JPA representant un compte commercial NOODO.
 * Role : porte le nom du commerce, l'activite, le fuseau, l'offre (GRATUIT/PREMIUM), le statut et les dates de creation/suspension.
 * Utilite : support de l'isolation multi-comptes, des quotas d'offre et de la suspension.
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - type (String) : type metier (selon le contexte)
 * - nomCommerce (String) : nom du commerce
 * - activite (String) : activite du commerce
 * - offre (String) : offre souscrite (GRATUIT ou PREMIUM)
 * - statut (String) : statut courant de l'objet
 * - fuseau (String) : fuseau horaire du compte
 * - creeLe (Instant) : date de creation
 */
@Entity
@Table(name = "compte")
public class CompteEntity {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String type;

    @Column(name = "nom_commerce")
    private String nomCommerce;

    private String activite;

    @Column(nullable = false)
    private String offre;

    @Column(nullable = false)
    private String statut;

    @Column(nullable = false)
    private String fuseau;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    protected CompteEntity() {}

    public static CompteEntity nouveauCompteUtilisatrice(UUID id, String nomCommerce, String activite, Instant maintenant) {
        CompteEntity c = new CompteEntity();
        c.id = id;
        c.type = "UTILISATRICE";
        c.nomCommerce = nomCommerce;
        c.activite = activite;
        c.offre = "GRATUIT";
        c.statut = "ACTIF";
        c.fuseau = "Africa/Ouagadougou";
        c.creeLe = maintenant;
        return c;
    }

    public UUID getId() { return id; }
    public String getType() { return type; }
    public String getNomCommerce() { return nomCommerce; }
    public String getActivite() { return activite; }
    public String getOffre() { return offre; }
    public String getStatut() { return statut; }
    public String getFuseau() { return fuseau; }
    public boolean estSuspendu() { return "SUSPENDU".equals(statut); }
}
