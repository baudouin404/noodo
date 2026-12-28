package bf.noodo.tiers.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Entite JPA representant un client ou un fournisseur.
 * Role : porte le nom, le type (CLIENT/FOURNISSEUR), le telephone, l'adresse et l'etat d'archivage.
 * Utilite : relier les factures/operations a un tiers et calculer les soldes dus.
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - compteId (UUID) : identifiant du compte commercial
 * - type (String) : type metier (selon le contexte)
 * - nom (String) : nom affiche
 * - telephone (String) : numero de telephone
 * - adresse (String) : adresse postale
 * - archive (boolean) : indique si le tiers est archive
 * - creeLe (Instant) : date de creation
 */
@Entity
@Table(name = "tiers")
public class TiersEntity {

    @Id
    private UUID id;

    @Column(name = "compte_id", nullable = false)
    private UUID compteId;

    @Column(nullable = false)
    private String type;

    @Column(nullable = false)
    private String nom;

    private String telephone;
    private String adresse;

    @Column(nullable = false)
    private boolean archive;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    protected TiersEntity() {}

    public static TiersEntity creer(UUID id, UUID compteId, String type, String nom,
                                    String telephone, String adresse, Instant maintenant) {
        TiersEntity tiers = new TiersEntity();
        tiers.id = id;
        tiers.compteId = compteId;
        tiers.type = type;
        tiers.nom = nom.trim();
        tiers.telephone = normaliser(telephone);
        tiers.adresse = normaliser(adresse);
        tiers.archive = false;
        tiers.creeLe = maintenant;
        return tiers;
    }

    public void modifier(String nom, String telephone, String adresse) {
        this.nom = nom.trim();
        this.telephone = normaliser(telephone);
        this.adresse = normaliser(adresse);
    }

    public void definirArchive(boolean archive) {
        this.archive = archive;
    }

    private static String normaliser(String valeur) {
        return valeur == null || valeur.isBlank() ? null : valeur.trim();
    }

    public UUID getId() { return id; }
    public UUID getCompteId() { return compteId; }
    public String getType() { return type; }
    public String getNom() { return nom; }
    public String getTelephone() { return telephone; }
    public String getAdresse() { return adresse; }
    public boolean isArchive() { return archive; }
    public Instant getCreeLe() { return creeLe; }
}
