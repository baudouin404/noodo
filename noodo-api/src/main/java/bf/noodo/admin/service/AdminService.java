package bf.noodo.admin.service;

import bf.noodo.api.dto.CompteAdminDto;
import bf.noodo.api.dto.ReglageDto;
import bf.noodo.commun.audit.AuditService;
import bf.noodo.commun.erreur.CodeErreur;
import bf.noodo.commun.erreur.RegleMetierException;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.commun.temps.HorlogeMetier;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.f4b6a3.uuid.UuidCreator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Service metier du back-office d'administration.
 * Role : agrege les indicateurs du tableau de bord, gere les comptes, les reglages globaux, les referentiels modeles,
 * les journaux d'audit/securite, les demandes de donnees (RGPD) et les decisions d'abonnement PREMIUM.
 * Utilite : regroupe les regles d'exploitation et trace les actions sensibles.
 * Proprietes utilisees :
 * - jdbc (JdbcTemplate)
 * - audit (AuditService)
 * - horloge (HorlogeMetier)
 * - objectMapper (ObjectMapper)
 * - passwordEncoder (PasswordEncoder)
 */
@Service
public class AdminService {

    public record Page<T>(List<T> items, int page, int size, long total) {}
    /**
     * Commande/DTO interne Dashboard utilise par l'API.
     * Proprietes utilisees :
     * - comptesActifs (long)
     * - comptesSuspendus (long)
     * - comptesPremium (long)
     * - demandesDonnees (long)
     * - abonnementsEnAttente (long)
     */
    public record Dashboard(long comptesActifs, long comptesSuspendus, long comptesPremium,
                            long demandesDonnees, long abonnementsEnAttente) {}
    /**
     * Commande/DTO interne CompteDetail utilise par l'API.
     * Proprietes utilisees :
     * - id (UUID) : identifiant technique
     * - nom (String) : nom affiche
     * - telephoneMasque (String) : telephone masque pour la confidentialite
     * - offre (String) : offre souscrite (GRATUIT ou PREMIUM)
     * - statut (String) : statut courant de l'objet
     * - creeLe (Instant) : date de creation
     * - derniereConnexion (Instant)
     * - bloque (boolean)
     */
    public record CompteDetail(UUID id, String nom, String telephoneMasque, String offre,
                               String statut, Instant creeLe, Instant derniereConnexion,
                               boolean bloque) {}
    /**
     * Commande/DTO interne JournalAudit utilise par l'API.
     * Proprietes utilisees :
     * - id (long) : identifiant technique
     * - acteurId (UUID)
     * - action (String)
     * - cibleType (String)
     * - cibleId (String) : identifiant de la cible
     * - creeLe (Instant) : date de creation
     */
    public record JournalAudit(long id, UUID acteurId, String action, String cibleType,
                               String cibleId, Instant creeLe) {}
    /**
     * Commande/DTO interne JournalSecurite utilise par l'API.
     * Proprietes utilisees :
     * - id (long) : identifiant technique
     * - utilisateurId (UUID)
     * - evenement (String)
     * - identifiant (String)
     * - creeLe (Instant) : date de creation
     */
    public record JournalSecurite(long id, UUID utilisateurId, String evenement,
                                  String identifiant, Instant creeLe) {}
    /**
     * Commande/DTO interne DemandeAdmin utilise par l'API.
     * Proprietes utilisees :
     * - id (UUID) : identifiant technique
     * - compteId (UUID) : identifiant du compte commercial
     * - nomCompte (String)
     * - telephoneMasque (String) : telephone masque pour la confidentialite
     * - type (String) : type metier (selon le contexte)
     * - statut (String) : statut courant de l'objet
     * - echeance (LocalDate)
     * - creeLe (Instant) : date de creation
     * - motifTraitement (String) : motif ou trace du traitement de la demande
     */
    public record DemandeAdmin(UUID id, UUID compteId, String nomCompte, String telephoneMasque,
                               String type, String statut, java.time.LocalDate echeance,
                               Instant creeLe, String motifTraitement) {}
    /**
     * Commande/DTO interne AbonnementAdmin utilise par l'API.
     * Proprietes utilisees :
     * - id (UUID) : identifiant technique
     * - compteId (UUID) : identifiant du compte commercial
     * - nomCompte (String)
     * - telephoneMasque (String) : telephone masque pour la confidentialite
     * - statut (String) : statut courant de l'objet
     * - debut (Instant)
     * - fin (Instant)
     * - prix (int)
     * - motifRefus (String) : motif de refus d'abonnement
     * - creeLe (Instant) : date de creation
     */
    public record AbonnementAdmin(UUID id, UUID compteId, String nomCompte, String telephoneMasque,
                                  String statut, Instant debut, Instant fin, int prix, String motifRefus,
                                  Instant creeLe) {}
    /**
     * Commande/DTO interne ReinitialisationMotDePasse utilise par l'API.
     * Proprietes utilisees :
     * - motDePasseTemporaire (String)
     */
    public record ReinitialisationMotDePasse(String motDePasseTemporaire) {}
    /**
     * Commande/DTO interne UniteAdmin utilise par l'API.
     * Proprietes utilisees :
     * - id (UUID) : identifiant technique
     * - libelle (String) : libelle libre
     * - active (boolean) : indique si l'element est actif
     * - version (int) : version de l'objet (concurrence optimiste)
     */
    public record UniteAdmin(UUID id, String libelle, boolean active, int version) {}
    /**
     * Commande/DTO interne CategorieModeleAdmin utilise par l'API.
     * Proprietes utilisees :
     * - id (UUID) : identifiant technique
     * - nom (String) : nom affiche
     * - type (String) : type metier (selon le contexte)
     * - typeActivite (String)
     * - active (boolean) : indique si l'element est actif
     * - version (int) : version de l'objet (concurrence optimiste)
     */
    public record CategorieModeleAdmin(UUID id, String nom, String type, String typeActivite,
                                       boolean active, int version) {}

    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final HorlogeMetier horloge;
    private final ObjectMapper objectMapper;
    private final PasswordEncoder passwordEncoder;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final char[] MOT_DE_PASSE_ALPHABET =
            "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789".toCharArray();

    public AdminService(JdbcTemplate jdbc, AuditService audit, HorlogeMetier horloge,
                        ObjectMapper objectMapper, PasswordEncoder passwordEncoder) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.horloge = horloge;
        this.objectMapper = objectMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public Dashboard dashboard() {
        return new Dashboard(
                count("SELECT count(*) FROM compte WHERE type='UTILISATRICE' AND statut='ACTIF'"),
                count("SELECT count(*) FROM compte WHERE type='UTILISATRICE' AND statut='SUSPENDU'"),
                count("SELECT count(*) FROM compte WHERE type='UTILISATRICE' AND offre='PREMIUM'"),
                count("SELECT count(*) FROM demande_donnees WHERE statut IN ('RECUE','EN_RETRACTATION','EN_COURS')"),
                count("SELECT count(*) FROM abonnement WHERE statut='EN_ATTENTE'"));
    }

    @Transactional(readOnly = true)
    public Page<CompteAdminDto> comptes(String recherche, String statut, int page, int size) {
        int pageSize = Math.max(1, Math.min(size, 100));
        int pageIndex = Math.max(0, page);
        String filtreNom = recherche == null ? "" : recherche.trim();
        String filtreStatut = statut == null ? "" : statut.trim();
        String where = " FROM compte c JOIN LATERAL (" +
                "SELECT u.telephone,u.derniere_connexion,u.bloque_jusqua FROM utilisateur u " +
                "WHERE u.compte_id=c.id AND u.role='PROPRIETAIRE' ORDER BY u.cree_le LIMIT 1) p ON true " +
                "WHERE c.type='UTILISATRICE' AND (?='' OR c.statut=?) " +
                "AND (?='' OR c.nom_commerce ILIKE '%'||?||'%' OR p.telephone LIKE '%'||?||'%')";
        long total = jdbc.queryForObject("SELECT count(*)" + where, Long.class,
                filtreStatut, filtreStatut, filtreNom, filtreNom, filtreNom);
        List<CompteAdminDto> items = jdbc.query(
                "SELECT c.id,c.nom_commerce,p.telephone,c.offre,c.statut,p.derniere_connexion,p.bloque_jusqua" +
                        where + " ORDER BY c.cree_le DESC LIMIT ? OFFSET ?",
                (rs, row) -> new CompteAdminDto(
                        rs.getObject("id", UUID.class),
                        rs.getString("nom_commerce"),
                        AuditService.masquerTelephone(rs.getString("telephone")),
                        rs.getString("offre"),
                        rs.getString("statut"),
                        rs.getTimestamp("derniere_connexion") == null ? null
                                : rs.getTimestamp("derniere_connexion").toInstant(),
                        rs.getTimestamp("bloque_jusqua") != null
                                && rs.getTimestamp("bloque_jusqua").toInstant().isAfter(horloge.maintenantUtc())),
                filtreStatut, filtreStatut, filtreNom, filtreNom, filtreNom, pageSize, pageIndex * pageSize);
        return new Page<>(items, pageIndex, pageSize, total);
    }

    @Transactional(readOnly = true)
    public CompteDetail compte(UUID id) {
        return jdbc.query("""
                SELECT c.id,c.nom_commerce,p.telephone,c.offre,c.statut,c.cree_le,
                       p.derniere_connexion,p.bloque_jusqua
                FROM compte c
                JOIN LATERAL (
                    SELECT u.telephone,u.derniere_connexion,u.bloque_jusqua FROM utilisateur u
                    WHERE u.compte_id=c.id AND u.role='PROPRIETAIRE' ORDER BY u.cree_le LIMIT 1
                ) p ON true
                WHERE c.id=? AND c.type='UTILISATRICE'
                """, rs -> {
            if (!rs.next()) {
                throw new RegleMetierException(CodeErreur.INTROUVABLE);
            }
            java.sql.Timestamp derniereConnexion = rs.getTimestamp("derniere_connexion");
            java.sql.Timestamp bloqueJusqua = rs.getTimestamp("bloque_jusqua");
            return new CompteDetail(
                    rs.getObject("id", UUID.class), rs.getString("nom_commerce"),
                    AuditService.masquerTelephone(rs.getString("telephone")), rs.getString("offre"),
                    rs.getString("statut"), rs.getTimestamp("cree_le").toInstant(),
                    derniereConnexion == null ? null : derniereConnexion.toInstant(),
                    bloqueJusqua != null && bloqueJusqua.toInstant().isAfter(horloge.maintenantUtc()));
        }, id);
    }

    @Transactional
    public void suspendreCompte(UUID id, boolean suspendu) {
        String statut = suspendu ? "SUSPENDU" : "ACTIF";
        int changes = jdbc.update("UPDATE compte SET statut=? WHERE id=? AND type='UTILISATRICE' " +
                        "AND statut IN ('ACTIF','SUSPENDU')", statut, id);
        if (changes == 0) {
            throw new RegleMetierException(CodeErreur.INTROUVABLE);
        }
        audit.tracer(suspendu ? "COMPTE_SUSPENDU" : "COMPTE_REACTIVE", "COMPTE", id,
                Map.of("statut", statut), null);
    }

    @Transactional(readOnly = true)
    public List<ReglageDto> reglages() {
        return jdbc.query("""
                SELECT r.cle,r.valeur,r.description,
                       COALESCE((SELECT max(v.version) FROM parametre_version v
                                 WHERE v.entite='REGLAGE' AND v.entite_id=r.cle),0) AS version
                FROM reglage r ORDER BY r.cle
                """, (rs, row) -> new ReglageDto(
                rs.getString("cle"), rs.getString("valeur"), rs.getString("description"), rs.getInt("version")));
    }

    @Transactional
    public ReglageDto modifierReglage(String cle, String valeur) {
        validerReglage(cle, valeur);
        String avant = jdbc.query("SELECT valeur FROM reglage WHERE cle=?", rs ->
                rs.next() ? rs.getString(1) : null, cle);
        if (avant == null) {
            throw new RegleMetierException(CodeErreur.CLE_INCONNUE);
        }
        int version = prochaineVersion("REGLAGE", cle);
        jdbc.update("UPDATE reglage SET valeur=?, modifie_le=?, modifie_par=? WHERE cle=?",
                valeur, java.sql.Timestamp.from(horloge.maintenantUtc()), acteurId(), cle);
        ajouterVersion("REGLAGE", cle, version, Map.of("valeur", avant), Map.of("valeur", valeur));
        audit.tracer("REGLAGE_MODIFIE", "REGLAGE", cle, Map.of("version", version), null);
        return jdbc.queryForObject("""
                SELECT cle,valeur,description,? AS version FROM reglage WHERE cle=?
                """, (rs, row) -> new ReglageDto(rs.getString("cle"), rs.getString("valeur"),
                rs.getString("description"), rs.getInt("version")), version, cle);
    }

    @Transactional(readOnly = true)
    public List<CategorieModeleAdmin> categoriesModeles() {
        return jdbc.query("""
                SELECT c.id,c.nom,c.type,c.type_activite,c.active,
                       COALESCE((SELECT max(v.version) FROM parametre_version v
                                 WHERE v.entite='CATEGORIE_MODELE' AND v.entite_id=c.id::text),0) AS version
                FROM categorie_modele c ORDER BY c.type,c.nom
                """, (rs, row) -> new CategorieModeleAdmin(rs.getObject("id", UUID.class),
                rs.getString("nom"), rs.getString("type"), rs.getString("type_activite"),
                rs.getBoolean("active"), rs.getInt("version")));
    }

    @Transactional
    public CategorieModeleAdmin creerCategorieModele(String nom, String type, String typeActivite) {
        validerCategorieModele(nom, type, typeActivite);
        UUID id = UuidCreator.getTimeOrderedEpoch();
        jdbc.update("INSERT INTO categorie_modele (id,nom,type,type_activite) VALUES (?,?,?,?)",
                id, nom.trim(), type, typeActivite);
        CategorieModeleAdmin apres = new CategorieModeleAdmin(id, nom.trim(), type, typeActivite, true, 1);
        ajouterVersion("CATEGORIE_MODELE", id.toString(), 1, null, apres);
        audit.tracer("CATEGORIE_MODELE_CREEE", "CATEGORIE_MODELE", id, Map.of(), null);
        return apres;
    }

    @Transactional
    public CategorieModeleAdmin modifierCategorieModele(UUID id, String nom, String type,
                                                        String typeActivite, boolean active) {
        validerCategorieModele(nom, type, typeActivite);
        CategorieModeleAdmin avant = jdbc.query("""
                SELECT id,nom,type,type_activite,active,
                       COALESCE((SELECT max(v.version) FROM parametre_version v
                                 WHERE v.entite='CATEGORIE_MODELE' AND v.entite_id=c.id::text),0) AS version
                FROM categorie_modele c WHERE id=?
                """, rs -> rs.next() ? new CategorieModeleAdmin(rs.getObject("id", UUID.class),
                rs.getString("nom"), rs.getString("type"), rs.getString("type_activite"),
                rs.getBoolean("active"), rs.getInt("version")) : null, id);
        if (avant == null) {
            throw new RegleMetierException(CodeErreur.INTROUVABLE);
        }
        int version = prochaineVersion("CATEGORIE_MODELE", id.toString());
        jdbc.update("UPDATE categorie_modele SET nom=?,type=?,type_activite=?,active=? WHERE id=?",
                nom.trim(), type, typeActivite, active, id);
        CategorieModeleAdmin apres = new CategorieModeleAdmin(id, nom.trim(), type, typeActivite, active, version);
        ajouterVersion("CATEGORIE_MODELE", id.toString(), version, avant, apres);
        audit.tracer("CATEGORIE_MODELE_MODIFIEE", "CATEGORIE_MODELE", id,
                Map.of("version", version), null);
        return apres;
    }

    @Transactional(readOnly = true)
    public List<UniteAdmin> unites() {
        return jdbc.query("""
                SELECT u.id,u.libelle,u.active,
                       COALESCE((SELECT max(v.version) FROM parametre_version v
                                 WHERE v.entite='UNITE' AND v.entite_id=u.id::text),0) AS version
                FROM unite u WHERE u.compte_id IS NULL ORDER BY u.libelle
                """, (rs, row) -> new UniteAdmin(rs.getObject("id", UUID.class),
                rs.getString("libelle"), rs.getBoolean("active"), rs.getInt("version")));
    }

    @Transactional
    public UniteAdmin creerUnite(String libelle) {
        validerLibelleUnite(libelle);
        UUID id = UuidCreator.getTimeOrderedEpoch();
        jdbc.update("INSERT INTO unite (id,compte_id,libelle) VALUES (?,NULL,?)", id, libelle.trim());
        UniteAdmin apres = new UniteAdmin(id, libelle.trim(), true, 1);
        ajouterVersion("UNITE", id.toString(), 1, null, apres);
        audit.tracer("UNITE_CREEE", "UNITE", id, Map.of(), null);
        return apres;
    }

    @Transactional
    public UniteAdmin modifierUnite(UUID id, String libelle, boolean active) {
        validerLibelleUnite(libelle);
        UniteAdmin avant = jdbc.query("""
                SELECT id,libelle,active,
                       COALESCE((SELECT max(v.version) FROM parametre_version v
                                 WHERE v.entite='UNITE' AND v.entite_id=u.id::text),0) AS version
                FROM unite u WHERE id=? AND compte_id IS NULL
                """, rs -> rs.next() ? new UniteAdmin(rs.getObject("id", UUID.class),
                rs.getString("libelle"), rs.getBoolean("active"), rs.getInt("version")) : null, id);
        if (avant == null) {
            throw new RegleMetierException(CodeErreur.INTROUVABLE);
        }
        int version = prochaineVersion("UNITE", id.toString());
        jdbc.update("UPDATE unite SET libelle=?,active=? WHERE id=? AND compte_id IS NULL",
                libelle.trim(), active, id);
        UniteAdmin apres = new UniteAdmin(id, libelle.trim(), active, version);
        ajouterVersion("UNITE", id.toString(), version, avant, apres);
        audit.tracer("UNITE_MODIFIEE", "UNITE", id, Map.of("version", version), null);
        return apres;
    }

    @Transactional(readOnly = true)
    public Page<JournalAudit> journalAudit(int page, int size) {
        int pageSize = Math.max(1, Math.min(size, 100));
        int pageIndex = Math.max(0, page);
        long total = count("SELECT count(*) FROM journal_audit");
        List<JournalAudit> items = jdbc.query("""
                SELECT id,acteur_id,action,cible_type,cible_id,cree_le FROM journal_audit
                ORDER BY cree_le DESC LIMIT ? OFFSET ?
                """, (rs, row) -> new JournalAudit(rs.getLong("id"),
                rs.getObject("acteur_id", UUID.class), rs.getString("action"),
                rs.getString("cible_type"), rs.getString("cible_id"),
                rs.getTimestamp("cree_le").toInstant()), pageSize, pageIndex * pageSize);
        return new Page<>(items, pageIndex, pageSize, total);
    }

    @Transactional(readOnly = true)
    public Page<JournalSecurite> journalSecurite(int page, int size) {
        int pageSize = Math.max(1, Math.min(size, 100));
        int pageIndex = Math.max(0, page);
        long total = count("SELECT count(*) FROM journal_securite");
        List<JournalSecurite> items = jdbc.query("""
                SELECT id,utilisateur_id,evenement,identifiant,cree_le FROM journal_securite
                ORDER BY cree_le DESC LIMIT ? OFFSET ?
                """, (rs, row) -> new JournalSecurite(rs.getLong("id"),
                rs.getObject("utilisateur_id", UUID.class), rs.getString("evenement"),
                rs.getString("identifiant"), rs.getTimestamp("cree_le").toInstant()), pageSize, pageIndex * pageSize);
        return new Page<>(items, pageIndex, pageSize, total);
    }

    @Transactional(readOnly = true)
    public List<DemandeAdmin> demandesDonnees() {
        return jdbc.query("""
                SELECT d.id,d.compte_id,c.nom_commerce,p.telephone,d.type,d.statut,
                       d.echeance,d.cree_le,d.motif_traitement
                FROM demande_donnees d
                JOIN compte c ON c.id=d.compte_id
                JOIN LATERAL (SELECT u.telephone FROM utilisateur u WHERE u.compte_id=c.id
                             AND u.role='PROPRIETAIRE' ORDER BY u.cree_le LIMIT 1) p ON true
                ORDER BY d.cree_le DESC LIMIT 200
                """, (rs, row) -> new DemandeAdmin(rs.getObject("id", UUID.class),
                rs.getObject("compte_id", UUID.class), rs.getString("nom_commerce"),
                AuditService.masquerTelephone(rs.getString("telephone")), rs.getString("type"),
                rs.getString("statut"), rs.getDate("echeance").toLocalDate(),
                rs.getTimestamp("cree_le").toInstant(), rs.getString("motif_traitement")));
    }

    @Transactional
    public DemandeAdmin traiterDemandeDonnees(UUID id) {
        UUID administrateur = acteurId();
        DemandeAdmin demande = jdbc.query("""
                SELECT d.id,d.compte_id,c.nom_commerce,p.telephone,d.type,d.statut,
                       d.echeance,d.cree_le,d.motif_traitement
                FROM demande_donnees d
                JOIN compte c ON c.id=d.compte_id
                JOIN LATERAL (SELECT u.telephone FROM utilisateur u WHERE u.compte_id=c.id
                             AND u.role='PROPRIETAIRE' ORDER BY u.cree_le LIMIT 1) p ON true
                WHERE d.id=? FOR UPDATE OF d
                """, rs -> rs.next() ? new DemandeAdmin(
                rs.getObject("id", UUID.class), rs.getObject("compte_id", UUID.class),
                rs.getString("nom_commerce"), AuditService.masquerTelephone(rs.getString("telephone")),
                rs.getString("type"), rs.getString("statut"), rs.getDate("echeance").toLocalDate(),
                rs.getTimestamp("cree_le").toInstant(), rs.getString("motif_traitement")) : null, id);
        if (demande == null) {
            throw new RegleMetierException(CodeErreur.INTROUVABLE);
        }
        if (!List.of("RECUE", "EN_COURS").contains(demande.statut())) {
            throw new RegleMetierException(CodeErreur.DEJA_TRAITE);
        }
        String motif = "EXPORT".equals(demande.type())
                ? "Refusé : l’export des données personnelles n’est pas disponible (EX-31)."
                : "Compte anonymisé à la demande ; historique financier conservé.";
        if ("SUPPRESSION".equals(demande.type())) {
            anonymiserCompte(demande.compteId(), administrateur);
        }
        jdbc.update("""
                UPDATE demande_donnees
                SET statut=?,motif_traitement=?,traitee_le=?,traitee_par=?
                WHERE id=?
                """, "EXPORT".equals(demande.type()) ? "REFUSEE" : "TRAITEE",
                motif, java.sql.Timestamp.from(horloge.maintenantUtc()), administrateur, id);
        audit.tracer("DEMANDE_DONNEES_TRAITEE", "DEMANDE_DONNEES", id,
                Map.of("type", demande.type(), "statut",
                        "EXPORT".equals(demande.type()) ? "REFUSEE" : "TRAITEE"), null);
        return jdbc.queryForObject("""
                SELECT d.id,d.compte_id,c.nom_commerce,p.telephone,d.type,d.statut,
                       d.echeance,d.cree_le,d.motif_traitement
                FROM demande_donnees d JOIN compte c ON c.id=d.compte_id
                JOIN LATERAL (SELECT u.telephone FROM utilisateur u WHERE u.compte_id=c.id
                             AND u.role='PROPRIETAIRE' ORDER BY u.cree_le LIMIT 1) p ON true
                WHERE d.id=?
                """, (rs, row) -> new DemandeAdmin(
                rs.getObject("id", UUID.class), rs.getObject("compte_id", UUID.class),
                rs.getString("nom_commerce"), AuditService.masquerTelephone(rs.getString("telephone")),
                rs.getString("type"), rs.getString("statut"), rs.getDate("echeance").toLocalDate(),
                rs.getTimestamp("cree_le").toInstant(), rs.getString("motif_traitement")), id);
    }

    @Transactional
    public ReinitialisationMotDePasse reinitialiserMotDePasse(UUID compteId, String motif) {
        UUID administrateur = acteurId();
        if (motif == null || motif.isBlank() || motif.length() > 250) {
            throw new RegleMetierException(CodeErreur.MOTIF_REQUIS);
        }
        UUID utilisateurId = jdbc.query("""
                SELECT u.id
                FROM compte c JOIN utilisateur u ON u.compte_id=c.id
                WHERE c.id=? AND c.type='UTILISATRICE' AND c.statut='ACTIF'
                  AND u.role='PROPRIETAIRE' AND u.actif=true
                FOR UPDATE OF u
                """, rs -> rs.next() ? rs.getObject("id", UUID.class) : null, compteId);
        if (utilisateurId == null) {
            throw new RegleMetierException(CodeErreur.INTROUVABLE);
        }
        String temporaire = genererMotDePasseTemporaire();
        Instant maintenant = horloge.maintenantUtc();
        int misAJour = jdbc.update("""
                UPDATE utilisateur
                SET mdp_hash=?,mdp_provisoire=true,session_version=session_version+1,
                    echecs_consecutifs=0,bloque_jusqua=NULL
                WHERE id=? AND role='PROPRIETAIRE' AND actif=true
                """, passwordEncoder.encode(temporaire), utilisateurId);
        if (misAJour != 1) {
            throw new RegleMetierException(CodeErreur.INTROUVABLE);
        }
        jdbc.update("UPDATE jeton_rafraichissement SET revoque_le=COALESCE(revoque_le, ?) " +
                        "WHERE utilisateur_id=?",
                java.sql.Timestamp.from(maintenant), utilisateurId);
        jdbc.update("UPDATE reinitialisation_mdp SET utilise_le=COALESCE(utilise_le, ?) " +
                        "WHERE utilisateur_id=?",
                java.sql.Timestamp.from(maintenant), utilisateurId);
        audit.tracer("MOT_DE_PASSE_REINITIALISE_ADMIN", "COMPTE", compteId,
                Map.of("motif", motif.trim()), null);
        audit.tracerSecurite(utilisateurId, "MDP_REINITIALISE", null, null, null);
        return new ReinitialisationMotDePasse(temporaire);
    }

    private void anonymiserCompte(UUID compteId, UUID administrateur) {
        List<UUID> utilisateurs = jdbc.query(
                "SELECT id FROM utilisateur WHERE compte_id=? FOR UPDATE",
                (rs, row) -> rs.getObject("id", UUID.class), compteId);
        Instant maintenant = horloge.maintenantUtc();
        for (UUID utilisateurId : utilisateurs) {
            jdbc.update("UPDATE jeton_rafraichissement SET revoque_le=COALESCE(revoque_le, ?) " +
                            "WHERE utilisateur_id=?",
                    java.sql.Timestamp.from(maintenant), utilisateurId);
            jdbc.update("UPDATE reinitialisation_mdp SET utilise_le=COALESCE(utilise_le, ?) " +
                            "WHERE utilisateur_id=?",
                    java.sql.Timestamp.from(maintenant), utilisateurId);
            jdbc.update("""
                    UPDATE utilisateur
                    SET nom='Utilisateur anonymisé',telephone=NULL,email=NULL,
                        mdp_hash=?,mfa_secret=NULL,mfa_actif=false,mdp_provisoire=false,
                        actif=false,session_version=session_version+1,
                        echecs_consecutifs=0,bloque_jusqua=NULL
                    WHERE id=?
                    """, passwordEncoder.encode(genererMotDePasseTemporaire()), utilisateurId);
        }
        jdbc.update("""
                UPDATE compte
                SET nom_commerce='Compte anonymisé',activite='Anonymisé',
                    offre='GRATUIT',statut='ANONYMISE'
                WHERE id=?
                """, compteId);
        jdbc.queryForObject("SELECT set_config('noodo.compte_id', ?, true)",
                String.class, compteId.toString());
        jdbc.update("UPDATE tiers SET nom='Anonymisé',telephone=NULL,adresse=NULL WHERE compte_id=?",
                compteId);
        jdbc.update("""
                UPDATE abonnement
                SET statut=CASE WHEN statut='EN_ATTENTE' THEN 'REFUSE' ELSE 'RESILIE' END,
                    motif_refus=CASE WHEN statut='EN_ATTENTE'
                        THEN 'Compte anonymisé après demande de suppression.'
                        ELSE motif_refus END,
                    valide_par=COALESCE(valide_par, ?)
                WHERE compte_id=? AND statut IN ('EN_ATTENTE','ACTIF')
                """, administrateur, compteId);
    }

    private static String genererMotDePasseTemporaire() {
        char[] valeur = new char[24];
        for (int i = 0; i < valeur.length; i++) {
            valeur[i] = MOT_DE_PASSE_ALPHABET[SECURE_RANDOM.nextInt(MOT_DE_PASSE_ALPHABET.length)];
        }
        return new String(valeur);
    }

    @Transactional
    public AbonnementAdmin deciderAbonnement(UUID id, boolean approuver, String motif) {
        AbonnementAdmin demande = jdbc.query("""
                SELECT a.id,a.compte_id,c.nom_commerce,p.telephone,a.statut,a.debut,a.fin,
                       a.prix_fcfa,a.motif_refus,a.cree_le
                FROM abonnement a
                JOIN compte c ON c.id=a.compte_id
                JOIN LATERAL (SELECT u.telephone FROM utilisateur u WHERE u.compte_id=c.id
                             AND u.role='PROPRIETAIRE' ORDER BY u.cree_le LIMIT 1) p ON true
                WHERE a.id=? FOR UPDATE OF a
                """, rs -> rs.next() ? new AbonnementAdmin(
                rs.getObject("id", UUID.class), rs.getObject("compte_id", UUID.class),
                rs.getString("nom_commerce"), AuditService.masquerTelephone(rs.getString("telephone")),
                rs.getString("statut"), rs.getTimestamp("debut") == null ? null : rs.getTimestamp("debut").toInstant(),
                rs.getTimestamp("fin") == null ? null : rs.getTimestamp("fin").toInstant(),
                rs.getInt("prix_fcfa"), rs.getString("motif_refus"),
                rs.getTimestamp("cree_le").toInstant()) : null, id);
        if (demande == null) {
            throw new RegleMetierException(CodeErreur.INTROUVABLE);
        }
        if (!"EN_ATTENTE".equals(demande.statut())) {
            throw new RegleMetierException(CodeErreur.DEJA_TRAITE);
        }
        if (approuver) {
            Instant debut = horloge.maintenantUtc();
            jdbc.update("UPDATE abonnement SET statut='ACTIF',debut=?,fin=?,valide_par=?,motif_refus=NULL WHERE id=?",
                    java.sql.Timestamp.from(debut), java.sql.Timestamp.from(debut.plus(java.time.Duration.ofDays(30))),
                    acteurId(), id);
            jdbc.update("UPDATE compte SET offre='PREMIUM' WHERE id=?", demande.compteId());
        } else {
            if (motif == null || motif.isBlank() || motif.length() > 250) {
                throw new RegleMetierException(CodeErreur.MOTIF_REQUIS);
            }
            jdbc.update("UPDATE abonnement SET statut='REFUSE',valide_par=?,motif_refus=? WHERE id=?",
                    acteurId(), motif.trim(), id);
        }
        audit.tracer(approuver ? "PREMIUM_APPROUVE" : "PREMIUM_REFUSE", "ABONNEMENT", id,
                Map.of("compteId", demande.compteId().toString()), null);
        return jdbc.queryForObject("""
                SELECT a.id,a.compte_id,c.nom_commerce,p.telephone,a.statut,a.debut,a.fin,
                       a.prix_fcfa,a.motif_refus,a.cree_le
                FROM abonnement a JOIN compte c ON c.id=a.compte_id
                JOIN LATERAL (SELECT u.telephone FROM utilisateur u WHERE u.compte_id=c.id
                             AND u.role='PROPRIETAIRE' ORDER BY u.cree_le LIMIT 1) p ON true WHERE a.id=?
                """, (rs, row) -> new AbonnementAdmin(
                rs.getObject("id", UUID.class), rs.getObject("compte_id", UUID.class),
                rs.getString("nom_commerce"), AuditService.masquerTelephone(rs.getString("telephone")),
                rs.getString("statut"), rs.getTimestamp("debut") == null ? null : rs.getTimestamp("debut").toInstant(),
                rs.getTimestamp("fin") == null ? null : rs.getTimestamp("fin").toInstant(),
                rs.getInt("prix_fcfa"), rs.getString("motif_refus"),
                rs.getTimestamp("cree_le").toInstant()), id);
    }

    @Transactional(readOnly = true)
    public List<AbonnementAdmin> abonnementsEnAttente() {
        return jdbc.query("""
                SELECT a.id,a.compte_id,c.nom_commerce,p.telephone,a.statut,a.debut,a.fin,
                       a.prix_fcfa,a.motif_refus,a.cree_le
                FROM abonnement a JOIN compte c ON c.id=a.compte_id
                JOIN LATERAL (SELECT u.telephone FROM utilisateur u WHERE u.compte_id=c.id
                             AND u.role='PROPRIETAIRE' ORDER BY u.cree_le LIMIT 1) p ON true
                WHERE a.statut='EN_ATTENTE' ORDER BY a.cree_le DESC LIMIT 200
                """, (rs, row) -> new AbonnementAdmin(
                rs.getObject("id", UUID.class), rs.getObject("compte_id", UUID.class),
                rs.getString("nom_commerce"), AuditService.masquerTelephone(rs.getString("telephone")),
                rs.getString("statut"), rs.getTimestamp("debut") == null ? null : rs.getTimestamp("debut").toInstant(),
                rs.getTimestamp("fin") == null ? null : rs.getTimestamp("fin").toInstant(),
                rs.getInt("prix_fcfa"), rs.getString("motif_refus"),
                rs.getTimestamp("cree_le").toInstant()));
    }

    private long count(String sql) {
        Long result = jdbc.queryForObject(sql, Long.class);
        return result == null ? 0 : result;
    }

    private UUID acteurId() {
        CurrentUser user = CurrentUser.orNull();
        if (user == null || !user.estAdmin()) {
            throw new RegleMetierException(CodeErreur.INTERDIT);
        }
        return user.id();
    }

    private int prochaineVersion(String entite, String id) {
        Integer version = jdbc.queryForObject(
                "SELECT COALESCE(max(version),0)+1 FROM parametre_version WHERE entite=? AND entite_id=?",
                Integer.class, entite, id);
        return version == null ? 1 : version;
    }

    private void ajouterVersion(String entite, String id, int version, Object avant, Object apres) {
        jdbc.update("""
                INSERT INTO parametre_version (entite,entite_id,version,avant,apres,modifie_par)
                VALUES (?,?,?,CAST(? AS jsonb),CAST(? AS jsonb),?)
                """, entite, id, version, json(avant), json(apres), acteurId());
    }

    private String json(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Impossible de sérialiser l’historique des paramètres.", e);
        }
    }

    private static void validerReglage(String cle, String valeur) {
        if (valeur == null || valeur.isBlank() || valeur.length() > 100) {
            throw new RegleMetierException(CodeErreur.VALIDATION);
        }
        if (!List.of("budget.seuil_defaut", "rapport.heure_defaut", "operation.plafond",
                "auth.echecs_max", "auth.blocage_minutes", "synchro.lot_max").contains(cle)) {
            throw new RegleMetierException(CodeErreur.CLE_INCONNUE);
        }
        try {
            switch (cle) {
                case "budget.seuil_defaut" -> {
                    int seuil = Integer.parseInt(valeur);
                    if (seuil < 50 || seuil > 99) throw new IllegalArgumentException();
                }
                case "rapport.heure_defaut" -> LocalTime.parse(valeur);
                case "operation.plafond", "auth.echecs_max", "auth.blocage_minutes", "synchro.lot_max" -> {
                    int nombre = Integer.parseInt(valeur);
                    if (nombre < 1
                            || "operation.plafond".equals(cle) && nombre > 2_000_000
                            || "auth.echecs_max".equals(cle) && (nombre < 3 || nombre > 10)
                            || "auth.blocage_minutes".equals(cle) && nombre > 60
                            || "synchro.lot_max".equals(cle) && nombre > 50
                            ) {
                        throw new IllegalArgumentException();
                    }
                }
                default -> throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException | java.time.DateTimeException e) {
            throw new RegleMetierException(CodeErreur.VALIDATION);
        }
    }

    private static void validerCategorieModele(String nom, String type, String typeActivite) {
        if (nom == null || nom.trim().length() < 2 || nom.trim().length() > 60
                || !List.of("RECETTE", "DEPENSE").contains(type)
                || !List.of("VENTE", "SERVICE", "AUTRE", "TOUS").contains(typeActivite)) {
            throw new RegleMetierException(CodeErreur.VALIDATION);
        }
    }

    private static void validerLibelleUnite(String libelle) {
        if (libelle == null || libelle.trim().length() < 1 || libelle.trim().length() > 30) {
            throw new RegleMetierException(CodeErreur.VALIDATION);
        }
    }
}
