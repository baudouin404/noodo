package bf.noodo.commun.idempotence;

import bf.noodo.commun.erreur.ApiException;
import bf.noodo.commun.erreur.CodeErreur;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Gestion de l'idempotence HTTP via Idempotency-Key (ALG-15).
 */
@Service
public class IdempotenceService {

    /**
     * Réponse HTTP sérialisée pour rejeu idempotent.
     */
    public record ReponseStockee(int statutHttp, String reponseJson) {}

    // Les cles et leurs reponses sont conservees 24 h en base (table cle_idempotence_requete).
    private static final Duration DUREE_CONSERVATION = Duration.ofHours(24);
    private final JdbcTemplate jdbc;

    public IdempotenceService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Exécute l'action ou rejoue la réponse enregistrée si la clé existe déjà.
     */
    @Transactional
    public ReponseStockee executer(String cle, UUID compteId, String corpsBrut, Supplier<ReponseStockee> action) {
        if (cle == null || cle.isBlank()) {
            throw new ApiException(CodeErreur.CLE_IDEMPOTENCE_REQUISE);
        }
        // L'empreinte SHA-256 du corps permet de detecter une meme cle reutilisee avec un contenu different (409).
        String empreinte = sha256(corpsBrut != null ? corpsBrut : "");
        Optional<ReponseExistante> existante = trouverExistante(cle);
        if (existante.isPresent()) {
            return rejouerOuRejeter(existante.get(), empreinte);
        }
        ReponseStockee resultat = action.get();
        enregistrer(cle, compteId, empreinte, resultat);
        return resultat;
    }

    private Optional<ReponseExistante> trouverExistante(String cle) {
        return jdbc.query(
                "SELECT empreinte, statut_http, reponse::text AS reponse FROM cle_idempotence_requete "
                        + "WHERE cle = ? AND expire_le > now()",
                rs -> rs.next()
                        ? Optional.of(new ReponseExistante(rs.getString("empreinte"),
                        rs.getInt("statut_http"), rs.getString("reponse")))
                        : Optional.empty(),
                cle
        );
    }

    private ReponseStockee rejouerOuRejeter(ReponseExistante existante, String empreinte) {
        if (!existante.empreinte().equals(empreinte)) {
            throw new ApiException(CodeErreur.IDEMPOTENCE_CONFLIT);
        }
        return new ReponseStockee(existante.statutHttp(), existante.reponseJson());
    }

    private void enregistrer(String cle, UUID compteId, String empreinte, ReponseStockee resultat) {
        jdbc.update(
                "INSERT INTO cle_idempotence_requete (cle, compte_id, empreinte, statut_http, reponse, expire_le) "
                        + "VALUES (?, ?, ?, ?, CAST(? AS jsonb), ?)",
                cle, compteId, empreinte, resultat.statutHttp(), resultat.reponseJson(),
                Timestamp.from(Instant.now().plus(DUREE_CONSERVATION))
        );
    }

    public static String sha256(String input) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private record ReponseExistante(String empreinte, int statutHttp, String reponseJson) {}
}
