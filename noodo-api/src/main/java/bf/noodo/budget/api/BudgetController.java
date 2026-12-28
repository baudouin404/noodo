package bf.noodo.budget.api;

import bf.noodo.api.dto.BudgetDto;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.budget.service.BudgetService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Controleur REST des budgets (/api/v1/budgets).
 * Role : expose la creation, la lecture, la liste, la modification et la suppression des budgets mensuels.
 * Utilite : endpoint protege par authentification et limite d'offre pour le suivi des depenses.
 * Proprietes utilisees :
 * - service (BudgetService)
 */
@RestController
@RequestMapping("/api/v1/budgets")
@PreAuthorize("hasRole('PROPRIETAIRE')")
public class BudgetController {

    private final BudgetService service;

    public BudgetController(BudgetService service) {
        this.service = service;
    }

    @GetMapping
    public List<BudgetDto> lister(@RequestParam(required = false) String periode) {
        return service.lister(periode, CurrentUser.orNull());
    }

    @GetMapping("/{id}")
    public BudgetDto lire(@PathVariable UUID id) {
        return service.lireParId(id, CurrentUser.orNull());
    }

    @PostMapping
    public ResponseEntity<BudgetDto> creer(@Valid @RequestBody BudgetCmd cmd) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.creer(cmd, CurrentUser.orNull()));
    }

    @PutMapping("/{id}")
    public BudgetDto modifier(@PathVariable UUID id, @Valid @RequestBody ModificationBudgetCmd cmd) {
        return service.modifier(id, cmd, CurrentUser.orNull());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> supprimer(@PathVariable UUID id) {
        service.supprimer(id, CurrentUser.orNull());
        return ResponseEntity.noContent().build();
    }
}
