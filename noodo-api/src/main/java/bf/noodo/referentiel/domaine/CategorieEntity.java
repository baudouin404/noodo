package bf.noodo.referentiel.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Entite JPA representant une categorie de recette ou de depense.
 * Role : porte le nom, le type, les indicateurs systeme/active et le compte proprietaire.
 * Utilite : classer les operations et alimenter les budgets et rapports.
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - compteId (UUID) : identifiant du compte commercial
 * - nom (String) : nom affiche
 * - type (String) : type metier (selon le contexte)
 * - systeme (boolean) : indique une categorie/entite fournie par le systeme
 * - active (boolean) : indique si l'element est actif
 * - creeLe (Instant) : date de creation
 */
@Entity
@Table(name = "categorie")
public class CategorieEntity {

    @Id
    private UUID id;

    @Column(name = "compte_id", nullable = false)
    private UUID compteId;

    @Column(nullable = false)
    private String nom;

    @Column(nullable = false)
    private String type;

    @Column(nullable = false)
    private boolean systeme;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    protected CategorieEntity() {}

    public static CategorieEntity creer(UUID id, UUID compteId, String nom, String type, Instant maintenant) {
        CategorieEntity c = new CategorieEntity();
        c.id = id;
        c.compteId = compteId;
        c.nom = nom.trim();
        c.type = type;
        c.systeme = false;
        c.active = true;
        c.creeLe = maintenant;
        return c;
    }

    public UUID getId() { return id; }
    public UUID getCompteId() { return compteId; }
    public String getNom() { return nom; }
    public String getType() { return type; }
    public boolean isSysteme() { return systeme; }
    public boolean isActive() { return active; }
}
