package bf.noodo.tiers.api;

import bf.noodo.api.dto.TiersDto;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.tiers.service.TiersService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.validation.annotation.Validated;

import java.util.List;
import java.util.UUID;

/**
 * Controleur REST des tiers (/api/v1/tiers).
 * Role : expose la creation, la liste, la lecture, la modification, l'archivage et la restauration des clients/fournisseurs.
 * Utilite : gerer le repertoire des tiers et leurs soldes.
 * Proprietes utilisees :
 * - service (TiersService)
 */
@RestController
@RequestMapping("/api/v1/tiers")
@PreAuthorize("hasAnyRole('PROPRIETAIRE','EMPLOYE')")
@Validated
public class TiersController {

    /**
     * Commande de modification d'un tiers (nom, telephone, adresse).
     * Proprietes utilisees :
     * - nom (String) : nom affiche
     * - telephone (String) : numero de telephone
     * - adresse (String) : adresse postale
     */
    public record TiersCmd(
            @NotBlank @Size(min = 2, max = 80) String nom,
            @Size(max = 30) String telephone,
            @Size(max = 160) String adresse
    ) {}

    /**
     * Commande de creation d'un tiers (type, nom, telephone, adresse).
     * Proprietes utilisees :
     * - type (String) : type metier (selon le contexte)
     * - nom (String) : nom affiche
     * - telephone (String) : numero de telephone
     * - adresse (String) : adresse postale
     */
    public record CreationTiersCmd(
            @NotBlank @Pattern(regexp = "CLIENT|FOURNISSEUR") String type,
            @NotBlank @Size(min = 2, max = 80) String nom,
            @Size(max = 30) String telephone,
            @Size(max = 160) String adresse
    ) {}

    private final TiersService service;

    public TiersController(TiersService service) {
        this.service = service;
    }

    @GetMapping
    public List<TiersDto> lister(
            @RequestParam(required = false) @Pattern(regexp = "CLIENT|FOURNISSEUR") String type,
            @RequestParam(required = false) @Size(max = 80) String q,
            @RequestParam(defaultValue = "false") boolean inclureArchives) {
        return service.lister(type, q, inclureArchives, CurrentUser.orNull());
    }

    @GetMapping("/{id}")
    public TiersDto lire(@PathVariable UUID id) {
        return service.lire(id, CurrentUser.orNull());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TiersDto creer(@Valid @RequestBody CreationTiersCmd cmd) {
        return service.creer(cmd.type(), cmd.nom(), cmd.telephone(), cmd.adresse(), CurrentUser.orNull());
    }

    @PutMapping("/{id}")
    public TiersDto modifier(@PathVariable UUID id, @Valid @RequestBody TiersCmd cmd) {
        return service.modifier(id, cmd.nom(), cmd.telephone(), cmd.adresse(), CurrentUser.orNull());
    }

    @PostMapping("/{id}/archivage")
    public TiersDto archiver(@PathVariable UUID id) {
        return service.definirArchive(id, true, CurrentUser.orNull());
    }

    @PostMapping("/{id}/restauration")
    public TiersDto restaurer(@PathVariable UUID id) {
        return service.definirArchive(id, false, CurrentUser.orNull());
    }
}
