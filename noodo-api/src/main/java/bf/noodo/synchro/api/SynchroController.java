package bf.noodo.synchro.api;

import bf.noodo.api.dto.LotSynchro;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.synchro.service.SynchroService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints de synchronisation hors-ligne par lots (SY-01, SY-03).
 */
@RestController
@RequestMapping("/api/v1/synchro")
@PreAuthorize("hasAnyRole('PROPRIETAIRE','EMPLOYE')")
public class SynchroController {

    private final SynchroService service;

    public SynchroController(SynchroService service) {
        this.service = service;
    }

    @PostMapping("/lots")
    public SynchroService.ReponseLot envoyerLot(
            @RequestHeader(value = "Idempotency-Key", required = false) String cleIdempotence,
            @Valid @RequestBody LotSynchro lot) {
        return service.traiterLot(cleIdempotence, lot, CurrentUser.orNull());
    }

    @GetMapping("/etat")
    public SynchroService.EtatSynchro etat() {
        return service.etat(CurrentUser.orNull());
    }
}
