package bf.noodo.auth.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Entite JPA representant un utilisateur (proprietaire, employe, administrateur ou support).
 * Role : porte l'identite, le telephone, le hash du mot de passe, le role, l'etat actif, le mot de passe provisoire,
 * le compteur d'echecs/blocage, le secret MFA chiffre et la version de session.
 * Utilite : supporte l'authentification, le verrouillage apres echecs et l'invalidation des sessions.
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - compteId (UUID) : identifiant du compte commercial
 * - role (String) : role de l'utilisateur
 * - nom (String) : nom affiche
 * - telephone (String) : numero de telephone
 * - mdpHash (String)
 * - mfaSecret (String)
 * - mfaActif (boolean)
 * - echecsConsecutifs (int)
 * - bloqueJusqua (Instant)
 * - mdpProvisoire (boolean) : indique si un changement de mot de passe est impose
 * - sessionVersion (int)
 * - actif (boolean) : indique si l'element est actif
 * - derniereConnexion (Instant)
 * - creeLe (Instant) : date de creation
 */
@Entity
@Table(name = "utilisateur")
public class UtilisateurEntity {

    @Id
    private UUID id;

    @Column(name = "compte_id")
    private UUID compteId;

    @Column(nullable = false)
    private String role;

    @Column(nullable = false)
    private String nom;

    @Column(unique = true)
    private String telephone;

    @Column(name = "mdp_hash", nullable = false)
    private String mdpHash;

    @Column(name = "mfa_secret")
    private String mfaSecret;

    @Column(name = "mfa_actif", nullable = false)
    private boolean mfaActif;

    @Column(name = "echecs_consecutifs", nullable = false)
    private int echecsConsecutifs;

    @Column(name = "bloque_jusqua")
    private Instant bloqueJusqua;

    @Column(name = "mdp_provisoire", nullable = false)
    private boolean mdpProvisoire;

    @Column(name = "session_version", nullable = false)
    private int sessionVersion;

    @Column(nullable = false)
    private boolean actif;

    @Column(name = "derniere_connexion")
    private Instant derniereConnexion;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    protected UtilisateurEntity() {}

    public static UtilisateurEntity nouvelleProprietaire(UUID id, UUID compteId, String nom,
                                                         String telephone, String mdpHash, Instant maintenant) {
        UtilisateurEntity u = new UtilisateurEntity();
        u.id = id;
        u.compteId = compteId;
        u.role = "PROPRIETAIRE";
        u.nom = nom;
        u.telephone = telephone;
        u.mdpHash = mdpHash;
        u.echecsConsecutifs = 0;
        u.mdpProvisoire = false;
        u.actif = true;
        u.creeLe = maintenant;
        return u;
    }

    public static UtilisateurEntity nouvelAdministrateur(UUID id, String nom, String telephone,
                                                         String mdpHash, String mfaSecret, Instant maintenant) {
        UtilisateurEntity u = new UtilisateurEntity();
        u.id = id;
        u.role = "ADMIN";
        u.nom = nom;
        u.telephone = telephone;
        u.mdpHash = mdpHash;
        u.mfaSecret = mfaSecret;
        u.mfaActif = true;
        u.echecsConsecutifs = 0;
        u.mdpProvisoire = true;
        u.actif = true;
        u.creeLe = maintenant;
        return u;
    }

    public UUID getId() { return id; }
    public UUID getCompteId() { return compteId; }
    public String getRole() { return role; }
    public String getNom() { return nom; }
    public String getTelephone() { return telephone; }
    public String getMdpHash() { return mdpHash; }
    public String getMfaSecret() { return mfaSecret; }
    public boolean isMfaActif() { return mfaActif; }
    public int getEchecsConsecutifs() { return echecsConsecutifs; }
    public Instant getBloqueJusqua() { return bloqueJusqua; }
    public boolean isMdpProvisoire() { return mdpProvisoire; }
    public int getSessionVersion() { return sessionVersion; }
    public boolean isActif() { return actif; }

    public void changerMotDePasse(String nouveauHash) {
        this.mdpHash = nouveauHash;
        this.mdpProvisoire = false;
    }

    public void invaliderSessions() {
        this.sessionVersion++;
    }

    public void enregistrerEchec(Instant maintenant, int maxEchecs, long blocageMinutes) {
        this.echecsConsecutifs += 1;
        if (this.echecsConsecutifs >= maxEchecs) {
            this.bloqueJusqua = maintenant.plusSeconds(blocageMinutes * 60);
        }
    }

    public void enregistrerSucces(Instant maintenant) {
        this.echecsConsecutifs = 0;
        this.bloqueJusqua = null;
        this.derniereConnexion = maintenant;
    }
}
