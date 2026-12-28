package bf.noodo.rapport.service;

import bf.noodo.api.dto.ExportDemandeDto;
import bf.noodo.commun.audit.AuditService;
import bf.noodo.commun.erreur.ApiException;
import bf.noodo.commun.erreur.CodeErreur;
import bf.noodo.commun.erreur.IntrouvableException;
import bf.noodo.commun.erreur.RegleMetierException;
import bf.noodo.commun.offre.OffreGuard;
import bf.noodo.commun.parametre.ReglageGlobalService;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.commun.stockage.StockageProtegeService;
import bf.noodo.commun.temps.HorlogeMetier;
import bf.noodo.rapport.api.CreationExportCmd;
import com.github.f4b6a3.uuid.UuidCreator;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Export métier Excel/CSV filtrable réservé à l'offre Premium (F10).
 * Distinct de l'export des données personnelles (qui reste désactivé).
 */
@Service
public class ExportMetierService {

    public record FichierExport(UUID id, String format, String nomFichier, byte[] octets) {}

    private record ExportRow(UUID id, String format, LocalDate du, LocalDate au, String statut,
                             String cleS3, Instant expireLe, Instant creeLe) {}

    private record OpExport(LocalDate date, String type, String destination, long montant,
                            String categorie, String moyen, String libelle, String tiers) {}

    private record FactureExport(String sens, String numero, String tiers, LocalDate emission,
                                 LocalDate echeance, long total, long regle, long reste, String etat) {}

    private final JdbcTemplate jdbc;
    private final OffreGuard offreGuard;
    private final StockageProtegeService stockage;
    private final ReglageGlobalService reglages;
    private final AuditService auditService;
    private final HorlogeMetier horloge;

    public ExportMetierService(JdbcTemplate jdbc, OffreGuard offreGuard,
                               StockageProtegeService stockage, ReglageGlobalService reglages,
                               AuditService auditService, HorlogeMetier horloge) {
        this.jdbc = jdbc;
        this.offreGuard = offreGuard;
        this.stockage = stockage;
        this.reglages = reglages;
        this.auditService = auditService;
        this.horloge = horloge;
    }

    @Transactional(readOnly = true)
    public List<ExportDemandeDto> lister(CurrentUser user) {
        offreGuard.verifierPremium(user.compteId(), "EXPORT_EXCEL");
        return jdbc.query("""
                SELECT id, format, du, au, statut, expire_le, cree_le
                FROM export_demande
                WHERE compte_id = ?
                ORDER BY cree_le DESC
                LIMIT 30
                """, (rs, i) -> {
            Timestamp exp = rs.getTimestamp("expire_le");
            return new ExportDemandeDto(
                    rs.getObject("id", UUID.class),
                    rs.getString("format"),
                    rs.getDate("du").toLocalDate(),
                    rs.getDate("au").toLocalDate(),
                    rs.getString("statut"),
                    exp != null ? exp.toInstant() : null,
                    rs.getTimestamp("cree_le").toInstant());
        }, user.compteId());
    }

    @Transactional
    public ExportDemandeDto generer(CreationExportCmd cmd, CurrentUser user) {
        offreGuard.verifierPremium(user.compteId(), "EXPORT_EXCEL");
        validerPeriode(cmd.du(), cmd.au());
        String format = (cmd.format() == null || cmd.format().isBlank()) ? "XLSX" : cmd.format();
        String destination = (cmd.destination() == null || cmd.destination().isBlank())
                ? "TOUTES" : cmd.destination();

        List<OpExport> ops = chargerOperations(user.compteId(), cmd, destination);
        List<FactureExport> factures = chargerFactures(user.compteId(), cmd);

        byte[] octets = "CSV".equals(format)
                ? genererCsv(ops)
                : genererXlsx(cmd, destination, ops, factures);
        String ext = "CSV".equals(format) ? ".csv" : ".xlsx";

        UUID id = UuidCreator.getTimeOrderedEpoch();
        String cleS3 = stockage.enregistrer("exports", user.compteId(), id, ext, octets);
        int heuresValidite = 24;
        try {
            heuresValidite = Math.max(1, (int) reglages.entierLong("export.validite_heures"));
        } catch (RuntimeException ignored) {
            // Repli sûr sur 24h si le réglage est absent.
        }
        Instant expireLe = horloge.maintenantUtc().plus(heuresValidite, ChronoUnit.HOURS);

        jdbc.update("""
                INSERT INTO export_demande (id, compte_id, format, du, au, statut, cle_s3, expire_le)
                VALUES (?, ?, ?, ?, ?, 'PRET', ?, ?)
                """, id, user.compteId(), format, Date.valueOf(cmd.du()), Date.valueOf(cmd.au()),
                cleS3, Timestamp.from(expireLe));
        auditService.tracer("CREER_EXPORT_EXCEL", "export_demande", id);
        return lireDto(id, user.compteId());
    }

    @Transactional(readOnly = true)
    public FichierExport telecharger(UUID id, CurrentUser user) {
        offreGuard.verifierPremium(user.compteId(), "EXPORT_EXCEL");
        ExportRow row = lireRow(id, user.compteId());
        if (!"PRET".equals(row.statut()) || row.cleS3() == null) {
            throw new ApiException(CodeErreur.INTROUVABLE);
        }
        if (row.expireLe() != null && row.expireLe().isBefore(horloge.maintenantUtc())) {
            throw new ApiException(CodeErreur.CODE_EXPIRE);
        }
        byte[] octets = stockage.lire(row.cleS3());
        String ext = "CSV".equals(row.format()) ? ".csv" : ".xlsx";
        String nom = "noodo-export-" + row.du() + "-au-" + row.au() + ext;
        return new FichierExport(row.id(), row.format(), nom, octets);
    }

    private void validerPeriode(LocalDate du, LocalDate au) {
        if (du == null || au == null || au.isBefore(du) || ChronoUnit.DAYS.between(du, au) > 366) {
            throw new RegleMetierException(CodeErreur.PERIODE_INVALIDE);
        }
    }

    private List<OpExport> chargerOperations(UUID compteId, CreationExportCmd cmd, String destination) {
        StringBuilder sql = new StringBuilder("""
                SELECT o.date_operation, o.type, o.destination, o.montant,
                       COALESCE(c.nom, '') AS categorie, o.moyen,
                       COALESCE(o.libelle, '') AS libelle, COALESCE(t.nom, '') AS tiers
                FROM v_operation_effective o
                LEFT JOIN categorie c ON c.id = o.categorie_id AND c.compte_id = o.compte_id
                LEFT JOIN tiers t ON t.id = o.tiers_id AND t.compte_id = o.compte_id
                WHERE o.compte_id = ? AND o.date_operation BETWEEN ? AND ?
                """);
        List<Object> params = new ArrayList<>();
        params.add(compteId);
        params.add(Date.valueOf(cmd.du()));
        params.add(Date.valueOf(cmd.au()));

        if (!"TOUTES".equals(destination)) {
            sql.append(" AND o.destination = ?");
            params.add(destination);
        }
        if (cmd.type() != null && !cmd.type().isBlank()) {
            sql.append(" AND o.type = ?");
            params.add(cmd.type());
        }
        if (cmd.categorieId() != null) {
            sql.append(" AND o.categorie_id = ?");
            params.add(cmd.categorieId());
        }
        if (cmd.tiersId() != null) {
            sql.append(" AND o.tiers_id = ?");
            params.add(cmd.tiersId());
        }
        sql.append(" ORDER BY o.date_operation ASC, o.cree_le ASC");

        return jdbc.query(sql.toString(), (rs, i) -> new OpExport(
                rs.getDate("date_operation").toLocalDate(),
                rs.getString("type"),
                rs.getString("destination"),
                rs.getLong("montant"),
                rs.getString("categorie"),
                rs.getString("moyen"),
                rs.getString("libelle"),
                rs.getString("tiers")),
                params.toArray());
    }

    private List<FactureExport> chargerFactures(UUID compteId, CreationExportCmd cmd) {
        StringBuilder sql = new StringBuilder("""
                SELECT f.sens, f.numero, t.nom AS tiers, f.date_emission, f.date_echeance,
                       f.total, v.regle, v.reste, v.etat
                FROM facture f
                JOIN v_facture_etat v ON v.id = f.id AND v.compte_id = f.compte_id
                JOIN tiers t ON t.id = f.tiers_id AND t.compte_id = f.compte_id
                WHERE f.compte_id = ? AND f.date_emission BETWEEN ? AND ?
                """);
        List<Object> params = new ArrayList<>();
        params.add(compteId);
        params.add(Date.valueOf(cmd.du()));
        params.add(Date.valueOf(cmd.au()));
        if (cmd.tiersId() != null) {
            sql.append(" AND f.tiers_id = ?");
            params.add(cmd.tiersId());
        }
        sql.append(" ORDER BY f.date_emission ASC, f.numero ASC");

        return jdbc.query(sql.toString(), (rs, i) -> new FactureExport(
                rs.getString("sens"),
                rs.getString("numero"),
                rs.getString("tiers"),
                rs.getDate("date_emission").toLocalDate(),
                rs.getDate("date_echeance").toLocalDate(),
                rs.getLong("total"),
                rs.getLong("regle"),
                rs.getLong("reste"),
                rs.getString("etat")),
                params.toArray());
    }

    private byte[] genererXlsx(CreationExportCmd cmd, String destination,
                               List<OpExport> ops, List<FactureExport> factures) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle gras = wb.createCellStyle();
            Font font = wb.createFont();
            font.setBold(true);
            gras.setFont(font);

            long recettes = ops.stream().filter(o -> "RECETTE".equals(o.type())).mapToLong(OpExport::montant).sum();
            long depenses = ops.stream().filter(o -> "DEPENSE".equals(o.type())).mapToLong(OpExport::montant).sum();

            Sheet resume = wb.createSheet("Résumé");
            ecrireCleValeur(resume, 0, "Période", cmd.du() + " au " + cmd.au(), gras);
            ecrireCleValeur(resume, 1, "Destination", destination, gras);
            ecrireCleValeur(resume, 2, "Total recettes (FCFA)", String.valueOf(recettes), gras);
            ecrireCleValeur(resume, 3, "Total dépenses (FCFA)", String.valueOf(depenses), gras);
            ecrireCleValeur(resume, 4, "Résultat net (FCFA)", String.valueOf(recettes - depenses), gras);
            ecrireCleValeur(resume, 5, "Nombre d'opérations", String.valueOf(ops.size()), gras);
            ecrireCleValeur(resume, 6, "Nombre de factures", String.valueOf(factures.size()), gras);
            resume.setColumnWidth(0, 8000);
            resume.setColumnWidth(1, 7000);

            Sheet sOps = wb.createSheet("Opérations");
            ecrireEntetes(sOps, new String[]{
                    "Date", "Type", "Destination", "Montant (FCFA)", "Catégorie", "Moyen", "Libellé", "Tiers"
            }, gras);
            int r = 1;
            for (OpExport o : ops) {
                Row row = sOps.createRow(r++);
                row.createCell(0).setCellValue(o.date().toString());
                row.createCell(1).setCellValue(o.type());
                row.createCell(2).setCellValue(o.destination());
                row.createCell(3).setCellValue(o.montant());
                row.createCell(4).setCellValue(o.categorie());
                row.createCell(5).setCellValue(o.moyen());
                row.createCell(6).setCellValue(o.libelle());
                row.createCell(7).setCellValue(o.tiers());
            }

            Sheet sFac = wb.createSheet("Factures");
            ecrireEntetes(sFac, new String[]{
                    "Sens", "Numéro", "Tiers", "Émission", "Échéance", "Total", "Réglé", "Reste", "État"
            }, gras);
            r = 1;
            for (FactureExport f : factures) {
                Row row = sFac.createRow(r++);
                row.createCell(0).setCellValue(f.sens());
                row.createCell(1).setCellValue(f.numero());
                row.createCell(2).setCellValue(f.tiers());
                row.createCell(3).setCellValue(f.emission().toString());
                row.createCell(4).setCellValue(f.echeance().toString());
                row.createCell(5).setCellValue(f.total());
                row.createCell(6).setCellValue(f.regle());
                row.createCell(7).setCellValue(f.reste());
                row.createCell(8).setCellValue(f.etat());
            }

            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new ApiException(CodeErreur.ERREUR_INTERNE);
        }
    }

    private byte[] genererCsv(List<OpExport> ops) {
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("Date;Type;Destination;Montant (FCFA);Catégorie;Moyen;Libellé;Tiers\n");
        for (OpExport o : ops) {
            sb.append(o.date()).append(';')
              .append(o.type()).append(';')
              .append(o.destination()).append(';')
              .append(o.montant()).append(';')
              .append(csv(o.categorie())).append(';')
              .append(o.moyen()).append(';')
              .append(csv(o.libelle())).append(';')
              .append(csv(o.tiers())).append('\n');
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String csv(String v) {
        if (v == null) return "";
        String clean = v.replace("\"", "\"\"");
        if (clean.contains(";") || clean.contains("\n") || clean.contains("\"")) {
            return "\"" + clean + "\"";
        }
        return clean;
    }

    private static void ecrireCleValeur(Sheet sheet, int rowIdx, String cle, String valeur, CellStyle gras) {
        Row row = sheet.createRow(rowIdx);
        Cell c0 = row.createCell(0);
        c0.setCellValue(cle);
        c0.setCellStyle(gras);
        row.createCell(1).setCellValue(valeur);
    }

    private static void ecrireEntetes(Sheet sheet, String[] entetes, CellStyle gras) {
        Row header = sheet.createRow(0);
        for (int i = 0; i < entetes.length; i++) {
            Cell c = header.createCell(i);
            c.setCellValue(entetes[i]);
            c.setCellStyle(gras);
            sheet.setColumnWidth(i, 4800);
        }
    }

    private ExportDemandeDto lireDto(UUID id, UUID compteId) {
        ExportRow r = lireRow(id, compteId);
        return new ExportDemandeDto(r.id(), r.format(), r.du(), r.au(), r.statut(), r.expireLe(), r.creeLe());
    }

    private ExportRow lireRow(UUID id, UUID compteId) {
        List<ExportRow> rows = jdbc.query("""
                SELECT id, format, du, au, statut, cle_s3, expire_le, cree_le
                FROM export_demande
                WHERE id = ? AND compte_id = ?
                """, (rs, i) -> {
            Timestamp exp = rs.getTimestamp("expire_le");
            return new ExportRow(
                    rs.getObject("id", UUID.class),
                    rs.getString("format"),
                    rs.getDate("du").toLocalDate(),
                    rs.getDate("au").toLocalDate(),
                    rs.getString("statut"),
                    rs.getString("cle_s3"),
                    exp != null ? exp.toInstant() : null,
                    rs.getTimestamp("cree_le").toInstant());
        }, id, compteId);
        if (rows.isEmpty()) {
            throw new IntrouvableException(CodeErreur.INTROUVABLE);
        }
        return rows.getFirst();
    }
}
