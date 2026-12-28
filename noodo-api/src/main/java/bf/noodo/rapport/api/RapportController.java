package bf.noodo.rapport.api;

import bf.noodo.api.dto.RapportDetailleDto;
import bf.noodo.api.dto.RapportResumeDto;
import bf.noodo.commun.offre.OffreGuard;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.rapport.service.RapportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * Controleur REST des rapports (/api/v1/rapports).
 * Role : expose les rapports journalier, mensuel, du soir, detailles (jour/semaine/mois) et foyer mensuel.
 * Utilite : restituer les indicateurs financiers filtres par periode et destination.
 * Proprietes utilisees :
 * - rapports (RapportService)
 * - offreGuard (OffreGuard)
 */
@RestController
@RequestMapping("/api/v1/rapports")
@PreAuthorize("hasAnyRole('PROPRIETAIRE','EMPLOYE')")
public class RapportController {

    private final RapportService rapports;
    private final OffreGuard offreGuard;

    public RapportController(RapportService rapports, OffreGuard offreGuard) {
        this.rapports = rapports;
        this.offreGuard = offreGuard;
    }

    @GetMapping("/journalier")
    public RapportResumeDto journalier(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) String destination) {
        return rapports.journalier(date, destination, CurrentUser.orNull());
    }

    @GetMapping("/mensuel")
    public RapportResumeDto mensuel(@RequestParam(required = false) String periode,
                                    @RequestParam(required = false) String destination) {
        return rapports.mensuel(periode, destination, CurrentUser.orNull());
    }

    @GetMapping("/soir")
    public RapportResumeDto soir(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return rapports.soir(date, CurrentUser.orNull());
    }

    @GetMapping("/detaille/jour")
    public RapportDetailleDto detailJournalier(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) String destination) {
        CurrentUser user = CurrentUser.orNull();
        offreGuard.verifierPremium(user.compteId(), "RAPPORT_DETAILLE");
        return rapports.detailJournalier(date, destination, user);
    }

    @GetMapping("/detaille/semaine")
    public RapportDetailleDto detailHebdomadaire(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) String destination) {
        CurrentUser user = CurrentUser.orNull();
        offreGuard.verifierPremium(user.compteId(), "RAPPORT_DETAILLE");
        return rapports.detailHebdomadaire(date, destination, user);
    }

    @GetMapping("/detaille/mois")
    public RapportDetailleDto detailMensuel(@RequestParam(required = false) String periode,
                                            @RequestParam(required = false) String destination) {
        CurrentUser user = CurrentUser.orNull();
        offreGuard.verifierPremium(user.compteId(), "RAPPORT_DETAILLE");
        return rapports.detailMensuel(periode, destination, user);
    }

    @GetMapping("/foyer/mensuel")
    public RapportDetailleDto rapportFoyerMensuel(@RequestParam(required = false) String periode) {
        CurrentUser user = CurrentUser.orNull();
        offreGuard.verifierPremium(user.compteId(), "RAPPORT_DETAILLE");
        return rapports.detailFoyerMensuel(periode, user);
    }
}
