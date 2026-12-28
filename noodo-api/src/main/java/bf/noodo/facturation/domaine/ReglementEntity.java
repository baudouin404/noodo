package bf.noodo.facturation.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Entite JPA representant un reglement de facture.
 * Role : porte le montant, le moyen, la date, l'etat d'annulation et l'operation comptable liee.
 * Utilite : suivre les encaissements/paiements et leur annulation.
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - compteId (UUID) : identifiant du compte commercial
 * - factureId (UUID)
 * - montant (long) : montant en FCFA
 * - moyen (String) : moyen de paiement (ESPECES, MOBILE_MONEY, AUTRE)
 * - dateReglement (LocalDate) : date du reglement
 * - operationId (UUID)
 * - annule (boolean) : indique si l'element est annule
 * - creeLe (Instant) : date de creation
 */
@Entity
@Table(name = "reglement")
public class ReglementEntity {

    @Id
    private UUID id;

    @Column(name = "compte_id", nullable = false)
    private UUID compteId;

    @Column(name = "facture_id", nullable = false)
    private UUID factureId;

    @Column(nullable = false)
    private long montant;

    @Column(nullable = false)
    private String moyen;

    @Column(name = "date_reglement", nullable = false)
    private LocalDate dateReglement;

    @Column(name = "operation_id", nullable = false)
    private UUID operationId;

    @Column(nullable = false)
    private boolean annule;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    protected ReglementEntity() {}

    public static ReglementEntity creer(UUID id, UUID compteId, UUID factureId, long montant,
                                        String moyen, LocalDate dateReglement, UUID operationId,
                                        Instant maintenant) {
        ReglementEntity reglement = new ReglementEntity();
        reglement.id = id;
        reglement.compteId = compteId;
        reglement.factureId = factureId;
        reglement.montant = montant;
        reglement.moyen = moyen;
        reglement.dateReglement = dateReglement;
        reglement.operationId = operationId;
        reglement.annule = false;
        reglement.creeLe = maintenant;
        return reglement;
    }

    public void annuler() {
        annule = true;
    }

    public UUID getId() { return id; }
    public UUID getCompteId() { return compteId; }
    public UUID getFactureId() { return factureId; }
    public long getMontant() { return montant; }
    public String getMoyen() { return moyen; }
    public LocalDate getDateReglement() { return dateReglement; }
    public UUID getOperationId() { return operationId; }
    public boolean isAnnule() { return annule; }
}
