package bf.noodo.epargne.api;

import bf.noodo.api.dto.CotisationDto;
import bf.noodo.api.dto.TontineDto;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.epargne.service.TontineService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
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
 * Controleur REST des tontines (/api/v1/tontines).
 * Role : expose la creation, la liste, les cotisations et la cloture d'une tontine.
 * Utilite : suivre les tours de cotisation et les montants verses/recus.
 * Proprietes utilisees :
 * - service (TontineService)
 */
@RestController
@RequestMapping("/api/v1/tontines")
@PreAuthorize("hasRole('PROPRIETAIRE')")
public class TontineController {

    /**
     * Commande de creation d'une tontine (nom, cotisation, frequence, membres, rang, date de debut).
     * Proprietes utilisees :
     * - nom (String) : nom affiche
     * - montantCotisation (long)
     * - frequence (String) : frequence de cotisation
     * - nbMembres (int) : nombre de membres
     * - monRang (int) : rang de l'utilisatrice dans la tontine
     * - dateDebut (LocalDate) : date de debut
     */
    public record CreationTontineCmd(
            @NotBlank @Size(min = 2, max = 80) String nom,
            @Positive long montantCotisation,
            @NotBlank @Pattern(regexp = "HEBDOMADAIRE|MENSUELLE") String frequence,
            @Min(2) @Max(50) int nbMembres,
            @Min(1) int monRang,
            @NotNull LocalDate dateDebut
    ) {}

    /**
     * Commande d'enregistrement d'une cotisation de tontine (tour, sens, montant, moyen, categorie, date).
     * Proprietes utilisees :
     * - tour (int)
     * - sens (String) : sens (VENTE/ACHAT ou ENTREE/SORTIE)
     * - montant (long) : montant en FCFA
     * - moyen (String) : moyen de paiement (ESPECES, MOBILE_MONEY, AUTRE)
     * - categorieId (UUID) : identifiant de la categorie
     * - dateOperation (LocalDate) : date de l'operation
     */
    public record CreationCotisationCmd(
            @Min(1) int tour,
            @NotBlank @Pattern(regexp = "VERSEE|RECUE") String sens,
            @Positive long montant,
            @NotBlank @Pattern(regexp = "ESPECES|MOBILE_MONEY|AUTRE") String moyen,
            @NotNull UUID categorieId,
            LocalDate dateOperation
    ) {}

    private final TontineService service;

    public TontineController(TontineService service) {
        this.service = service;
    }

    @GetMapping
    public List<TontineDto> lister() {
        return service.lister(CurrentUser.orNull());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TontineDto creer(@Valid @RequestBody CreationTontineCmd cmd) {
        return service.creer(cmd.nom(), cmd.montantCotisation(), cmd.frequence(),
                cmd.nbMembres(), cmd.monRang(), cmd.dateDebut(), CurrentUser.orNull());
    }

    @GetMapping("/{id}/cotisations")
    public List<CotisationDto> listerCotisations(@PathVariable UUID id) {
        return service.listerCotisations(id, CurrentUser.orNull());
    }

    @PostMapping("/{id}/cotisations")
    @ResponseStatus(HttpStatus.CREATED)
    public CotisationDto cotiser(@PathVariable UUID id, @Valid @RequestBody CreationCotisationCmd cmd) {
        return service.enregistrerCotisation(id, cmd.tour(), cmd.sens(), cmd.montant(),
                cmd.moyen(), cmd.categorieId(), cmd.dateOperation(), CurrentUser.orNull());
    }

    @PostMapping("/{id}/cloture")
    public TontineDto cloturer(@PathVariable UUID id) {
        return service.cloturer(id, CurrentUser.orNull());
    }
}
