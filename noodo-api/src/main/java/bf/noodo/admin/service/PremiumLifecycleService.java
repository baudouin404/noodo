package bf.noodo.admin.service;

import bf.noodo.commun.audit.AuditService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Service du cycle de vie des abonnements PREMIUM.
 * Role : fait evoluer les etats des demandes/abonnements (activation, refus, expiration) selon les regles metier.
 * Utilite : maintient la coherence des droits PREMIUM dans le temps sans intervention manuelle.
 * Proprietes utilisees :
 * - jdbc (JdbcTemplate)
 * - audit (AuditService)
 */
@Service
public class PremiumLifecycleService {

    private final JdbcTemplate jdbc;
    private final AuditService audit;

    public PremiumLifecycleService(JdbcTemplate jdbc, AuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    @Scheduled(cron = "0 0 * * * *")
    @Transactional
    public void expirerAbonnementsEchus() {
        jdbc.queryForObject("SELECT set_config('noodo.role','ADMIN',true)", String.class);
        List<UUID> comptes = jdbc.query("""
                SELECT DISTINCT compte_id FROM abonnement
                WHERE statut='ACTIF' AND fin<=now()
                """, (rs, row) -> rs.getObject("compte_id", UUID.class));
        if (comptes.isEmpty()) {
            return;
        }
        jdbc.update("UPDATE abonnement SET statut='EXPIRE' WHERE statut='ACTIF' AND fin<=now()");
        for (UUID compteId : comptes) {
            jdbc.update("""
                    UPDATE compte SET offre='GRATUIT'
                    WHERE id=? AND offre='PREMIUM'
                      AND NOT EXISTS (
                          SELECT 1 FROM abonnement
                          WHERE compte_id=? AND statut='ACTIF' AND fin>now()
                      )
                    """, compteId, compteId);
            audit.tracer("PREMIUM_EXPIRE", "COMPTE", compteId);
        }
    }
}
