package bf.noodo.budget.api;

import bf.noodo.api.dto.NotificationDto;
import bf.noodo.budget.service.NotificationService;
import bf.noodo.commun.securite.CurrentUser;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Controleur REST des notifications in-app (/api/v1/notifications).
 * Role : expose la liste des notifications de l'utilisatrice et le marquage comme lue.
 * Utilite : restitue les alertes de budget et autres messages metier.
 * Proprietes utilisees :
 * - service (NotificationService)
 */
@RestController
@RequestMapping("/api/v1/notifications")
@PreAuthorize("hasRole('PROPRIETAIRE')")
public class NotificationController {

    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping
    public List<NotificationDto> lister(@RequestParam(defaultValue = "false") boolean nonLuesSeules) {
        return service.lister(nonLuesSeules, CurrentUser.orNull());
    }

    @PostMapping("/{id}/lecture")
    public NotificationDto marquerLue(@PathVariable UUID id) {
        return service.marquerLue(id, CurrentUser.orNull());
    }
}
