package bf.noodo.commun.securite;

import jakarta.persistence.EntityManagerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

/**
 * Applique le contexte du tenant et le rôle applicatif au début de chaque transaction.
 * directement sur la connexion JDBC dès l'ouverture de chaque transaction PostgreSQL.
 */
@Configuration
public class TenantTransactionConfig {

    @Bean
    PlatformTransactionManager transactionManager(EntityManagerFactory emf) {
        return new JpaTransactionManager(emf) {
            @Override
            protected void doBegin(Object transaction, TransactionDefinition definition) {
                super.doBegin(transaction, definition);
                // Rejoue l'identite (compte_id + role) sur la connexion JDBC des le debut de chaque transaction.
                CurrentUser user = CurrentUser.orNull();
                if (user != null) {
                    applyContext(user);
                }
            }

            private void applyContext(CurrentUser user) {
                var emHolder = (org.springframework.orm.jpa.EntityManagerHolder)
                        org.springframework.transaction.support.TransactionSynchronizationManager
                                .getResource(getEntityManagerFactory());
                if (emHolder == null) {
                    return;
                }
                org.hibernate.Session session = emHolder.getEntityManager().unwrap(org.hibernate.Session.class);
                session.doWork(connection -> setLocalContext(connection,
                        user.compteId() == null ? "" : user.compteId().toString(), user.role()));
            }
        };
    }

    // set_config(..., true) = portee transactionnelle : les politiques RLS et les triggers lisent noodo.compte_id / noodo.role.
    private static void setLocalContext(Connection connection, String compteId, String role) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT set_config('noodo.compte_id', ?, true), set_config('noodo.role', ?, true)")) {
            ps.setString(1, compteId);
            ps.setString(2, role);
            ps.execute();
        }
    }
}
