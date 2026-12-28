package bf.noodo.journal.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Entite JPA representant une operation financiere (recette ou depense).
 * Role : porte l'identifiant, le compte, le type, la destination (ACTIVITE/FOYER), le montant, la categorie,
 * le moyen, la date, le tiers, la quantite/unite, le statut, les liens de correction/annulation et la version.
 * Utilite : element central du journal financier et des rapports.
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - compteId (UUID) : identifiant du compte commercial
 * - type (String) : type metier (selon le contexte)
 * - destination (String) : destination comptable (ACTIVITE ou FOYER)
 * - montant (long) : montant en FCFA
 * - categorieId (UUID) : identifiant de la categorie
 * - moyen (String) : moyen de paiement (ESPECES, MOBILE_MONEY, AUTRE)
 * - dateOperation (LocalDate) : date de l'operation
 * - libelle (String) : libelle libre
 * - tiersId (UUID) : identifiant du tiers
 * - quantite (Integer) : quantite optionnelle
 * - uniteId (UUID) : identifiant de l'unite
 * - statut (String) : statut courant de l'objet
 * - estAnnulation (boolean) : indique une operation de contrepassation
 * - annulationDeId (UUID) : identifiant de l'operation annulee
 * - corrigeDeId (UUID) : identifiant de l'operation corrigee
 * - motif (String) : motif (annulation, correction, traitement)
 * - saisiPar (UUID) : utilisateur ayant saisi l'operation
 * - origine (String) : canal de saisie (WEB, HORS_LIGNE...)
 * - version (int) : version de l'objet (concurrence optimiste)
 * - creeLe (Instant) : date de creation
 * - recuLe (Instant)
 */
@Entity
@Table(name = "operation")
public class OperationEntity {

    @Id
    private UUID id;

    @Column(name = "compte_id", nullable = false)
    private UUID compteId;

    @Column(nullable = false)
    private String type;

    @Column(nullable = false)
    private String destination;

    @Column(nullable = false)
    private long montant;

    @Column(name = "categorie_id")
    private UUID categorieId;

    @Column(nullable = false)
    private String moyen;

    @Column(name = "date_operation", nullable = false)
    private LocalDate dateOperation;

    private String libelle;

    @Column(name = "tiers_id")
    private UUID tiersId;

    private Integer quantite;

    @Column(name = "unite_id")
    private UUID uniteId;

    @Column(nullable = false)
    private String statut;

    @Column(name = "est_annulation", nullable = false)
    private boolean estAnnulation;

    @Column(name = "annulation_de_id")
    private UUID annulationDeId;

    @Column(name = "corrige_de_id")
    private UUID corrigeDeId;

    private String motif;

    @Column(name = "saisi_par", nullable = false)
    private UUID saisiPar;

    @Column(nullable = false)
    private String origine;

    @Column(nullable = false)
    private int version;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    @Column(name = "recu_le", nullable = false)
    private Instant recuLe;

    protected OperationEntity() {}

    public static OperationEntity creer(UUID id, UUID compteId, String type, long montant, UUID categorieId,
                                        String moyen, LocalDate dateOperation, String libelle, UUID tiersId,
                                        Integer quantite, UUID uniteId, UUID saisiPar, String origine, Instant maintenant) {
        return creer(id, compteId, type, "ACTIVITE", montant, categorieId, moyen, dateOperation, libelle,
                tiersId, quantite, uniteId, saisiPar, origine, maintenant);
    }

    public static OperationEntity creer(UUID id, UUID compteId, String type, String destination, long montant,
                                        UUID categorieId, String moyen, LocalDate dateOperation, String libelle,
                                        UUID tiersId, Integer quantite, UUID uniteId, UUID saisiPar, String origine,
                                        Instant maintenant) {
        OperationEntity op = new OperationEntity();
        op.id = id;
        op.compteId = compteId;
        op.type = type;
        op.destination = destination;
        op.montant = montant;
        op.categorieId = categorieId;
        op.moyen = moyen;
        op.dateOperation = dateOperation;
        op.libelle = libelle;
        op.tiersId = tiersId;
        op.quantite = quantite;
        op.uniteId = uniteId;
        op.statut = "CONFIRMEE";
        op.estAnnulation = false;
        op.saisiPar = saisiPar;
        op.origine = origine;
        op.version = 1;
        op.creeLe = maintenant;
        op.recuLe = maintenant;
        return op;
    }

    public static OperationEntity contrepassation(UUID id, OperationEntity cible, String motif,
                                                  UUID saisiPar, Instant maintenant) {
        OperationEntity ann = creer(id, cible.compteId, cible.type, cible.destination, cible.montant, cible.categorieId,
                cible.moyen, cible.dateOperation, cible.libelle, cible.tiersId,
                cible.quantite, cible.uniteId, saisiPar, cible.origine, maintenant);
        ann.estAnnulation = true;
        ann.annulationDeId = cible.id;
        ann.motif = motif;
        return ann;
    }

    public OperationEntity marquerCorrigeDe(UUID ancienneId) {
        this.corrigeDeId = ancienneId;
        return this;
    }

    public void annuler() {
        this.statut = "ANNULEE";
        this.version += 1;
    }

    public UUID getId() { return id; }
    public UUID getCompteId() { return compteId; }
    public String getType() { return type; }
    public String getDestination() { return destination; }
    public long getMontant() { return montant; }
    public UUID getCategorieId() { return categorieId; }
    public String getMoyen() { return moyen; }
    public LocalDate getDateOperation() { return dateOperation; }
    public String getLibelle() { return libelle; }
    public UUID getTiersId() { return tiersId; }
    public Integer getQuantite() { return quantite; }
    public UUID getUniteId() { return uniteId; }
    public String getStatut() { return statut; }
    public boolean isEstAnnulation() { return estAnnulation; }
    public UUID getAnnulationDeId() { return annulationDeId; }
    public UUID getCorrigeDeId() { return corrigeDeId; }
    public String getMotif() { return motif; }
    public UUID getSaisiPar() { return saisiPar; }
    public String getOrigine() { return origine; }
    public int getVersion() { return version; }
    public Instant getCreeLe() { return creeLe; }
    public Instant getRecuLe() { return recuLe; }
}
