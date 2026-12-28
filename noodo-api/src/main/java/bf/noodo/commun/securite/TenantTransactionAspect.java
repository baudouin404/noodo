package bf.noodo.commun.securite;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Conservé comme helper explicite pour appliquer le contexte tenant dans un flux système.
 * L'application automatique à chaque @Transactional est assurée par {@link TenantTransactionConfig}.
 */
@Component
public class TenantTransactionAspect {

    private final JdbcTemplate jdbc;

    public TenantTransactionAspect(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void appliquerCompteCourant() {
        CurrentUser u = CurrentUser.orNull();
        if (u != null && u.compteId() != null) {
            jdbc.queryForObject("SELECT set_config('noodo.compte_id', ?, true)", String.class, u.compteId().toString());
        }
    }
}
