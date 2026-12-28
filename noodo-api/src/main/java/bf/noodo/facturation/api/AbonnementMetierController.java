package bf.noodo.facturation.api;

import bf.noodo.api.dto.AbonnementMetierDto;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.facturation.service.AbonnementMetierService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Controleur REST des abonnements metier (/api/v1/abonnements-metier).
 * Role : expose la creation, la modification, le changement de statut, les rappels et les abonnements a rappeler.
 * Utilite : suivre les prestations recurrentes des clients/fournisseurs.
 * Proprietes utilisees :
 * - service (AbonnementMetierService)
 */
@RestController
@RequestMapping("/api/v1/abonnements-metier")
@PreAuthorize("hasRole('PROPRIETAIRE')")
@Validated
public class AbonnementMetierController {

    /**
     * Commande de changement de statut d'un abonnement metier (ACTIF, PAUSE, TERMINE).
     * Proprietes utilisees :
     * - statut (String) : statut courant de l'objet
     */
    public record StatutCmd(@Pattern(regexp = "ACTIF|PAUSE|TERMINE") String statut) {}

    private final AbonnementMetierService service;

    public AbonnementMetierController(AbonnementMetierService service) {
        this.service = service;
    }

    @GetMapping
    public List<AbonnementMetierDto> lister(
            @RequestParam(required = false) @Pattern(regexp = "ACTIF|PAUSE|TERMINE") String statut) {
        return service.lister(statut, CurrentUser.orNull());
    }

    @GetMapping("/a-rappeler")
    public List<AbonnementMetierDto> aRappeler() {
        return service.aRappeler(CurrentUser.orNull());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AbonnementMetierDto creer(@Valid @RequestBody CreationAbonnementMetierCmd cmd) {
        return service.creer(cmd, CurrentUser.orNull());
    }

    @PutMapping("/{id}")
    public AbonnementMetierDto modifier(@PathVariable UUID id,
                                        @Valid @RequestBody ModificationAbonnementMetierCmd cmd) {
        return service.modifier(id, cmd, CurrentUser.orNull());
    }

    @PostMapping("/{id}/statut")
    public AbonnementMetierDto changerStatut(@PathVariable UUID id, @Valid @RequestBody StatutCmd cmd) {
        return service.changerStatut(id, cmd.statut(), CurrentUser.orNull());
    }

    @PostMapping("/{id}/rappel")
    public AbonnementMetierDto rappeler(@PathVariable UUID id) {
        return service.marquerRappelEnvoye(id, CurrentUser.orNull());
    }
}
