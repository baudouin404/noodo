package bf.noodo.compte.api;

import bf.noodo.api.dto.AbonnementDto;
import bf.noodo.api.dto.DemandeDonneesDto;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.compte.service.CompteWorkflowService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Controleur REST des workflows du compte (/api/v1/compte).
 * Role : expose les demandes de donnees RGPD (export/suppression), leur annulation et les demandes d'abonnement PREMIUM.
 * Utilite : piloter les demandes reglementaires et commerciales depuis l'espace utilisatrice.
 * Proprietes utilisees :
 * - service (CompteWorkflowService)
 */
@RestController
@RequestMapping("/api/v1/compte")
@PreAuthorize("hasRole('PROPRIETAIRE')")
public class CompteWorkflowController {

    private final CompteWorkflowService service;

    public CompteWorkflowController(CompteWorkflowService service) {
        this.service = service;
    }

    @GetMapping("/demandes-donnees")
    public List<DemandeDonneesDto> demandesDonnees() {
        return service.demandesDonnees(CurrentUser.orNull());
    }

    @PostMapping("/demandes-donnees/suppression")
    public DemandeDonneesDto demanderSuppression() {
        return service.demanderSuppression(CurrentUser.orNull());
    }

    @DeleteMapping("/demandes-donnees/{id}")
    public void annulerDemandeSuppression(@PathVariable UUID id) {
        service.annulerDemandeSuppression(id, CurrentUser.orNull());
    }

    @GetMapping("/abonnements")
    public List<AbonnementDto> abonnements() {
        return service.abonnements(CurrentUser.orNull());
    }

    @PostMapping("/abonnements")
    public AbonnementDto demanderPremium() {
        return service.demanderPremium(CurrentUser.orNull());
    }
}
