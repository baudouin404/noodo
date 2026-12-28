package bf.noodo.facturation.service;

import bf.noodo.api.dto.PieceJointeDto;
import bf.noodo.commun.audit.AuditService;
import bf.noodo.commun.erreur.ApiException;
import bf.noodo.commun.erreur.CodeErreur;
import bf.noodo.commun.erreur.ConflitException;
import bf.noodo.commun.erreur.IntrouvableException;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.commun.securite.NoodoProperties;
import bf.noodo.commun.stockage.StockageProtegeService;
import bf.noodo.facturation.depot.FactureRepository;
import com.github.f4b6a3.uuid.UuidCreator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

/**
 * Gestion des pièces jointes PDF rattachées aux factures (F08).
 * Taille maximale stricte : 3 Mo (3 145 728 octets). Format : application/pdf vérifié par signature magique.
 */
@Service
public class PieceJointeService {

    public static final int PDF_MAX_OCTETS = 3 * 1024 * 1024;
    private static final String MIME_PDF = "application/pdf";
    private static final byte[] MAGIC_PDF = "%PDF-".getBytes(StandardCharsets.US_ASCII);

    public record ContenuPiece(UUID id, String typeMime, byte[] octets) {}

    private record PieceMeta(UUID id, String cleS3, String typeMime) {}

    private final JdbcTemplate jdbc;
    private final FactureRepository factures;
    private final StockageProtegeService stockage;
    private final AuditService auditService;
    private final NoodoProperties properties;

    public PieceJointeService(JdbcTemplate jdbc, FactureRepository factures,
                              StockageProtegeService stockage, AuditService auditService,
                              NoodoProperties properties) {
        this.jdbc = jdbc;
        this.factures = factures;
        this.stockage = stockage;
        this.auditService = auditService;
        this.properties = properties;
    }

    @Transactional(readOnly = true)
    public List<PieceJointeDto> listerPourFacture(UUID factureId, CurrentUser user) {
        verifierFacture(factureId, user.compteId());
        return jdbc.query("""
                SELECT id, type_mime, taille_octets, cree_le
                FROM piece_jointe
                WHERE compte_id = ? AND facture_id = ?
                ORDER BY cree_le ASC
                """, (rs, i) -> new PieceJointeDto(
                rs.getObject("id", UUID.class),
                rs.getString("type_mime"),
                rs.getInt("taille_octets"),
                rs.getTimestamp("cree_le").toInstant()),
                user.compteId(), factureId);
    }

    @Transactional
    public PieceJointeDto televerserPdfFacture(UUID factureId, MultipartFile fichier, CurrentUser user) {
        verifierFacture(factureId, user.compteId());
        if (fichier == null || fichier.isEmpty()) {
            throw new ApiException(CodeErreur.VALIDATION);
        }
        int plafondMax = Math.min(PDF_MAX_OCTETS, properties.limites().pieceMaxOctets());
        if (fichier.getSize() > plafondMax) {
            throw new ApiException(CodeErreur.FICHIER_TROP_GROS);
        }
        Integer existantes = jdbc.queryForObject("""
                SELECT COUNT(*) FROM piece_jointe WHERE compte_id = ? AND facture_id = ?
                """, Integer.class, user.compteId(), factureId);
        int maxParObjet = properties.limites().piecesParObjet();
        if (existantes != null && existantes >= maxParObjet) {
            throw new ConflitException(CodeErreur.LIMITE_PIECES);
        }

        byte[] octets;
        try {
            octets = fichier.getBytes();
        } catch (IOException e) {
            throw new ApiException(CodeErreur.ERREUR_INTERNE);
        }
        if (octets.length == 0) {
            throw new ApiException(CodeErreur.VALIDATION);
        }
        if (octets.length > plafondMax) {
            throw new ApiException(CodeErreur.FICHIER_TROP_GROS);
        }
        validerPdf(fichier.getContentType(), octets);

        UUID pieceId = UuidCreator.getTimeOrderedEpoch();
        String cleS3 = stockage.enregistrer("pieces", user.compteId(), pieceId, ".pdf", octets);
        jdbc.update("""
                INSERT INTO piece_jointe (id, compte_id, facture_id, cle_s3, type_mime, taille_octets)
                VALUES (?, ?, ?, ?, ?, ?)
                """, pieceId, user.compteId(), factureId, cleS3, MIME_PDF, octets.length);
        auditService.tracer("AJOUTER_PIECE_JOINTE", "piece_jointe", pieceId);
        return lireDto(pieceId, user.compteId());
    }

    @Transactional(readOnly = true)
    public ContenuPiece telecharger(UUID pieceId, CurrentUser user) {
        PieceMeta meta = lireMeta(pieceId, user.compteId());
        byte[] octets = stockage.lire(meta.cleS3());
        return new ContenuPiece(meta.id(), meta.typeMime(), octets);
    }

    @Transactional
    public void supprimer(UUID pieceId, CurrentUser user) {
        PieceMeta meta = lireMeta(pieceId, user.compteId());
        int supprimes = jdbc.update("DELETE FROM piece_jointe WHERE id = ? AND compte_id = ?",
                pieceId, user.compteId());
        if (supprimes == 0) {
            throw new IntrouvableException(CodeErreur.PIECE_INTROUVABLE);
        }
        stockage.supprimer(meta.cleS3());
        auditService.tracer("SUPPRIMER_PIECE_JOINTE", "piece_jointe", pieceId);
    }

    private void verifierFacture(UUID factureId, UUID compteId) {
        factures.findByIdAndCompteId(factureId, compteId)
                .orElseThrow(() -> new IntrouvableException(CodeErreur.FACTURE_INTROUVABLE));
    }

    private PieceMeta lireMeta(UUID pieceId, UUID compteId) {
        List<PieceMeta> rows = jdbc.query("""
                SELECT id, cle_s3, type_mime FROM piece_jointe WHERE id = ? AND compte_id = ?
                """, (rs, i) -> new PieceMeta(
                rs.getObject("id", UUID.class),
                rs.getString("cle_s3"),
                rs.getString("type_mime")),
                pieceId, compteId);
        if (rows.isEmpty()) {
            throw new IntrouvableException(CodeErreur.PIECE_INTROUVABLE);
        }
        return rows.getFirst();
    }

    private PieceJointeDto lireDto(UUID pieceId, UUID compteId) {
        return jdbc.queryForObject("""
                SELECT id, type_mime, taille_octets, cree_le
                FROM piece_jointe WHERE id = ? AND compte_id = ?
                """, (rs, i) -> new PieceJointeDto(
                rs.getObject("id", UUID.class),
                rs.getString("type_mime"),
                rs.getInt("taille_octets"),
                rs.getTimestamp("cree_le").toInstant()),
                pieceId, compteId);
    }

    static void validerPdf(String contentType, byte[] octets) {
        if (octets.length < MAGIC_PDF.length) {
            throw new ApiException(CodeErreur.TYPE_NON_SUPPORTE);
        }
        for (int i = 0; i < MAGIC_PDF.length; i++) {
            if (octets[i] != MAGIC_PDF[i]) {
                throw new ApiException(CodeErreur.TYPE_NON_SUPPORTE);
            }
        }
        if (contentType != null && !contentType.isBlank()
                && !MIME_PDF.equalsIgnoreCase(contentType)
                && !"application/octet-stream".equalsIgnoreCase(contentType)) {
            throw new ApiException(CodeErreur.TYPE_NON_SUPPORTE);
        }
    }
}
