package bf.noodo.referentiel.api;

import bf.noodo.api.dto.CategorieDto;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.referentiel.service.CategorieService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Controleur REST des categories (/api/v1/categories).
 * Role : expose la liste et la creation de categories personnalisees de recette ou depense.
 * Utilite : fournir le referentiel de categorisation des operations.
 * Proprietes utilisees :
 * - service (CategorieService)
 */
@RestController
@RequestMapping("/api/v1/categories")
public class CategorieController {

    /**
     * Commande de creation d'une categorie (nom, type).
     * Proprietes utilisees :
     * - nom (String) : nom affiche
     * - type (String) : type metier (selon le contexte)
     */
    public record CreationCategorieCmd(
            @NotBlank @Size(min = 2, max = 60) String nom,
            @NotBlank @Pattern(regexp = "RECETTE|DEPENSE") String type
    ) {}

    private final CategorieService service;

    public CategorieController(CategorieService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('PROPRIETAIRE','EMPLOYE')")
    public List<CategorieDto> lister(@RequestParam(required = false) String type) {
        return service.lister(type);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('PROPRIETAIRE')")
    public CategorieDto creer(@Valid @RequestBody CreationCategorieCmd cmd) {
        return service.creer(cmd.nom(), cmd.type(), CurrentUser.orNull());
    }
}
