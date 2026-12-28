package bf.noodo.budget.service;

import bf.noodo.api.dto.NotificationDto;
import bf.noodo.commun.erreur.CodeErreur;
import bf.noodo.commun.erreur.IntrouvableException;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.commun.temps.HorlogeMetier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;

/**
 * Service metier des notifications.
 * Role : liste les notifications du compte courant, les mappe en DTO et marque une notification comme lue.
 * Utilite : gere la boite de notifications in-app liee au tableau de bord.
 * Proprietes utilisees :
 * - jdbc (JdbcTemplate)
 * - horloge (HorlogeMetier)
 */
@Service
public class NotificationService {

    private static final String SELECT = """
            SELECT id, type, titre, corps, cible, lue_le, cree_le
            FROM notification
            WHERE compte_id = ?
            """;

    private final JdbcTemplate jdbc;
    private final HorlogeMetier horloge;

    public NotificationService(JdbcTemplate jdbc, HorlogeMetier horloge) {
        this.jdbc = jdbc;
        this.horloge = horloge;
    }

    @Transactional(readOnly = true)
    public List<NotificationDto> lister(boolean nonLuesSeules, CurrentUser user) {
        String filtre = nonLuesSeules ? " AND lue_le IS NULL" : "";
        return jdbc.query(SELECT + filtre + " ORDER BY cree_le DESC LIMIT 100",
                NotificationService::mapper, user.compteId());
    }

    @Transactional
    public NotificationDto marquerLue(UUID id, CurrentUser user) {
        jdbc.update("""
                UPDATE notification
                SET lue_le = ?
                WHERE id = ? AND compte_id = ? AND lue_le IS NULL
                """, Timestamp.from(horloge.maintenantUtc()), id, user.compteId());
        List<NotificationDto> resultat = jdbc.query(SELECT + " AND id = ?",
                NotificationService::mapper, user.compteId(), id);
        if (resultat.isEmpty()) {
            throw new IntrouvableException(CodeErreur.INTROUVABLE);
        }
        return resultat.getFirst();
    }

    private static NotificationDto mapper(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        Timestamp lueLe = rs.getTimestamp("lue_le");
        return new NotificationDto(
                rs.getObject("id", UUID.class),
                rs.getString("type"),
                rs.getString("titre"),
                rs.getString("corps"),
                rs.getString("cible"),
                lueLe != null,
                rs.getTimestamp("cree_le").toInstant());
    }
}
