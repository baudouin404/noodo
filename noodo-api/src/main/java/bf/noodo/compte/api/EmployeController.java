package bf.noodo.compte.api;

import bf.noodo.api.dto.EmployeDto;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.compte.service.CompteService;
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
 * Controleur REST de gestion des employes (/api/v1/employes).
 * Role : expose la liste, la creation et l'activation/desactivation des comptes employes du commerce.
 * Utilite : permettre au proprietaire de deleguer la saisie dans la limite de son offre.
 * Proprietes utilisees :
 * - service (CompteService)
 */
@RestController
@RequestMapping("/api/v1/employes")
@PreAuthorize("hasRole('PROPRIETAIRE')")
public class EmployeController {

    private final CompteService service;

    public EmployeController(CompteService service) {
        this.service = service;
    }

    @GetMapping
    public List<EmployeDto> lister() {
        return service.listerEmployes(CurrentUser.orNull());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EmployeDto creer(@Valid @RequestBody EmployeCreationCmd cmd) {
        return service.creerEmploye(cmd, CurrentUser.orNull());
    }

    @PutMapping("/{id}/activation")
    public EmployeDto definirActivation(@PathVariable UUID id, @Valid @RequestBody ActivationEmployeCmd cmd) {
        return service.definirActivation(id, cmd, CurrentUser.orNull());
    }
}
