package bf.noodo.rapport.service;

import bf.noodo.api.dto.RapportCategorieDto;
import bf.noodo.api.dto.RapportDetailleDto;
import bf.noodo.api.dto.RapportPointDto;
import bf.noodo.api.dto.RapportResumeDto;
import bf.noodo.commun.erreur.CodeErreur;
import bf.noodo.commun.erreur.RegleMetierException;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.commun.temps.HorlogeMetier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Service metier des rapports financiers.
 * Role : calcule les resumes, l'evolution, les categories et les comparaisons sur une periode,
 * en tenant compte du fuseau, de la destination (ACTIVITE/FOYER) et des filtres.
 * Utilite : alimenter les ecrans de rapports et le rapport du soir.
 * Proprietes utilisees :
 * - jdbc (JdbcTemplate)
 * - horloge (HorlogeMetier)
 */
@Service
public class RapportService {

    private final JdbcTemplate jdbc;
    private final HorlogeMetier horloge;

    public RapportService(JdbcTemplate jdbc, HorlogeMetier horloge) {
        this.jdbc = jdbc;
        this.horloge = horloge;
    }

    @Transactional(readOnly = true)
    public RapportResumeDto journalier(LocalDate date, String destination, CurrentUser user) {
        String fuseau = lireFuseau(user.compteId());
        LocalDate jour = date != null ? date : aujourdHui(fuseau);
        String dest = normaliserDestination(destination);
        return resume(jour.toString(), jour, jour, dest, fuseau, user);
    }

    @Transactional(readOnly = true)
    public RapportResumeDto mensuel(String periode, String destination, CurrentUser user) {
        String fuseau = lireFuseau(user.compteId());
        YearMonth mois = lireMois(periode, fuseau);
        String dest = normaliserDestination(destination);
        return resume(mois.toString(), mois.atDay(1), mois.atEndOfMonth(), dest, fuseau, user);
    }

    @Transactional(readOnly = true)
    public RapportResumeDto soir(LocalDate date, CurrentUser user) {
        String fuseau = lireFuseau(user.compteId());
        LocalDate jour = date != null ? date : aujourdHui(fuseau);
        return resume(jour.toString(), jour, jour, "FOYER", fuseau, user);
    }

    @Transactional(readOnly = true)
    public RapportDetailleDto detailJournalier(LocalDate date, String destination, CurrentUser user) {
        String fuseau = lireFuseau(user.compteId());
        LocalDate jour = date != null ? date : aujourdHui(fuseau);
        return detail(jour.toString(), jour, jour, jour.minusDays(1), jour.minusDays(1),
                jour.minusDays(6), jour, normaliserDestination(destination), fuseau, user);
    }

    @Transactional(readOnly = true)
    public RapportDetailleDto detailHebdomadaire(LocalDate date, String destination, CurrentUser user) {
        String fuseau = lireFuseau(user.compteId());
        LocalDate jour = date != null ? date : aujourdHui(fuseau);
        LocalDate debut = jour.with(DayOfWeek.MONDAY);
        LocalDate fin = debut.plusDays(6);
        return detail(debut + " – " + fin, debut, fin, debut.minusWeeks(1), fin.minusWeeks(1),
                debut, fin, normaliserDestination(destination), fuseau, user);
    }

    @Transactional(readOnly = true)
    public RapportDetailleDto detailMensuel(String periode, String destination, CurrentUser user) {
        String fuseau = lireFuseau(user.compteId());
        YearMonth mois = lireMois(periode, fuseau);
        LocalDate debut = mois.atDay(1);
        LocalDate fin = mois.atEndOfMonth();
        YearMonth moisPrecedent = mois.minusMonths(1);
        return detail(mois.toString(), debut, fin, moisPrecedent.atDay(1), moisPrecedent.atEndOfMonth(),
                debut, fin, normaliserDestination(destination), fuseau, user);
    }

    @Transactional(readOnly = true)
    public RapportDetailleDto detailFoyerMensuel(String periode, CurrentUser user) {
        return detailMensuel(periode, "FOYER", user);
    }

    private RapportDetailleDto detail(String periode, LocalDate du, LocalDate au,
                                      LocalDate comparaisonDu, LocalDate comparaisonAu,
                                      LocalDate evolutionDu, LocalDate evolutionAu,
                                      String destination, String fuseau, CurrentUser user) {
        return new RapportDetailleDto(
                resume(periode, du, au, destination, fuseau, user),
                resume(comparaisonDu.toString(), comparaisonDu, comparaisonAu, destination, fuseau, user),
                evolution(evolutionDu, evolutionAu, destination, user),
                categories(du, au, destination, user));
    }

    private RapportResumeDto resume(String periode, LocalDate du, LocalDate au, String destination,
                                    String fuseau, CurrentUser user) {
        List<Object> args = new ArrayList<>(List.of(user.compteId(), Date.valueOf(du), Date.valueOf(au)));
        String filtre = " WHERE compte_id = ? AND date_operation BETWEEN ? AND ?";
        filtre = ajouterFiltres(filtre, args, destination, user);
        var sommes = jdbc.queryForObject(
                "SELECT COALESCE(SUM(montant) FILTER (WHERE type = 'RECETTE'), 0) AS recettes, "
                        + "COALESCE(SUM(montant) FILTER (WHERE type = 'DEPENSE'), 0) AS depenses, "
                        + "COUNT(*) AS nombre FROM v_operation_effective" + filtre,
                (rs, rowNum) -> new long[]{rs.getLong("recettes"), rs.getLong("depenses"), rs.getLong("nombre")},
                args.toArray());
        long recettes = sommes[0];
        long depenses = sommes[1];
        return new RapportResumeDto(periode, du, au, fuseau, destination, recettes, depenses,
                recettes - depenses, sommes[2]);
    }

    private List<RapportPointDto> evolution(LocalDate du, LocalDate au, String destination, CurrentUser user) {
        List<Object> args = new ArrayList<>(List.of(user.compteId(), Date.valueOf(du), Date.valueOf(au)));
        String filtre = ajouterFiltres(
                " WHERE compte_id = ? AND date_operation BETWEEN ? AND ?", args, destination, user);
        return jdbc.query(
                "SELECT date_operation, "
                        + "COALESCE(SUM(montant) FILTER (WHERE type = 'RECETTE'), 0) AS recettes, "
                        + "COALESCE(SUM(montant) FILTER (WHERE type = 'DEPENSE'), 0) AS depenses "
                        + "FROM v_operation_effective" + filtre
                        + " GROUP BY date_operation ORDER BY date_operation",
                (rs, rowNum) -> {
                    long recettes = rs.getLong("recettes");
                    long depenses = rs.getLong("depenses");
                    return new RapportPointDto(rs.getDate("date_operation").toLocalDate().toString(),
                            recettes, depenses, recettes - depenses);
                },
                args.toArray());
    }

    private List<RapportCategorieDto> categories(LocalDate du, LocalDate au,
                                                  String destination, CurrentUser user) {
        List<Object> args = new ArrayList<>(List.of(user.compteId(), Date.valueOf(du), Date.valueOf(au)));
        String filtre = ajouterFiltres(
                " WHERE o.compte_id = ? AND o.date_operation BETWEEN ? AND ?", args, destination, user, "o");
        return jdbc.query(
                "SELECT COALESCE(c.nom, 'Sans catégorie') AS categorie, o.type, SUM(o.montant) AS montant "
                        + "FROM v_operation_effective o LEFT JOIN categorie c ON c.id = o.categorie_id "
                        + "AND c.compte_id = o.compte_id" + filtre
                        + " GROUP BY c.nom, o.type ORDER BY SUM(o.montant) DESC, c.nom",
                (rs, rowNum) -> new RapportCategorieDto(
                        rs.getString("categorie"), rs.getString("type"), rs.getLong("montant")),
                args.toArray());
    }

    private String ajouterFiltres(String sql, List<Object> args, String destination, CurrentUser user) {
        return ajouterFiltres(sql, args, destination, user, "");
    }

    private String ajouterFiltres(String sql, List<Object> args, String destination,
                                  CurrentUser user, String alias) {
        String prefix = alias.isEmpty() ? "" : alias + ".";
        if (!"TOUTES".equals(destination)) {
            sql += " AND " + prefix + "destination = ?";
            args.add(destination);
        }
        if (user.estEmployee()) {
            sql += " AND " + prefix + "saisi_par = ?";
            args.add(user.id());
        }
        return sql;
    }

    private String lireFuseau(UUID compteId) {
        return jdbc.queryForObject("SELECT fuseau FROM compte WHERE id = ?", String.class, compteId);
    }

    private LocalDate aujourdHui(String fuseau) {
        return horloge.maintenantUtc().atZone(ZoneId.of(fuseau)).toLocalDate();
    }

    private YearMonth lireMois(String periode, String fuseau) {
        if (periode == null || periode.isBlank()) {
            return YearMonth.from(aujourdHui(fuseau));
        }
        try {
            return YearMonth.parse(periode);
        } catch (DateTimeParseException ex) {
            throw new RegleMetierException(CodeErreur.VALIDATION);
        }
    }

    private String normaliserDestination(String destination) {
        if (destination == null || destination.isBlank()) {
            return "TOUTES";
        }
        if ("ACTIVITE".equals(destination) || "FOYER".equals(destination)) {
            return destination;
        }
        throw new RegleMetierException(CodeErreur.VALIDATION);
    }
}
