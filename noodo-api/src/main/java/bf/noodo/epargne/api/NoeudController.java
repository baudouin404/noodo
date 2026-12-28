package bf.noodo.epargne.api;

import bf.noodo.api.dto.NoeudDto;
import bf.noodo.api.dto.VersementDto;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.epargne.service.NoeudService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Controleur REST des noeuds d'epargne (/api/v1/noeuds).
 * Role : expose la creation, la liste, la modification, la cloture et les versements sur un objectif d'epargne.
 * Utilite : gerer les objectifs d'epargne et leur historique de versements.
 * Proprietes utilisees :
 * - service (NoeudService)
 */
@RestController
@RequestMapping("/api/v1/noeuds")
@PreAuthorize("hasRole('PROPRIETAIRE')")
public class NoeudController {

    private final NoeudService service;

    public NoeudController(NoeudService service) {
        this.service = service;
    }

    @GetMapping
    public List<NoeudDto> lister() {
        return service.lister(CurrentUser.orNull());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public NoeudDto creer(@Valid @RequestBody NoeudCreationCmd cmd) {
        return service.creer(cmd, CurrentUser.orNull());
    }

    @PutMapping("/{id}")
    public NoeudDto modifier(@PathVariable UUID id, @Valid @RequestBody NoeudModificationCmd cmd) {
        return service.modifier(id, cmd, CurrentUser.orNull());
    }

    @PostMapping("/{id}/versements")
    @ResponseStatus(HttpStatus.CREATED)
    public VersementDto verser(@PathVariable UUID id, @Valid @RequestBody VersementCmd cmd) {
        return service.verser(id, cmd, CurrentUser.orNull());
    }

    @GetMapping("/{id}/versements")
    public List<VersementDto> listerVersements(@PathVariable UUID id) {
        return service.listerVersements(id, CurrentUser.orNull());
    }

    @PostMapping("/{id}/cloture")
    public NoeudDto cloturer(@PathVariable UUID id) {
        return service.cloturer(id, CurrentUser.orNull());
    }
}
