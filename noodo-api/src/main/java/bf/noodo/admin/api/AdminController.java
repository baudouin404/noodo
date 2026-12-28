package bf.noodo.admin.api;

import bf.noodo.admin.service.AdminService;
import bf.noodo.api.dto.ReglageDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Controleur REST du back-office d'administration (/api/v1/admin).
 * Role : expose le tableau de bord, la gestion des comptes (suspension, reinitialisation de mot de passe),
 * les reglages globaux, les categories modeles, les unites, les journaux d'audit/securite, les demandes de donnees et les abonnements PREMIUM.
 * Utilite : centralise les operations d'exploitation, reservees aux roles ADMIN/SUPPORT avec mot de passe definitif et MFA.
 * Proprietes utilisees :
 * - service (AdminService)
 */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasAnyRole('ADMIN','SUPPORT') and @adminAuthService.motDePasseDefinitif()")
public class AdminController {

    /**
     * Commande de suspension ou reactivation d'un compte (booleen suspendu).
     * Proprietes utilisees :
     * - suspendu (Boolean)
     */
    public record SuspensionCmd(@NotNull Boolean suspendu) {}
    /**
     * Commande de modification de la valeur d'un reglage global.
     * Proprietes utilisees :
     * - valeur (String) : valeur du reglage
     */
    public record ReglageCmd(@NotBlank @Size(max = 100) String valeur) {}
    /**
     * Commande de creation/modification d'une categorie modele administrable.
     * Proprietes utilisees :
     * - nom (String) : nom affiche
     * - type (String) : type metier (selon le contexte)
     * - typeActivite (String)
     * - active (boolean) : indique si l'element est actif
     */
    public record CategorieModeleCmd(@NotBlank @Size(min = 2, max = 60) String nom,
                                     @NotBlank String type,
                                     @NotBlank String typeActivite,
                                     boolean active) {}
    /**
     * Commande de creation/modification d'une unite de mesure (libelle, active).
     * Proprietes utilisees :
     * - libelle (String) : libelle libre
     * - active (boolean) : indique si l'element est actif
     */
    public record UniteCmd(@NotBlank @Size(max = 30) String libelle, boolean active) {}
    /**
     * Commande de decision sur une demande d'abonnement PREMIUM (approuver, motif).
     * Proprietes utilisees :
     * - approuver (boolean)
     * - motif (String) : motif (annulation, correction, traitement)
     */
    public record DecisionCmd(boolean approuver, @Size(max = 250) String motif) {}
    /**
     * Commande de reinitialisation du mot de passe d'un compte avec motif.
     * Proprietes utilisees :
     * - motif (String) : motif (annulation, correction, traitement)
     */
    public record ReinitialisationCmd(@NotBlank @Size(max = 250) String motif) {}

    private final AdminService service;

    public AdminController(AdminService service) {
        this.service = service;
    }

    @GetMapping("/dashboard")
    public AdminService.Dashboard dashboard() {
        return service.dashboard();
    }

    @GetMapping("/comptes")
    public AdminService.Page<bf.noodo.api.dto.CompteAdminDto> comptes(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String statut,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.comptes(q, statut, page, size);
    }

    @GetMapping("/comptes/{id}")
    public AdminService.CompteDetail compte(@PathVariable UUID id) {
        return service.compte(id);
    }

    @PostMapping("/comptes/{id}/suspension")
    public void suspension(@PathVariable UUID id, @Valid @RequestBody SuspensionCmd cmd) {
        service.suspendreCompte(id, cmd.suspendu());
    }

    @GetMapping("/reglages")
    public java.util.List<ReglageDto> reglages() {
        return service.reglages();
    }

    @PutMapping("/reglages/{cle}")
    @PreAuthorize("hasRole('ADMIN') and @adminAuthService.motDePasseDefinitif()")
    public ReglageDto modifierReglage(@PathVariable String cle, @Valid @RequestBody ReglageCmd cmd) {
        return service.modifierReglage(cle, cmd.valeur());
    }

    @GetMapping("/categories-modeles")
    public java.util.List<AdminService.CategorieModeleAdmin> categoriesModeles() {
        return service.categoriesModeles();
    }

    @PostMapping("/categories-modeles")
    @PreAuthorize("hasRole('ADMIN') and @adminAuthService.motDePasseDefinitif()")
    public AdminService.CategorieModeleAdmin creerCategorieModele(
            @Valid @RequestBody CategorieModeleCmd cmd) {
        return service.creerCategorieModele(cmd.nom(), cmd.type(), cmd.typeActivite());
    }

    @PutMapping("/categories-modeles/{id}")
    @PreAuthorize("hasRole('ADMIN') and @adminAuthService.motDePasseDefinitif()")
    public AdminService.CategorieModeleAdmin modifierCategorieModele(
            @PathVariable UUID id, @Valid @RequestBody CategorieModeleCmd cmd) {
        return service.modifierCategorieModele(id, cmd.nom(), cmd.type(), cmd.typeActivite(), cmd.active());
    }

    @GetMapping("/unites")
    public java.util.List<AdminService.UniteAdmin> unites() {
        return service.unites();
    }

    @PostMapping("/unites")
    @PreAuthorize("hasRole('ADMIN') and @adminAuthService.motDePasseDefinitif()")
    public AdminService.UniteAdmin creerUnite(@Valid @RequestBody UniteCmd cmd) {
        return service.creerUnite(cmd.libelle());
    }

    @PutMapping("/unites/{id}")
    @PreAuthorize("hasRole('ADMIN') and @adminAuthService.motDePasseDefinitif()")
    public AdminService.UniteAdmin modifierUnite(@PathVariable UUID id, @Valid @RequestBody UniteCmd cmd) {
        return service.modifierUnite(id, cmd.libelle(), cmd.active());
    }

    @GetMapping("/journaux/audit")
    public AdminService.Page<AdminService.JournalAudit> journalAudit(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return service.journalAudit(page, size);
    }

    @GetMapping("/journaux/securite")
    public AdminService.Page<AdminService.JournalSecurite> journalSecurite(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return service.journalSecurite(page, size);
    }

    @GetMapping("/demandes-donnees")
    public java.util.List<AdminService.DemandeAdmin> demandesDonnees() {
        return service.demandesDonnees();
    }

    @PostMapping("/demandes-donnees/{id}/traiter")
    @PreAuthorize("hasRole('ADMIN') and @adminAuthService.motDePasseDefinitif()")
    public AdminService.DemandeAdmin traiterDemandeDonnees(@PathVariable UUID id) {
        return service.traiterDemandeDonnees(id);
    }

    @PostMapping("/comptes/{id}/reinitialisation-mot-de-passe")
    @PreAuthorize("hasRole('ADMIN') and @adminAuthService.motDePasseDefinitif()")
    public ResponseEntity<AdminService.ReinitialisationMotDePasse> reinitialiserMotDePasse(
            @PathVariable UUID id, @Valid @RequestBody ReinitialisationCmd cmd) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header(HttpHeaders.PRAGMA, "no-cache")
                .body(service.reinitialiserMotDePasse(id, cmd.motif()));
    }

    @GetMapping("/abonnements/en-attente")
    public java.util.List<AdminService.AbonnementAdmin> abonnementsEnAttente() {
        return service.abonnementsEnAttente();
    }

    @PostMapping("/abonnements/{id}/decision")
    @PreAuthorize("hasRole('ADMIN') and @adminAuthService.motDePasseDefinitif()")
    public AdminService.AbonnementAdmin deciderAbonnement(
            @PathVariable UUID id, @Valid @RequestBody DecisionCmd cmd) {
        return service.deciderAbonnement(id, cmd.approuver(), cmd.motif());
    }
}
