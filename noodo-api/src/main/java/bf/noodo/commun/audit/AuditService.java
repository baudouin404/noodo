package bf.noodo.commun.audit;

import bf.noodo.commun.securite.CurrentUser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;

/**
 * Service d'audit métier et sécurité en ajout seul (RG-22, 6.4).
 */
@Service
public class AuditService {

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public AuditService(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public void tracer(String action, String cibleType, Object cibleId) {
        tracer(action, cibleType, cibleId, null, null);
    }

    public void tracer(String action, String cibleType, Object cibleId, Map<String, Object> details, String ip) {
        CurrentUser user = CurrentUser.orNull();
        UUID compteId = user != null ? user.compteId() : null;
        UUID acteurId = user != null ? user.id() : null;
        String detailsJson = toJson(details);
        jdbc.update(
                "INSERT INTO journal_audit (compte_id, acteur_id, action, cible_type, cible_id, details, ip) " +
                        "VALUES (?, ?, ?, ?, ?, CAST(? AS jsonb), CAST(? AS inet))",
                compteId,
                acteurId,
                action,
                cibleType,
                cibleId != null ? cibleId.toString() : null,
                detailsJson,
                ip
        );
    }

    public void tracerSecurite(UUID utilisateurId, String evenement, String identifiant, String ip, String agent) {
        jdbc.update(
                "INSERT INTO journal_securite (utilisateur_id, evenement, identifiant, ip, agent) " +
                        "VALUES (?, ?, ?, CAST(? AS inet), ?)",
                utilisateurId,
                evenement,
                identifiant != null ? masquerTelephone(identifiant) : null,
                ip,
                agent != null && agent.length() > 250 ? agent.substring(0, 250) : agent
        );
    }

    public static String masquerTelephone(String tel) {
        if (tel == null || tel.length() < 6) {
            return "***";
        }
        if (tel.startsWith("+226") && tel.length() == 12) {
            return "+226 " + tel.substring(4, 6) + " ** ** " + tel.substring(10, 12);
        }
        return tel.substring(0, 3) + "****" + tel.substring(tel.length() - 2);
    }

    private String toJson(Map<String, Object> details) {
        if (details == null || details.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(details);
        } catch (JsonProcessingException e) {
            return null;
        }
    }
}
