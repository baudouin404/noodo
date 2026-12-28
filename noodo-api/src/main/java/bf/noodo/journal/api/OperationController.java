package bf.noodo.journal.api;

import bf.noodo.api.dto.OperationCreation;
import bf.noodo.api.dto.OperationDto;
import bf.noodo.commun.pagination.PageReponse;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.journal.service.OperationService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Endpoints du journal des opérations financières (OP-01..05).
 */
@RestController
@RequestMapping("/api/v1/operations")
@PreAuthorize("hasAnyRole('PROPRIETAIRE','EMPLOYE')")
public class OperationController {

    private final OperationService service;

    public OperationController(OperationService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<OperationDto> creer(@Valid @RequestBody OperationCreation cmd) {
        OperationService.CreationResultat res = service.creer(cmd, "WEB", CurrentUser.orNull());
        HttpStatus status = res.creee() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(res.operation());
    }

    @GetMapping
    public PageReponse<OperationDto> lister(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au,
            @RequestParam(required = false) UUID categorie,
            @RequestParam(required = false) String moyen,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "30") int taille) {
        return service.lister(type, du, au, categorie, moyen, q, page, taille, CurrentUser.orNull());
    }

    @GetMapping("/{id}")
    public OperationDto lire(@PathVariable UUID id) {
        return service.lire(id, CurrentUser.orNull());
    }

    @GetMapping("/{id}/historique")
    public List<OperationService.HistoriqueItem> historique(@PathVariable UUID id) {
        return service.historique(id, CurrentUser.orNull());
    }

    @PostMapping("/{id}/correction")
    public ResponseEntity<CorrectionCmd.CorrectionDto> corriger(@PathVariable UUID id,
                                                                @Valid @RequestBody CorrectionCmd cmd) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.corriger(id, cmd, CurrentUser.orNull()));
    }
}
