package bf.noodo.facturation.api;

import bf.noodo.api.dto.FactureDto;
import bf.noodo.api.dto.ReglementDto;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.facturation.service.FactureService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Controleur REST des factures (/api/v1/factures).
 * Role : expose la creation, la lecture, la modification de brouillon, l'emission, l'annulation,
 * les reglements, la synthese et l'annulation d'un reglement.
 * Utilite : piloter le cycle complet des factures de vente et d'achat.
 * Proprietes utilisees :
 * - service (FactureService)
 */
@RestController
@RequestMapping("/api/v1/factures")
@PreAuthorize("hasAnyRole('PROPRIETAIRE','EMPLOYE')")
@Validated
public class FactureController {

    private final FactureService service;

    public FactureController(FactureService service) {
        this.service = service;
    }

    @GetMapping
    public List<FactureDto> lister(
            @RequestParam(required = false) @Pattern(regexp = "VENTE|ACHAT") String sens,
            @RequestParam(required = false) UUID tiersId,
            @RequestParam(required = false) @Pattern(regexp = "BROUILLON|A_PAYER|EN_RETARD|PARTIELLEMENT_PAYEE|SOLDEE|ANNULEE") String etat) {
        return service.lister(sens, tiersId, etat, CurrentUser.orNull());
    }

    @GetMapping("/synthese")
    public bf.noodo.api.dto.FactureSyntheseDto synthese() {
        return service.synthese(CurrentUser.orNull());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FactureDto creer(@Valid @RequestBody CreationFactureCmd cmd) {
        return service.creer(cmd, CurrentUser.orNull());
    }

    @GetMapping("/{id}")
    public FactureDto lire(@PathVariable UUID id) {
        return service.lire(id, CurrentUser.orNull());
    }

    @org.springframework.web.bind.annotation.PutMapping("/{id}")
    public FactureDto modifierBrouillon(@PathVariable UUID id, @Valid @RequestBody ModificationFactureCmd cmd) {
        return service.modifierBrouillon(id, cmd, CurrentUser.orNull());
    }

    @PostMapping("/{id}/emission")
    public FactureDto emettre(@PathVariable UUID id) {
        return service.emettre(id, CurrentUser.orNull());
    }

    @PostMapping("/{id}/reglements")
    @PreAuthorize("hasRole('PROPRIETAIRE')")
    @ResponseStatus(HttpStatus.CREATED)
    public FactureDto regler(@PathVariable UUID id, @Valid @RequestBody CreationReglementCmd cmd) {
        return service.regler(id, cmd, CurrentUser.orNull());
    }

    @PostMapping("/{id}/reglements/{reglementId}/annulation")
    @PreAuthorize("hasRole('PROPRIETAIRE')")
    public FactureDto annulerReglement(@PathVariable UUID id, @PathVariable UUID reglementId,
                                       @Valid @RequestBody AnnulationReglementCmd cmd) {
        return service.annulerReglement(id, reglementId, cmd, CurrentUser.orNull());
    }

    @PostMapping("/{id}/annulation")
    public FactureDto annulerFacture(@PathVariable UUID id) {
        return service.annulerFacture(id, CurrentUser.orNull());
    }
}
