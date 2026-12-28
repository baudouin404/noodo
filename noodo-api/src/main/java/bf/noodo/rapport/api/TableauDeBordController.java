package bf.noodo.rapport.api;

import bf.noodo.api.dto.OperationDto;
import bf.noodo.api.dto.TableauDeBordDto;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.commun.temps.HorlogeMetier;
import bf.noodo.journal.service.OperationService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Tableau de bord (DB-01, ALG-01, RG-02).
 */
@RestController
@RequestMapping("/api/v1/tableau-de-bord")
@PreAuthorize("hasAnyRole('PROPRIETAIRE','EMPLOYE')")
public class TableauDeBordController {

    private static final DateTimeFormatter PERIODE_FMT = DateTimeFormatter.ofPattern("yyyy-MM");

    private final JdbcTemplate jdbc;
    private final OperationService operationService;
    private final HorlogeMetier horloge;

    public TableauDeBordController(JdbcTemplate jdbc, OperationService operationService, HorlogeMetier horloge) {
        this.jdbc = jdbc;
        this.operationService = operationService;
        this.horloge = horloge;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public TableauDeBordDto lire(@RequestParam(required = false) String periode) {
        CurrentUser user = CurrentUser.orNull();
        String p = (periode != null && !periode.isBlank()) ? periode : horloge.aujourdHui().format(PERIODE_FMT);
        long[] totaux = jdbc.query(
                "SELECT recettes, depenses, resultat_net FROM v_resultat_mensuel WHERE compte_id = ? AND periode = ?",
                rs -> rs.next()
                        ? new long[]{rs.getLong("recettes"), rs.getLong("depenses"), rs.getLong("resultat_net")}
                        : new long[]{0L, 0L, 0L},
                user.compteId(), p
        );
        List<OperationDto> dernieres = operationService.lister(null, null, null, null, null, null, 0, 5, user).contenu();
        int notificationsNonLues = user.estEmployee() ? 0 : jdbc.queryForObject(
                "SELECT count(*) FROM notification WHERE compte_id = ? AND lue_le IS NULL",
                Integer.class, user.compteId());
        return new TableauDeBordDto(
                p, totaux[0], totaux[1], totaux[2], List.of(), dernieres, List.of(), notificationsNonLues);
    }
}
