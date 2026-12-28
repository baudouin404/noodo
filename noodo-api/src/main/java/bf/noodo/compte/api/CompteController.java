package bf.noodo.compte.api;

import bf.noodo.api.dto.CompteDto;
import bf.noodo.api.dto.ConsentementDto;
import bf.noodo.api.dto.ProfilDto;
import bf.noodo.api.dto.ReglageCompteDto;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.compte.service.CompteService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Controleur REST du profil et du compte utilisateur.
 * Role : expose /api/v1/profil (lecture, modification, consentements), /api/v1/compte et /api/v1/compte/reglages.
 * Utilite : permettre la gestion des informations personnelles, du commerce et des preferences.
 * Proprietes utilisees :
 * - service (CompteService)
 */
@RestController
public class CompteController {

    private final CompteService service;

    public CompteController(CompteService service) {
        this.service = service;
    }

    @GetMapping("/api/v1/profil")
    @PreAuthorize("hasAnyRole('PROPRIETAIRE','EMPLOYE')")
    public ProfilDto profil() {
        return service.lireProfil(CurrentUser.orNull());
    }

    @PutMapping("/api/v1/profil")
    @PreAuthorize("hasAnyRole('PROPRIETAIRE','EMPLOYE')")
    public ProfilDto modifierProfil(@Valid @RequestBody ProfilModificationCmd cmd) {
        return service.modifierProfil(cmd, CurrentUser.orNull());
    }

    @GetMapping("/api/v1/profil/consentements")
    @PreAuthorize("hasAnyRole('PROPRIETAIRE','EMPLOYE')")
    public List<ConsentementDto> consentements() {
        return service.listerConsentements(CurrentUser.orNull());
    }

    @PutMapping("/api/v1/compte")
    @PreAuthorize("hasRole('PROPRIETAIRE')")
    public CompteDto modifierCompte(@Valid @RequestBody CompteModificationCmd cmd) {
        return service.modifierCompte(cmd, CurrentUser.orNull());
    }

    @GetMapping("/api/v1/compte/reglages")
    @PreAuthorize("hasRole('PROPRIETAIRE')")
    public ReglageCompteDto reglages() {
        return service.lireReglages(CurrentUser.orNull());
    }

    @PutMapping("/api/v1/compte/reglages")
    @PreAuthorize("hasRole('PROPRIETAIRE')")
    public ReglageCompteDto modifierReglages(@Valid @RequestBody ReglageCompteModificationCmd cmd) {
        return service.modifierReglages(cmd, CurrentUser.orNull());
    }
}
