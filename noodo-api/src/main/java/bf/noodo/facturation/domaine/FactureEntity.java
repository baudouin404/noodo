package bf.noodo.facturation.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Entite JPA representant une facture de vente ou d'achat.
 * Role : porte le sens, le numero, le tiers, les dates, les lignes, le total et l'etat (brouillon, emise, annulee).
 * Utilite : support du cycle de vie de la facture et du calcul des creances/dettes.
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - compteId (UUID) : identifiant du compte commercial
 * - sens (String) : sens (VENTE/ACHAT ou ENTREE/SORTIE)
 * - numero (String) : numero de piece/facture
 * - tiersId (UUID) : identifiant du tiers
 * - dateEmission (LocalDate) : date d'emission de la facture
 * - dateEcheance (LocalDate) : date d'echeance de la facture
 * - total (long) : montant total
 * - brouillon (boolean)
 * - annulee (boolean)
 * - lignes (List<LigneFactureEntity>) : lignes de facture
 * - creePar (UUID) : auteur de la creation
 * - creeLe (Instant) : date de creation
 */
@Entity
@Table(name = "facture")
public class FactureEntity {

    @Id
    private UUID id;

    @Column(name = "compte_id", nullable = false)
    private UUID compteId;

    @Column(nullable = false)
    private String sens;

    @Column(nullable = false)
    private String numero;

    @Column(name = "tiers_id", nullable = false)
    private UUID tiersId;

    @Column(name = "date_emission", nullable = false)
    private LocalDate dateEmission;

    @Column(name = "date_echeance", nullable = false)
    private LocalDate dateEcheance;

    @Column(nullable = false)
    private long total;

    @Column(nullable = false)
    private boolean brouillon;

    @Column(nullable = false)
    private boolean annulee;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "lignes", nullable = false, columnDefinition = "jsonb")
    private List<LigneFactureEntity> lignes;

    @Column(name = "cree_par", nullable = false)
    private UUID creePar;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    protected FactureEntity() {}

    public static FactureEntity creer(UUID id, UUID compteId, String sens, String numero, UUID tiersId,
                                      LocalDate dateEmission, LocalDate dateEcheance, long total,
                                      List<LigneFactureEntity> lignes, UUID creePar, Instant maintenant) {
        return creer(id, compteId, sens, numero, tiersId, dateEmission, dateEcheance, total, false, lignes, creePar, maintenant);
    }

    public static FactureEntity creer(UUID id, UUID compteId, String sens, String numero, UUID tiersId,
                                      LocalDate dateEmission, LocalDate dateEcheance, long total,
                                      boolean brouillon, List<LigneFactureEntity> lignes, UUID creePar, Instant maintenant) {
        FactureEntity facture = new FactureEntity();
        facture.id = id;
        facture.compteId = compteId;
        facture.sens = sens;
        facture.numero = numero.trim();
        facture.tiersId = tiersId;
        facture.dateEmission = dateEmission;
        facture.dateEcheance = dateEcheance;
        facture.total = total;
        facture.brouillon = brouillon;
        facture.annulee = false;
        facture.lignes = List.copyOf(lignes);
        facture.creePar = creePar;
        facture.creeLe = maintenant;
        return facture;
    }

    public void modifierBrouillon(LocalDate dateEmission, LocalDate dateEcheance, long total,
                                  List<LigneFactureEntity> lignes) {
        this.dateEmission = dateEmission;
        this.dateEcheance = dateEcheance;
        this.total = total;
        this.lignes = List.copyOf(lignes);
    }

    public void emettre() {
        this.brouillon = false;
    }

    public void annuler() {
        this.annulee = true;
    }

    public UUID getId() { return id; }
    public UUID getCompteId() { return compteId; }
    public String getSens() { return sens; }
    public String getNumero() { return numero; }
    public UUID getTiersId() { return tiersId; }
    public LocalDate getDateEmission() { return dateEmission; }
    public LocalDate getDateEcheance() { return dateEcheance; }
    public long getTotal() { return total; }
    public boolean isBrouillon() { return brouillon; }
    public boolean isAnnulee() { return annulee; }
    public List<LigneFactureEntity> getLignes() { return lignes; }
    public UUID getCreePar() { return creePar; }
    public Instant getCreeLe() { return creeLe; }
}
