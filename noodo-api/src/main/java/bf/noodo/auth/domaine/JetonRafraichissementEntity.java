package bf.noodo.auth.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Entite JPA representant un jeton de rafraichissement (refresh token).
 * Role : stocke le hash du jeton, sa famille, sa date d'expiration, sa revocation et les metadonnees client.
 * Utilite : permet la rotation securisee des sessions et la detection de reutilisation frauduleuse.
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - utilisateurId (UUID)
 * - familleId (UUID)
 * - hash (String)
 * - appareil (String)
 * - expireLe (Instant) : date d'expiration
 * - revoqueLe (Instant)
 * - remplacePar (UUID)
 * - creeLe (Instant) : date de creation
 */
@Entity
@Table(name = "jeton_rafraichissement")
public class JetonRafraichissementEntity {

    @Id
    private UUID id;

    @Column(name = "utilisateur_id", nullable = false)
    private UUID utilisateurId;

    @Column(name = "famille_id", nullable = false)
    private UUID familleId;

    @Column(nullable = false, unique = true)
    private String hash;

    private String appareil;

    @Column(name = "expire_le", nullable = false)
    private Instant expireLe;

    @Column(name = "revoque_le")
    private Instant revoqueLe;

    @Column(name = "remplace_par")
    private UUID remplacePar;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    protected JetonRafraichissementEntity() {}

    public static JetonRafraichissementEntity creer(UUID id, UUID utilisateurId, UUID familleId,
                                                    String hash, String appareil, Instant expireLe, Instant maintenant) {
        JetonRafraichissementEntity j = new JetonRafraichissementEntity();
        j.id = id;
        j.utilisateurId = utilisateurId;
        j.familleId = familleId;
        j.hash = hash;
        j.appareil = appareil;
        j.expireLe = expireLe;
        j.creeLe = maintenant;
        return j;
    }

    public UUID getId() { return id; }
    public UUID getUtilisateurId() { return utilisateurId; }
    public UUID getFamilleId() { return familleId; }
    public Instant getExpireLe() { return expireLe; }
    public Instant getRevoqueLe() { return revoqueLe; }

    public void revoquer(Instant maintenant, UUID remplaceParId) {
        this.revoqueLe = maintenant;
        this.remplacePar = remplaceParId;
    }
}
