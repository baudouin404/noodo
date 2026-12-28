package bf.noodo.epargne.api;

import bf.noodo.api.dto.BadgeDto;
import bf.noodo.api.dto.DefiDto;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.epargne.service.DefiService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Controleur REST des defis d'epargne et des badges (/api/v1/defis, /api/v1/epargne/badges).
 * Role : expose la creation, la liste, l'annulation des defis et la liste des badges.
 * Utilite : motiver le suivi d'objectifs d'epargne hebdomadaires.
 * Proprietes utilisees :
 * - service (DefiService)
 */
@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasRole('PROPRIETAIRE')")
public class DefiController {

    /**
     * Commande de creation d'un defi d'epargne (type, cible, semaine de debut).
     * Proprietes utilisees :
     * - type (String) : type metier (selon le contexte)
     * - cible (long) : montant ou valeur cible
     * - semaineDebut (LocalDate) : lundi de la semaine du defi
     */
    public record CreationDefiCmd(
            @NotBlank @Pattern(regexp = "VENTES_MIN|DEPENSES_MAX") String type,
            @Positive long cible,
            LocalDate semaineDebut
    ) {}

    private final DefiService service;

    public DefiController(DefiService service) {
        this.service = service;
    }

    @GetMapping("/defis")
    public List<DefiDto> lister() {
        return service.lister(CurrentUser.orNull());
    }

    @PostMapping("/defis")
    @ResponseStatus(HttpStatus.CREATED)
    public DefiDto creer(@Valid @RequestBody CreationDefiCmd cmd) {
        return service.creer(cmd.type(), cmd.cible(), cmd.semaineDebut(), CurrentUser.orNull());
    }

    @PostMapping("/defis/{id}/annulation")
    public DefiDto annuler(@PathVariable UUID id) {
        return service.annuler(id, CurrentUser.orNull());
    }

    @GetMapping("/epargne/badges")
    public List<BadgeDto> badges() {
        return service.badges(CurrentUser.orNull());
    }
}
